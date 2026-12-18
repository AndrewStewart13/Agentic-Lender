
import { updateIntegratedLoanStatus } from "../src/services/integratedLoanService.js";
import { db } from "../src/firebase/firebaseAdmin.js";

async function main() {
  console.log("Updating LOAN-TEST-005 to Repaid...");

  const result = await updateIntegratedLoanStatus(
    "LOAN-TEST-005",
    "Repaid",
    "DsCoyK7IJeZLAe5BgXfNNLmkQr63"
  );

  console.log("Loan status updated successfully!");
  console.log("Loan ID:", result.loanId);
  console.log("New status:", result.newStatus);
  console.log("Transaction hash:", result.transactionHash);
  console.log("Block number:", result.blockNumber);

  // Verify the Firestore record
  const loan = await db.collection("loans")
    .doc("LOAN-TEST-005")
    .get();

  console.log("Firestore status:", loan.data()?.status);
  console.log(
    "Blockchain status:",
    loan.data()?.blockchain?.status
  );

  // Verify the audit events
  const auditEvents = await db.collection("loans")
    .doc("LOAN-TEST-005")
    .collection("auditEvents")
    .orderBy("timestamp", "asc")
    .get();

  console.log("Audit event count:", auditEvents.size);
  auditEvents.forEach((event) => {
    console.log("Audit event:", event.data());
  });
}

main().catch((error) => {
  console.error("Loan status update failed:", error);
  process.exitCode = 1;
});
