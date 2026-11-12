
import { ethers } from "ethers";
import { loanRegistry } from "../blockchain/loanRegistry.js";

type LoanType = "Mortgage" | "HELOC";

interface CreateLoanInput {
  loanId: string;
  borrowerPublicId: string;
  loanType: LoanType;
  principalAmount: bigint;
  aprBps: number;
  termMonths: number;
}

export async function createLoanOnBlockchain(
  loan: CreateLoanInput
) {
  // Validate loan information
  if (!loan.loanId || !loan.borrowerPublicId) {
    throw new Error("Loan ID and borrower ID are required.");
  }

  if (loan.principalAmount <= 0n) {
    throw new Error("Principal amount must be positive.");
  }

  if (loan.aprBps < 0 || loan.aprBps > 10000) {
    throw new Error("APR must be between 0 and 100%.");
  }

  if (loan.termMonths <= 0) {
    throw new Error("Loan term must be positive.");
  }

  // Hash identifiers before storing them on-chain
  const loanIdHash = ethers.id(loan.loanId);
  const borrowerIdHash = ethers.id(loan.borrowerPublicId);

  // Convert loan type into the Solidity enum value
  const loanTypeValue = loan.loanType === "Mortgage" ? 0 : 1;

  // Submit blockchain transaction
  const registry = loanRegistry as any;

  const transaction = await registry.createLoanNote(
    loanIdHash,
    borrowerIdHash,
    loanTypeValue,
    loan.principalAmount,
    loan.aprBps,
    loan.termMonths
  );

  // Wait for transaction confirmation
  const receipt = await transaction.wait();

  if (!receipt || receipt.status !== 1) {
    throw new Error("Loan registration transaction failed.");
  }

  return {
    success: true,
    loanIdHash,
    transactionHash: receipt.hash,
    blockNumber: receipt.blockNumber
  };
}


type LoanStatus =
  | "Pending"
  | "Approved"
  | "Active"
  | "Repaid"
  | "Defaulted"
  | "Cancelled";

export async function updateLoanStatusOnBlockchain(
  loanId: string,
  newStatus: LoanStatus
) {
  if (!loanId) {
    throw new Error("Loan ID is required.");
  }

  const statusValues: Record<LoanStatus, number> = {
    Pending: 0,
    Approved: 1,
    Active: 2,
    Repaid: 3,
    Defaulted: 4,
    Cancelled: 5
  };

  const loanIdHash = ethers.id(loanId);
  const statusValue = statusValues[newStatus];

  const registry = loanRegistry as any;

  // Submit the status update
  const transaction = await registry.updateLoanStatus(
    loanIdHash,
    statusValue
  );

  // Wait for blockchain confirmation
  const receipt = await transaction.wait();

  if (!receipt || receipt.status !== 1) {
    throw new Error("Loan status update failed.");
  }

  // Read the updated loan
  const updatedLoan = await registry.getLoanNote(loanIdHash);

  return {
    success: true,
    loanId,
    newStatus,
    transactionHash: receipt.hash,
    blockNumber: receipt.blockNumber,
    storedStatus: Number(updatedLoan.status)
  };
}
