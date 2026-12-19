import { createHash } from "node:crypto";
import { loanRegistry } from "../blockchain/loanRegistry.js";
import { db } from "../firebase/firebaseAdmin.js";
import { FieldValue } from "firebase-admin/firestore";
import { ethers } from "ethers";

/**
 * Calculates a SHA-256 hash of a document.
 */
export function calculateDocumentHash(document: Buffer): string {
  if (!document || document.length === 0) {
    throw new Error("Document cannot be empty.");
  }

  return "0x" + createHash("sha256").update(document).digest("hex");
}

export type AuditDocumentType =
  | "CreditMemo"
  | "PropertyValuation"
  | "UnderwriterApproval";

const documentTypeMap: Record<AuditDocumentType, number> = {
  CreditMemo: 0,
  PropertyValuation: 1,
  UnderwriterApproval: 2,
};

/**
 * Registers a new document version on the blockchain
 * and stores its metadata in Firestore.
 */
export async function registerDocumentHash(
  loanId: string,
  documentType: AuditDocumentType,
  document: Buffer
) {
  if (!loanId.trim()) {
    throw new Error("Loan ID cannot be empty.");
  }

  const documentHash = calculateDocumentHash(document);
  const blockchainLoanId = ethers.id(loanId);
  const typeNumber = documentTypeMap[documentType];

  // Register the new version on the blockchain.
  const transaction = await loanRegistry.registerDocumentHash(
    blockchainLoanId,
    typeNumber,
    documentHash
  );

  const receipt = await transaction.wait();

  if (!receipt || receipt.status !== 1) {
    throw new Error("Document hash registration failed.");
  }

  // Read the latest version number assigned by the contract.
  const latestVersionRaw = await loanRegistry.getLatestDocumentVersion(
    blockchainLoanId,
    typeNumber
  );

  const version = Number(latestVersionRaw);

  if (!Number.isSafeInteger(version) || version < 1) {
    throw new Error("The contract returned an invalid document version.");
  }

  const auditRef = db
    .collection("loans")
    .doc(loanId)
    .collection("auditTrail")
    .doc(documentType);

  // Store each version separately so previous versions are preserved.
  const versionRef = auditRef
    .collection("versions")
    .doc(String(version));

  await db.runTransaction(async (firestoreTransaction) => {
    const existingVersion = await firestoreTransaction.get(versionRef);

    if (existingVersion.exists) {
      throw new Error(
        `Document version ${version} already exists in Firestore.`
      );
    }

    firestoreTransaction.set(versionRef, {
      version,
      documentType,
      documentHash,
      transactionHash: receipt.hash,
      blockNumber: receipt.blockNumber,
      network: "localhost",
      registrationStatus: "confirmed",
      registeredAt: FieldValue.serverTimestamp(),
    });

    firestoreTransaction.set(
      auditRef,
      {
        documentType,
        latestVersion: version,
        latestDocumentHash: documentHash,
        latestTransactionHash: receipt.hash,
        latestBlockNumber: receipt.blockNumber,
        network: "localhost",
        registrationStatus: "confirmed",
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  });

  return {
    loanId,
    documentType,
    version,
    documentHash,
    transactionHash: receipt.hash,
    blockNumber: receipt.blockNumber,
  };
}

/**
 * Verifies a document against a selected blockchain version.
 * If no version is supplied, the latest version is checked.
 */
export async function verifyDocument(
  loanId: string,
  documentType: AuditDocumentType,
  document: Buffer,
  requestedVersion?: number
) {
  if (!loanId.trim()) {
    throw new Error("Loan ID cannot be empty.");
  }

  if (
    requestedVersion !== undefined &&
    (!Number.isSafeInteger(requestedVersion) || requestedVersion < 1)
  ) {
    throw new Error("Document version must be a positive integer.");
  }

  const submittedHash = calculateDocumentHash(document);
  const blockchainLoanId = ethers.id(loanId);
  const typeNumber = documentTypeMap[documentType];

  const latestVersionRaw = await loanRegistry.getLatestDocumentVersion(
    blockchainLoanId,
    typeNumber
  );

  const latestVersion = Number(latestVersionRaw);

  if (!Number.isSafeInteger(latestVersion) || latestVersion < 1) {
    throw new Error("No registered document versions were found.");
  }

  const version = requestedVersion ?? latestVersion;

  if (version > latestVersion) {
    throw new Error(
      `Version ${version} does not exist. Latest version is ${latestVersion}.`
    );
  }

  const registeredHash = await loanRegistry.getDocumentHashVersion(
    blockchainLoanId,
    typeNumber,
    version
  );

  const isValid =
    submittedHash.toLowerCase() === registeredHash.toLowerCase();

  const auditRef = db
    .collection("loans")
    .doc(loanId)
    .collection("auditTrail")
    .doc(documentType);

  const versionRef = auditRef
    .collection("versions")
    .doc(String(version));

  const versionSnapshot = await versionRef.get();

  if (!versionSnapshot.exists) {
    throw new Error(
      `Version ${version} exists on the blockchain but its Firestore record is missing.`
    );
  }

  const verificationRef = await versionRef
    .collection("verificationHistory")
    .add({
      version,
      documentType,
      submittedHash,
      registeredHash,
      result: isValid ? "VALID" : "INVALID",
      verifiedAt: FieldValue.serverTimestamp(),
    });

  return {
    loanId,
    documentType,
    version,
    submittedHash,
    registeredHash,
    isValid,
    status: isValid ? "VALID" : "INVALID",
    verificationId: verificationRef.id,
  };
}

/**
 * Retrieves all document versions and their verification histories.
 * Also includes legacy verification records created before versioning.
 */
export async function getLoanAuditHistory(loanId: string) {
  if (!loanId.trim()) {
    throw new Error("Loan ID cannot be empty.");
  }

  const auditSnapshot = await db
    .collection("loans")
    .doc(loanId)
    .collection("auditTrail")
    .get();

  const auditHistory = [];

  for (const auditDoc of auditSnapshot.docs) {
    const auditData = auditDoc.data();

    // Read version-specific records.
    const versionsSnapshot = await auditDoc.ref
      .collection("versions")
      .orderBy("version", "asc")
      .get();

    const versions = [];

    for (const versionDoc of versionsSnapshot.docs) {
      const versionData = versionDoc.data();

      const verificationSnapshot = await versionDoc.ref
        .collection("verificationHistory")
        .orderBy("verifiedAt", "desc")
        .get();

      const verifications = verificationSnapshot.docs.map((doc) => ({
        id: doc.id,
        ...doc.data(),
      }));

      versions.push({
        ...versionData,
        verifications,
      });
    }

    // Read old verification records for backward compatibility.
    const legacyVerificationSnapshot = await auditDoc.ref
      .collection("verificationHistory")
      .orderBy("verifiedAt", "desc")
      .get();

    const legacyVerifications = legacyVerificationSnapshot.docs.map((doc) => ({
      id: doc.id,
      ...doc.data(),
    }));

    auditHistory.push({
      documentType: auditDoc.id,
      ...auditData,
      versions,
      legacyVerifications,
    });
  }

  return auditHistory;
}