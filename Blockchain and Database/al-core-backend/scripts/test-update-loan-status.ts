
import {
  updateIntegratedLoanStatus
} from "../src/services/integratedLoanService.js";

async function main() {
  console.log("Activating approved loan...");

  const activation = await updateIntegratedLoanStatus(
    "LOAN-TEST-001",
    "Active",
    "DsCoyK7IJeZLAe5BgXfNNLmkQr63"
  );

  console.log("Loan activated successfully!");
  console.log("Transaction hash:", activation.transactionHash);
  console.log("Stored status:", activation.newStatus);
}

main().catch((error) => {
  console.error("Status update failed:", error);
  process.exitCode = 1;
});
