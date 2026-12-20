
import { createHash } from "node:crypto";
import { loanRegistry } from "../blockchain/loanRegistry.js";
import { db } from "../firebase/firebaseAdmin.js";
import { FieldValue } from "firebase-admin/firestore";
import { ethers } from "ethers";

/**
 * Supported document types.
 */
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
 * Runtime validation of document types.
 */
function validateDocumentType(
  value: unknown
): asserts value is AuditDocumentType {
  if (
    typeof value !== "string" ||
    !Object.prototype.hasOwnProperty.call(documentTypeMap, value)
  ) {
    throw new Error("Invalid document type.");
  }
}

/**
 * Validates loan IDs before using them in Firestore.
 */
function validateLoanId(loanId: string): void {
  if (
    typeof loanId !== "string" ||
    !loanId.trim() ||
    loanId !== loanId.trim() ||
    loanId.length > 128 ||
    loanId.includes("/") ||
    /[\u0000-\u001F]/.test(loanId)
  ) {
    throw new Error("Invalid loan ID.");
  }
}

/**
 * Validates document buffers and calculates SHA-256.
 */
export function calculateDocumentHash(document: Buffer): string {
  if (!Buffer.isBuffer(document) || document.length === 0) {
    throw new Error("A non-empty document buffer is required.");
  }

  return (
    "0x" +
    createHash("sha256").update(document).digest("hex")
  );
}

/**
 * Registers a new document version on the blockchain
 * and stores its metadata in Firestore.
 */
export async function registerDocumentHash(
  loanId: string,
  documentType: AuditDocumentType,
  document: Buffer
) {
  validateLoanId(loanId);
  validateDocumentType(documentType);

  const documentHash = calculateDocumentHash(document);
  const blockchainLoanId = ethers.id(loanId);
  const typeNumber = documentTypeMap[documentType];

  // Submit document hash to blockchain.
  const transaction = await loanRegistry.registerDocumentHash(
    blockchainLoanId,
    typeNumber,
    documentHash
  );

  const receipt = await transaction.wait();

  if (!receipt || receipt.status !== 1) {
    throw new Error("Document hash registration failed.");
  }

  // Read latest version assigned by the smart contract.
  const latestVersionRaw =
    await loanRegistry.getLatestDocumentVersion(
      blockchainLoanId,
      typeNumber
    );

  const version = Number(latestVersionRaw);

  if (!Number.isSafeInteger(version) || version < 1) {
    throw new Error(
      "The contract returned an invalid document version."
    );
  }

  const auditRef = db
    .collection("loans")
    .doc(loanId)
    .collection("auditTrail")
    .doc(documentType);

  const versionRef = auditRef
    .collection("versions")
    .doc(String(version));

  // Preserve each version independently.
  await db.runTransaction(async (firestoreTransaction) => {
    const existingVersion =
      await firestoreTransaction.get(versionRef);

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
      network: process.env.BLOCKCHAIN_NETWORK ?? "localhost",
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
        network: process.env.BLOCKCHAIN_NETWORK ?? "localhost",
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
  validateLoanId(loanId);
  validateDocumentType(documentType);

  if (
    requestedVersion !== undefined &&
    (!Number.isSafeInteger(requestedVersion) ||
      requestedVersion < 1)
  ) {
    throw new Error(
      "Document version must be a positive integer."
    );
  }

  const submittedHash = calculateDocumentHash(document);
  const blockchainLoanId = ethers.id(loanId);
  const typeNumber = documentTypeMap[documentType];

  const latestVersionRaw =
    await loanRegistry.getLatestDocumentVersion(
      blockchainLoanId,
      typeNumber
    );

  const latestVersion = Number(latestVersionRaw);

  if (
    !Number.isSafeInteger(latestVersion) ||
    latestVersion < 1
  ) {
    throw new Error(
      "No registered document versions were found."
    );
  }

  const version = requestedVersion ?? latestVersion;

  if (version > latestVersion) {
    throw new Error(
      `Version ${version} does not exist. Latest version is ${latestVersion}.`
    );
  }

  const registeredHash =
    await loanRegistry.getDocumentHashVersion(
      blockchainLoanId,
      typeNumber,
      version
    );

  const isValid =
    submittedHash.toLowerCase() ===
    registeredHash.toLowerCase();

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

  // Record every verification attempt.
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
 * Also supports legacy verification records.
 */
export async function getLoanAuditHistory(loanId: string) {
  validateLoanId(loanId);

  const auditSnapshot = await db
    .collection("loans")
    .doc(loanId)
    .collection("auditTrail")
    .get();

  const auditHistory = [];

  for (const auditDoc of auditSnapshot.docs) {
    const auditData = auditDoc.data();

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

      const verifications = verificationSnapshot.docs.map(
        (doc) => ({
          id: doc.id,
          ...doc.data(),
        })
      );

      versions.push({
        ...versionData,
        verifications,
      });
    }

    const legacyVerificationSnapshot = await auditDoc.ref
      .collection("verificationHistory")
      .orderBy("verifiedAt", "desc")
      .get();

    const legacyVerifications =
      legacyVerificationSnapshot.docs.map((doc) => ({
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
