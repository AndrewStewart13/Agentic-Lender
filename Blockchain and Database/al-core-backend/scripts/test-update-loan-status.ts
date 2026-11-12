
import {
  updateLoanStatusOnBlockchain
} from "../src/services/loanService.js";

async function main() {
  console.log("Activating approved loan...");

  const activation = await updateLoanStatusOnBlockchain(
    "LOAN-TEST-001",
    "Active"
  );

  console.log("Loan activated successfully!");
  console.log("Transaction hash:", activation.transactionHash);
  console.log("Stored status:", activation.storedStatus);
}

main().catch((error) => {
  console.error("Status update failed:", error);
  process.exitCode = 1;
});
