
import { ethers } from "ethers";
import { FieldValue } from "firebase-admin/firestore";
import { db } from "../firebase/firebaseAdmin.js";
import { loanRegistry } from "../blockchain/loanRegistry.js";

// --------------------------------------------------
// Types
// --------------------------------------------------

type LoanType = "Mortgage" | "HELOC";

type LoanStatus =
  | "Approved"
  | "Active"
  | "Repaid"
  | "Defaulted"
  | "Cancelled";

interface IntegratedLoanInput {
  loanId: string;
  borrowerUid: string;
  assignedBrokerUid: string | null;
  loanType: LoanType;
  principalAmount: bigint;
  aprBps: number;
  termMonths: number;
  actorUid: string;
}

interface AuditEventInput {
  eventType: string;
  loanId: string;
  actorUid: string;
  metadata?: Record<string, unknown>;
}

// --------------------------------------------------
// Audit helper
// Append-only lifecycle audit events.
// --------------------------------------------------

async function recordAuditEvent(event: AuditEventInput) {
  const loanRef = db.collection("loans").doc(event.loanId);

  const result = await loanRef.collection("auditEvents").add({
    eventType: event.eventType,
    loanId: event.loanId,
    actorUid: event.actorUid,
    timestamp: FieldValue.serverTimestamp(),
    metadata: event.metadata ?? {}
  });

  console.log(
    `[AUDIT] Successfully wrote ${event.eventType}: ${result.id}`
  );

  return result.id;
}

// --------------------------------------------------
// Create integrated loan
// Firestore + blockchain + audit trail
// --------------------------------------------------

export async function createIntegratedLoan(
  loan: IntegratedLoanInput
) {
  // 1. Validate loan information.

  if (!loan.loanId || !loan.borrowerUid) {
    throw new Error("Loan ID and borrower UID are required.");
  }

  if (!loan.actorUid) {
    throw new Error("Authenticated user ID is required.");
  }

  if (loan.principalAmount <= 0n) {
    throw new Error("Principal amount must be positive.");
  }

  if (
    !Number.isInteger(loan.aprBps) ||
    loan.aprBps < 0 ||
    loan.aprBps > 10000
  ) {
    throw new Error("APR must be between 0 and 100%.");
  }

  if (
    !Number.isInteger(loan.termMonths) ||
    loan.termMonths <= 0 ||
    loan.termMonths > 600
  ) {
    throw new Error("Loan term must be between 1 and 600 months.");
  }

  if (!["Mortgage", "HELOC"].includes(loan.loanType)) {
    throw new Error("Invalid loan type.");
  }

  const loanRef = db.collection("loans").doc(loan.loanId);

  // 2. Create the loan and its first audit event atomically.

  const auditEventRef = loanRef.collection("auditEvents").doc();

  await db.runTransaction(async (transaction) => {
    transaction.create(loanRef, {
      loanId: loan.loanId,
      borrowerUid: loan.borrowerUid,
      assignedBrokerUid: loan.assignedBrokerUid,
      createdByUid: loan.actorUid,
      loanType: loan.loanType,
      principalAmount: loan.principalAmount.toString(),
      aprBps: loan.aprBps,
      termMonths: loan.termMonths,
      status: "Pending",

      blockchain: {
        status: "not_submitted",
        network: process.env.BLOCKCHAIN_NETWORK ?? "localhost",
        transactionHash: null,
        blockNumber: null
      },

      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });

    transaction.create(auditEventRef, {
      eventType: "LOAN_CREATED",
      loanId: loan.loanId,
      actorUid: loan.actorUid,
      timestamp: FieldValue.serverTimestamp(),
      metadata: {
        loanType: loan.loanType,
        principalAmount: loan.principalAmount.toString(),
        aprBps: loan.aprBps,
        termMonths: loan.termMonths,
        initialStatus: "Pending"
      }
    });
  });

  console.log(
    `[AUDIT] LOAN_CREATED event written for ${loan.loanId}`
  );

  // 3. Prepare blockchain identifiers.

  const loanIdHash = ethers.id(loan.loanId);
  const borrowerIdHash = ethers.id(loan.borrowerUid);

  const loanTypeValue =
    loan.loanType === "Mortgage" ? 0 : 1;

  const registry = loanRegistry as any;

  let blockchainTransaction: any;

  // 4. Submit the loan to the blockchain.

  try {
    blockchainTransaction = await registry.createLoanNote(
      loanIdHash,
      borrowerIdHash,
      loanTypeValue,
      loan.principalAmount,
      loan.aprBps,
      loan.termMonths
    );
  } catch (error) {
    const errorMessage = error instanceof Error
      ? error.message
      : "Unknown blockchain submission error";

    await loanRef.update({
      "blockchain.status": "failed",
      "blockchain.error": errorMessage,
      updatedAt: FieldValue.serverTimestamp()
    });

    await recordAuditEvent({
      eventType: "BLOCKCHAIN_FAILED",
      loanId: loan.loanId,
      actorUid: loan.actorUid,
      metadata: {
        stage: "submission",
        error: errorMessage
      }
    });

    throw error;
  }

  const transactionHash = blockchainTransaction.hash;

  // 5. Record blockchain submission.

  await loanRef.update({
    "blockchain.status": "submitted",
    "blockchain.transactionHash": transactionHash,
    updatedAt: FieldValue.serverTimestamp()
  });

  await recordAuditEvent({
    eventType: "BLOCKCHAIN_SUBMITTED",
    loanId: loan.loanId,
    actorUid: loan.actorUid,
    metadata: {
      transactionHash,
      network: process.env.BLOCKCHAIN_NETWORK ?? "localhost"
    }
  });

  // 6. Wait for blockchain confirmation.

  let receipt: any;

  try {
    receipt = await blockchainTransaction.wait();

    if (!receipt || receipt.status !== 1) {
      throw new Error("Blockchain transaction was not confirmed.");
    }
  } catch (error) {
    const errorMessage = error instanceof Error
      ? error.message
      : "Unknown blockchain confirmation error";

    await loanRef.update({
      "blockchain.status": "confirmation_failed",
      "blockchain.transactionHash": transactionHash,
      "blockchain.error": errorMessage,
      updatedAt: FieldValue.serverTimestamp()
    });

    await recordAuditEvent({
      eventType: "BLOCKCHAIN_FAILED",
      loanId: loan.loanId,
      actorUid: loan.actorUid,
      metadata: {
        stage: "confirmation",
        transactionHash,
        error: errorMessage
      }
    });

    throw error;
  }

  // 7. Record successful blockchain confirmation.

  await loanRef.update({
    status: "Pending",
    "blockchain.status": "confirmed",
    "blockchain.blockNumber": receipt.blockNumber,
    updatedAt: FieldValue.serverTimestamp()
  });

  await recordAuditEvent({
    eventType: "BLOCKCHAIN_CONFIRMED",
    loanId: loan.loanId,
    actorUid: loan.actorUid,
    metadata: {
      transactionHash,
      blockNumber: receipt.blockNumber,
      network: process.env.BLOCKCHAIN_NETWORK ?? "localhost"
    }
  });

  console.log(
    `[BLOCKCHAIN] Loan ${loan.loanId} confirmed in block ${receipt.blockNumber}`
  );

  return {
    success: true,
    loanId: loan.loanId,
    transactionHash,
    blockNumber: receipt.blockNumber
  };
}

// --------------------------------------------------
// Update integrated loan status
// Blockchain + Firestore + audit trail
// --------------------------------------------------

export async function updateIntegratedLoanStatus(
  loanId: string,
  newStatus: LoanStatus,
  actorUid: string
) {
  if (!loanId) {
    throw new Error("Loan ID is required.");
  }

  if (!actorUid) {
    throw new Error("Authenticated user ID is required.");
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

  const previousStatus = loanData.status as string;

  if (previousStatus === newStatus) {
    throw new Error("Loan status unchanged.");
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

  // 1. Submit status update to blockchain.

  const transaction = await registry.updateLoanStatus(
    loanIdHash,
    statusValues[newStatus]
  );

  // 2. Wait for blockchain confirmation.

  const receipt = await transaction.wait();

  if (!receipt || receipt.status !== 1) {
    throw new Error("Blockchain status update failed.");
  }

  // 3. Update Firestore after blockchain confirmation.

  await loanRef.update({
    status: newStatus,
    "blockchain.lastStatusTransactionHash": transaction.hash,
    "blockchain.lastStatusBlockNumber": receipt.blockNumber,
    updatedAt: FieldValue.serverTimestamp()
  });

  // 4. Append status-change audit event.

  await recordAuditEvent({
    eventType: "LOAN_STATUS_UPDATED",
    loanId,
    actorUid,
    metadata: {
      previousStatus,
      newStatus,
      transactionHash: transaction.hash,
      blockNumber: receipt.blockNumber
    }
  });

  console.log(
    `[AUDIT] Loan ${loanId} status changed from ${previousStatus} to ${newStatus}`
  );

  return {
    success: true,
    loanId,
    previousStatus,
    newStatus,
    transactionHash: transaction.hash,
    blockNumber: receipt.blockNumber
  };
}
