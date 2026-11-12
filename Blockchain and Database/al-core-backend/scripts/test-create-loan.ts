
import { createLoanOnBlockchain } from "../src/services/loanService.js";
import { loanRegistry } from "../src/blockchain/loanRegistry.js";

async function main() {
  console.log("Registering a sample mortgage loan...");

  const result = await createLoanOnBlockchain({
    loanId: "LOAN-TEST-001",
    borrowerPublicId: "BORROWER-TEST-001",
    loanType: "Mortgage",
    principalAmount: 25000000n,
    aprBps: 650,
    termMonths: 240
  });

  console.log("Loan registered successfully!");
  console.log("Transaction hash:", result.transactionHash);
  console.log("Block number:", result.blockNumber);

  // Verify that the loan exists on the blockchain
  const exists = await loanRegistry.loanExists(result.loanIdHash);

  console.log("Loan exists on blockchain:", exists);

  // Read the stored loan details
  const loan = await loanRegistry.getLoanNote(result.loanIdHash);

  console.log("Stored loan details:");
  console.log("Principal:", loan.principalAmount.toString());
  console.log("APR (basis points):", loan.aprBps.toString());
  console.log("Term (months):", loan.termMonths.toString());
  console.log("Status:", loan.status.toString());
}

main().catch((error) => {
  console.error("Loan registration failed:", error);
  process.exitCode = 1;
});
