
import { updateIntegratedLoanStatus } from "../src/services/integratedLoanService.js";
import { db } from "../src/firebase/firebaseAdmin.js";

async function main() {
  console.log("Approving LOAN-TEST-002...");

  const result = await updateIntegratedLoanStatus(
    "LOAN-TEST-002",
    "Approved"
  );

  console.log("Loan status updated successfully!");
  console.log("Loan ID:", result.loanId);
  console.log("New status:", result.newStatus);
  console.log("Transaction hash:", result.transactionHash);
  console.log("Block number:", result.blockNumber);

  // Verify the Firestore record
  const loan = await db.collection("loans")
    .doc("LOAN-TEST-002")
    .get();

  console.log("Firestore status:", loan.data()?.status);
  console.log(
    "Blockchain status:",
    loan.data()?.blockchain?.status
  );
}

main().catch((error) => {
  console.error("Loan status update failed:", error);
  process.exitCode = 1;
});
