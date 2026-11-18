
import { createHash } from "node:crypto";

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


import { ethers } from "ethers";
import { loanRegistry } from "../blockchain/loanRegistry.js";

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

  return {
    loanId,
    documentType,
    submittedHash,
    registeredHash,
    isValid,
    status: isValid ? "VALID" : "INVALID",
  };
}


