
import { createIntegratedLoan } from "../src/services/integratedLoanService.js";

async function main() {
  console.log("Starting integrated loan registration...");

  const result = await createIntegratedLoan({
    loanId: "LOAN-TEST-TEST",
    borrowerUid: "BORROWER-TEST-TEST",
    assignedBrokerUid: null,
    loanType: "Mortgage",
    principalAmount: 25000000n,
    aprBps: 450,
    termMonths: 240,
    actorUid: "YOUR_FIREBASE_UID"
});

  console.log("Integrated loan registered successfully!");
  console.log("Loan ID:", result.loanId);
  console.log("Transaction hash:", result.transactionHash);
  console.log("Block number:", result.blockNumber);
}

main().catch((error) => {
  console.error("Integrated loan registration failed:", error);
  process.exitCode = 1;
});
