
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
 * Extracts the exact document version from the confirmed
 * DocumentVersionRegistered event in the transaction receipt.
 */
function getRegisteredDocumentVersion(
  receipt: ethers.TransactionReceipt,
  expectedLoanId: string,
  expectedDocumentType: number,
  expectedDocumentHash: string
): number {
  const contractAddress = loanRegistry.target.toString().toLowerCase();
  const matchingEvents: number[] = [];

  for (const log of receipt.logs) {
    if (log.address.toLowerCase() !== contractAddress) {
      continue;
    }

    try {
      const parsed = loanRegistry.interface.parseLog({
        topics: [...log.topics],
        data: log.data,
      });

      if (!parsed || parsed.name !== "DocumentVersionRegistered") {
        continue;
      }

      const loanId = String(parsed.args.loanId).toLowerCase();
      const documentType = Number(parsed.args.documentType);
      const version = Number(parsed.args.version);
      const documentHash = String(parsed.args.documentHash).toLowerCase();

      if (
        loanId !== expectedLoanId.toLowerCase() ||
        documentType !== expectedDocumentType ||
        documentHash !== expectedDocumentHash.toLowerCase()
      ) {
        continue;
      }

      if (!Number.isSafeInteger(version) || version < 1) {
        throw new Error("Contract emitted an invalid document version.");
      }

      matchingEvents.push(version);
    } catch (error) {
      if (
        error instanceof Error &&
        error.message.includes("invalid document version")
      ) {
        throw error;
      }

      // Ignore logs that do not match this contract event.
    }
  }

  if (matchingEvents.length !== 1) {
    throw new Error(
      `Expected exactly one matching DocumentVersionRegistered event, found ${matchingEvents.length}.`
    );
  }

  return matchingEvents[0];
}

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
 *
 * The version number comes directly from the confirmed
 * DocumentVersionRegistered blockchain event.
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

  // Submit blockchain transaction.
  const transaction = await loanRegistry.registerDocumentHash(
    blockchainLoanId,
    typeNumber,
    documentHash
  );

  const receipt = await transaction.wait();

  if (!receipt || receipt.status !== 1) {
    throw new Error("Document hash registration failed.");
  }

  // Extract the exact version from this transaction's event.
  const version = getRegisteredDocumentVersion(
    receipt,
    blockchainLoanId,
    typeNumber,
    documentHash
  );

  const auditRef = db
    .collection("loans")
    .doc(loanId)
    .collection("auditTrail")
    .doc(documentType);

  const versionRef = auditRef
    .collection("versions")
    .doc(String(version));

  const network = process.env.BLOCKCHAIN_NETWORK ?? "localhost";

  // Save version metadata and update the latest-version pointer.
  await db.runTransaction(async (firestoreTransaction) => {
    const versionSnapshot = await firestoreTransaction.get(versionRef);
    const auditSnapshot = await firestoreTransaction.get(auditRef);

    // Make retries safe: an existing matching record is accepted.
    if (versionSnapshot.exists) {
      const existing = versionSnapshot.data();

      const sameRegistration =
        existing?.documentHash?.toLowerCase() ===
          documentHash.toLowerCase() &&
        existing?.transactionHash?.toLowerCase() ===
          receipt.hash.toLowerCase();

      if (!sameRegistration) {
        throw new Error(
          `Version ${version} already exists with different registration data.`
        );
      }
    } else {
      firestoreTransaction.set(versionRef, {
        version,
        documentType,
        documentHash,
        transactionHash: receipt.hash,
        blockNumber: receipt.blockNumber,
        network,
        registrationStatus: "confirmed",
        registeredAt: FieldValue.serverTimestamp(),
      });
    }

    const currentLatestVersion = Number(
      auditSnapshot.data()?.latestVersion ?? 0
    );

    // Prevent an older concurrent request from overwriting
    // the metadata of a newer version.
    if (version >= currentLatestVersion) {
      firestoreTransaction.set(
        auditRef,
        {
          documentType,
          latestVersion: version,
          latestDocumentHash: documentHash,
          latestTransactionHash: receipt.hash,
          latestBlockNumber: receipt.blockNumber,
          network,
          registrationStatus: "confirmed",
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    }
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
