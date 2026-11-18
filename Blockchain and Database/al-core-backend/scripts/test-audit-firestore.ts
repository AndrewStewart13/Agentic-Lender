
import { db } from "../src/firebase/firebaseAdmin.js";
import { loanRegistry } from "../src/blockchain/loanRegistry.js";
import { ethers } from "ethers";

async function main() {
  const loanId = "LOAN-TEST-005";

  const documentTypes = [
    { name: "CreditMemo", index: 0 },
    { name: "PropertyValuation", index: 1 },
    { name: "UnderwriterApproval", index: 2 },
  ];

  console.log(`Checking audit records for ${loanId}...`);

  for (const documentType of documentTypes) {
    console.log("\n-----------------------------------");
    console.log("Document type:", documentType.name);

    try {
      // Check blockchain
      const blockchainHash = await loanRegistry.getDocumentHash(
        ethers.id(loanId),
        documentType.index
      );

      console.log("Blockchain hash:", blockchainHash);

      // Check Firestore
      const auditDoc = await db
        .collection("loans")
        .doc(loanId)
        .collection("auditTrail")
        .doc(documentType.name)
        .get();

      if (!auditDoc.exists) {
        console.log("Firestore record: NOT FOUND");
        console.log("Hash comparison: NOT CHECKED");
        continue;
      }

      const auditData = auditDoc.data();

      console.log("Firestore record: FOUND");
      console.log("Document hash:", auditData?.documentHash);
      console.log("Transaction hash:", auditData?.transactionHash);
      console.log("Block number:", auditData?.blockNumber);

      console.log(
        "Hash comparison:",
        auditData?.documentHash?.toLowerCase() ===
          blockchainHash.toLowerCase()
          ? "PASSED"
          : "FAILED"
      );
    } catch (error) {
      console.log(
        "Could not verify this document type:",
        error instanceof Error ? error.message : error
      );
    }
  }

  console.log("\nAudit Firestore test complete.");
}

main().catch((error) => {
  console.error("Audit verification failed:", error);
  process.exitCode = 1;
});
