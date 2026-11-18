
import { createIntegratedLoan } from "../src/services/integratedLoanService.js";

async function main() {
  console.log("Starting integrated loan registration...");

  const result = await createIntegratedLoan({
    loanId: "LOAN-TEST-005",
    borrowerPublicId: "BORROWER-TEST-005",
    loanType: "Mortgage",
    principalAmount: 30000000n,
    aprBps: 575,
    termMonths: 240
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
