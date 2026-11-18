
import { createHash } from "node:crypto";
import { loanRegistry } from "../blockchain/loanRegistry.js";
import { db } from "../firebase/firebaseAdmin.js";
import { FieldValue } from "firebase-admin/firestore";
import { ethers } from "ethers";

/**
 * Calculates a SHA-256 hash of a document.
 * Accepts a Buffer containing the document's original bytes.
 */
export function calculateDocumentHash(document: Buffer): string {
  //Rejects empty documents.
    if (!document || document.length === 0) {
    throw new Error("Document cannot be empty.");
  }
  //Returns a 0x-prefixed 32-byte hash suitable for your Solidity contract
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
 * Registers a document's SHA-256 hash on the blockchain.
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

  const transaction = await loanRegistry.registerDocumentHash(
    blockchainLoanId,
    typeNumber,
    documentHash
  );

  const receipt = await transaction.wait();

  if (!receipt || receipt.status !== 1) {
    throw new Error("Document hash registration failed.");
  }

    // Save audit metadata in Firestore
    const auditRef = db
        .collection("loans")
        .doc(loanId)
        .collection("auditTrail")
        .doc(documentType);

    
        await auditRef.set(
    {
        documentType,
        documentHash,
        transactionHash: receipt.hash,
        blockNumber: receipt.blockNumber,
        network: "localhost",
        registrationStatus: "confirmed",
        registeredAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
    );

  return {
    loanId,
    documentType,
    documentHash,
    transactionHash: receipt.hash,
    blockNumber: receipt.blockNumber,
  };
}


/**
 * Verifies that a document matches the hash registered on the blockchain.
 */
export async function verifyDocument(
  loanId: string,
  documentType: AuditDocumentType,
  document: Buffer
) {
  if (!loanId.trim()) {
    throw new Error("Loan ID cannot be empty.");
  }

  const submittedHash = calculateDocumentHash(document);
  const blockchainLoanId = ethers.id(loanId);
  const typeNumber = documentTypeMap[documentType];

  const registeredHash = await loanRegistry.getDocumentHash(
    blockchainLoanId,
    typeNumber
  );

  const isValid =
    submittedHash.toLowerCase() === registeredHash.toLowerCase();

    const auditRef = db
        .collection("loans")
        .doc(loanId)
        .collection("auditTrail")
        .doc(documentType);

        await auditRef.set(
        {
            documentType,
            registeredHash,
        },
        { merge: true }
    );
  
    const verificationRef = await db
  .collection("loans")
  .doc(loanId)
  .collection("auditTrail")
  .doc(documentType)
  .collection("verificationHistory")
  .add({
    documentType,
    submittedHash,
    registeredHash,
    result: isValid ? "VALID" : "INVALID",
    verifiedAt: FieldValue.serverTimestamp(),
  });

  return {
    loanId,
    documentType,
    submittedHash,
    registeredHash,
    isValid,
    status: isValid ? "VALID" : "INVALID",
    verificationId: verificationRef.id,
  };
}

/**
 * Retrieves the document audit history for a loan.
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

    console.log(
        "Audit documents found:",
        auditSnapshot.docs.map((doc) => doc.id)
    );

  const auditHistory = [];

  for (const auditDoc of auditSnapshot.docs) {
    const auditData = auditDoc.data();

    const verificationSnapshot = await auditDoc.ref
      .collection("verificationHistory")
      .orderBy("verifiedAt", "desc")
      .get();
    
    console.log(
        `Verifications for ${auditDoc.id}:`,
        verificationSnapshot.size
    );

    const verifications = verificationSnapshot.docs.map((doc) => ({
      id: doc.id,
      ...doc.data(),
    }));

    auditHistory.push({
      documentType: auditDoc.id,
      ...auditData,
      verifications,
    });
  }

  return auditHistory;
}


