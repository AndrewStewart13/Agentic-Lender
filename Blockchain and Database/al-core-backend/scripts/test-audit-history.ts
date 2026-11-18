import { getLoanAuditHistory } from "../src/services/documentAuditService.js";

async function main() {
  const loanId = "LOAN-TEST-006";

  console.log(`Retrieving audit history for ${loanId}...\n`);

  const history = await getLoanAuditHistory(loanId);
  const typedHistory = history as any[];

  for (const document of typedHistory) {
    console.log("-----------------------------------");
    console.log("Document type:", document.documentType);
    console.log("Document hash:", document.documentHash);
    console.log("Transaction hash:", document.transactionHash);
    console.log("Block number:", document.blockNumber);

    console.log("\nVerification history:");

    for (const verification of document.verifications) {
      console.log("Verification ID:", verification.id);
      console.log("Result:", verification.result);
      console.log("Submitted hash:", verification.submittedHash);
      console.log("Registered hash:", verification.registeredHash);
      console.log("Verified at:", verification.verifiedAt?.toDate());
      console.log("");
    }
  }

  console.log("Audit history retrieval complete.");
}

main().catch((error) => {
  console.error("Audit history test failed:", error);
  process.exitCode = 1;
});