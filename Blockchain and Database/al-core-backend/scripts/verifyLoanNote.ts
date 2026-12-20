
import { ethers } from "ethers";
import { loanRegistry } from "../src/blockchain/loanRegistry.js";

async function main() {
  const loanId = "LOAN-TEST-013";
  const loanIdHash = ethers.id(loanId);

  const exists = await loanRegistry.loanExists(loanIdHash);

  if (!exists) {
    throw new Error("Loan does not exist on the blockchain.");
  }

  const note = await loanRegistry.getLoanNote(loanIdHash);

  console.log("\nBlockchain Loan Note Verification");
  console.log("---------------------------------");
  console.log("Loan ID hash:", note.loanId);
  console.log("Borrower public ID hash:", note.borrowerPublicId);
  console.log("Loan type:", Number(note.loanType) === 0 ? "Mortgage" : "HELOC");
  console.log("Principal:", note.principalAmount.toString());
  console.log("APR (basis points):", note.aprBps.toString());
  console.log("Term (months):", note.termMonths.toString());
  console.log("Status:", Number(note.status));
  console.log("Created at:", new Date(Number(note.createdAt) * 1000).toISOString());

  console.log("\nBlockchain verification successful.");
}

main().catch((error) => {
  console.error("Verification failed:", error);
  process.exitCode = 1;
});
