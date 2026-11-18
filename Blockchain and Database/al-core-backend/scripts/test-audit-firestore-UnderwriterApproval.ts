
import { db } from "../src/firebase/firebaseAdmin.js";
import { loanRegistry } from "../src/blockchain/loanRegistry.js";
import { ethers } from "ethers";

async function main() {
  const loanId = "LOAN-TEST-005";
  const documentType = "UnderwriterApproval";

  console.log("Checking blockchain audit record...");

  const blockchainHash = await loanRegistry.getDocumentHash(
    ethers.id(loanId),
    2
  );

  console.log("Blockchain hash:", blockchainHash);

  console.log("\nChecking Firestore audit record...");

  const auditDoc = await db
    .collection("loans")
    .doc(loanId)
    .collection("auditTrail")
    .doc(documentType)
    .get();

  if (!auditDoc.exists) {
    console.log("No Firestore audit record found.");
    console.log("The blockchain registration succeeded, but the Firestore write may not have completed.");
    return;
  }

  const auditData = auditDoc.data();

  console.log("Firestore audit record found!");
  console.log("Document type:", auditData?.documentType);
  console.log("Document hash:", auditData?.documentHash);
  console.log("Transaction hash:", auditData?.transactionHash);
  console.log("Block number:", auditData?.blockNumber);

  console.log(
    "\nHash comparison:",
    auditData?.documentHash === blockchainHash
      ? "PASSED"
      : "FAILED"
  );
}

main().catch((error) => {
  console.error("Audit verification failed:", error);
  process.exitCode = 1;
});
