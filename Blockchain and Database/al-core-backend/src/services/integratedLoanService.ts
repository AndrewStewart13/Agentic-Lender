
import { ethers } from "ethers";
import { FieldValue } from "firebase-admin/firestore";
import { db } from "../firebase/firebaseAdmin.js";
import { loanRegistry } from "../blockchain/loanRegistry.js";

type LoanType = "Mortgage" | "HELOC";

interface IntegratedLoanInput {
  loanId: string;
  borrowerPublicId: string;
  loanType: LoanType;
  principalAmount: bigint;
  aprBps: number;
  termMonths: number;
}

export async function createIntegratedLoan(
  loan: IntegratedLoanInput
) {
  // 1. Validate the loan information
  if (!loan.loanId || !loan.borrowerPublicId) {
    throw new Error("Loan ID and borrower ID are required.");
  }

  if (loan.principalAmount <= 0n) {
    throw new Error("Principal amount must be positive.");
  }

  if (!Number.isInteger(loan.aprBps) ||
      loan.aprBps < 0 || loan.aprBps > 10000) {
    throw new Error("APR must be between 0 and 100%.");
  }

  if (!Number.isInteger(loan.termMonths) ||
      loan.termMonths <= 0) {
    throw new Error("Loan term must be positive.");
  }

  const loanRef = db.collection("loans").doc(loan.loanId);

  // 2. Create the initial Firestore record
  await loanRef.create({
    loanId: loan.loanId,
    borrowerPublicId: loan.borrowerPublicId,
    loanType: loan.loanType,
    principalAmount: loan.principalAmount.toString(),
    aprBps: loan.aprBps,
    termMonths: loan.termMonths,
    status: "Pending",
    blockchain: {
      status: "not_submitted",
      network: "localhost",
      transactionHash: null,
      blockNumber: null
    },
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp()
  });

  let transactionHash: string | null = null;

  try {
    // 3. Prepare blockchain identifiers
    const loanIdHash = ethers.id(loan.loanId);
    const borrowerIdHash = ethers.id(loan.borrowerPublicId);
    const loanTypeValue =
      loan.loanType === "Mortgage" ? 0 : 1;

    const registry = loanRegistry as any;

    // 4. Submit the loan to the blockchain
    const transaction = await registry.createLoanNote(
      loanIdHash,
      borrowerIdHash,
      loanTypeValue,
      loan.principalAmount,
      loan.aprBps,
      loan.termMonths
    );

    transactionHash = transaction.hash;

    // 5. Record the submitted transaction
    await loanRef.update({
      "blockchain.status": "submitted",
      "blockchain.transactionHash": transactionHash,
      updatedAt: FieldValue.serverTimestamp()
    });

    // 6. Wait for blockchain confirmation
    const receipt = await transaction.wait();

    if (!receipt || receipt.status !== 1) {
      throw new Error("Blockchain transaction was not confirmed.");
    }

    // 7. Update Firestore after confirmation
    await loanRef.update({
      status: "Pending",
      "blockchain.status": "confirmed",
      "blockchain.blockNumber": receipt.blockNumber,
      updatedAt: FieldValue.serverTimestamp()
    });

    return {
      success: true,
      loanId: loan.loanId,
      transactionHash,
      blockNumber: receipt.blockNumber
    };

  } catch (error) {
    // 8. Record the failure without hiding any transaction hash
    await loanRef.update({
      "blockchain.status": transactionHash
        ? "confirmation_failed"
        : "failed",
      "blockchain.transactionHash": transactionHash,
      "blockchain.error": error instanceof Error
        ? error.message
        : "Unknown blockchain error",
      updatedAt: FieldValue.serverTimestamp()
    });

    throw error;
  }
}


type LoanStatus =
  | "Approved"
  | "Active"
  | "Repaid"
  | "Defaulted"
  | "Cancelled";

export async function updateIntegratedLoanStatus(
  loanId: string,
  newStatus: LoanStatus
) {
  if (!loanId) {
    throw new Error("Loan ID is required.");
  }

  const loanRef = db.collection("loans").doc(loanId);
  const loanSnapshot = await loanRef.get();

  if (!loanSnapshot.exists) {
    throw new Error("Loan not found in Firestore.");
  }

  const loanData = loanSnapshot.data()!;

  if (loanData.blockchain?.status !== "confirmed") {
    throw new Error("Loan is not confirmed on the blockchain.");
  }

  const statusValues: Record<LoanStatus, number> = {
    Approved: 1,
    Active: 2,
    Repaid: 3,
    Defaulted: 4,
    Cancelled: 5
  };

  const loanIdHash = ethers.id(loanId);
  const registry = loanRegistry as any;

  // Submit the status update to the blockchain
  const transaction = await registry.updateLoanStatus(
    loanIdHash,
    statusValues[newStatus]
  );

  const receipt = await transaction.wait();

  if (!receipt || receipt.status !== 1) {
    throw new Error("Blockchain status update failed.");
  }

  // Update Firestore only after blockchain confirmation
  await loanRef.update({
    status: newStatus,
    "blockchain.lastStatusTransactionHash": receipt.hash,
    "blockchain.lastStatusBlockNumber": receipt.blockNumber,
    updatedAt: FieldValue.serverTimestamp()
  });

  return {
    success: true,
    loanId,
    newStatus,
    transactionHash: receipt.hash,
    blockNumber: receipt.blockNumber
  };
}

