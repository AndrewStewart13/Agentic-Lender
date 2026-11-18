/*
This script checks that document audit records stored in Firestore
match the corresponding document hashes registered on the blockchain.

It checks three document types:
  - CreditMemo
  - PropertyValuation
  - UnderwriterApproval
 
For each document, the script:
  1. Retrieves its registered hash from the blockchain.
  2. Retrieves its audit record from Firestore.
  3. Displays the document hash, transaction hash and block number.
  4. Compares the Firestore document hash with the blockchain hash.
  5. Reports whether the hashes match (PASSED) or differ (FAILED).


 
Difference from test-document-audit.ts:
  - test-document-audit.ts tests document registration and verification.
    It registers document hashes on the blockchain when necessary,
    verifies submitted documents and records verification results in Firestore.
 
  - test-audit-firestore.ts checks the consistency of existing audit records
    by comparing the hashes stored in Firestore against those on the blockchain.
    It does not register documents or perform document content verification.
 
   Together, these scripts test both the document audit process and
   the consistency of the stored audit records.
 */

// Import the Firestore database connection.
import { db } from "../src/firebase/firebaseAdmin.js";

// Import the deployed LoanRegistry smart contract connection.
import { loanRegistry } from "../src/blockchain/loanRegistry.js";

// Import ethers to convert the loan ID into its blockchain-compatible hash.
import { ethers } from "ethers";


async function main() {

  // Specify the loan whose document audit records will be checked.
  const loanId = "LOAN-TEST-005";

  // Define the three supported document types and their corresponding
  // enum indexes used by the LoanRegistry smart contract.
  const documentTypes = [
    { name: "CreditMemo", index: 0 },
    { name: "PropertyValuation", index: 1 },
    { name: "UnderwriterApproval", index: 2 },
  ];

  console.log(`Checking audit records for ${loanId}...`);

  // Loop through each document type and verify its audit information.
  for (const documentType of documentTypes) {

    console.log("\n-----------------------------------");
    console.log("Document type:", documentType.name);

    try {

      // Check the blockchain:
      // Retrieve the registered document hash from the LoanRegistry contract.
      // ethers.id() converts the loan ID into the hash format expected by the contract.
      const blockchainHash = await loanRegistry.getDocumentHash(
        ethers.id(loanId),
        documentType.index
      );

      console.log("Blockchain hash:", blockchainHash);


      // Check Firestore:
      // Retrieve the audit record for this loan and document type.
      const auditDoc = await db
        .collection("loans")
        .doc(loanId)
        .collection("auditTrail")
        .doc(documentType.name)
        .get();


      // Check whether a corresponding Firestore audit record exists.
      if (!auditDoc.exists) {

        // If no record exists, report that it could not be found.
        console.log("Firestore record: NOT FOUND");
        console.log("Hash comparison: NOT CHECKED");

        // Move on to the next document type.
        continue;
      }


      // Extract the stored audit information from the Firestore document.
      const auditData = auditDoc.data();

      console.log("Firestore record: FOUND");

      // Display the document hash stored in Firestore.
      console.log("Document hash:", auditData?.documentHash);

      // Display the blockchain transaction used to register the document.
      console.log("Transaction hash:", auditData?.transactionHash);

      // Display the blockchain block number containing the registration.
      console.log("Block number:", auditData?.blockNumber);


      // Compare the Firestore document hash against the blockchain hash.
      // toLowerCase() ensures that differences in letter casing
      // do not incorrectly cause the comparison to fail.
      console.log(
        "Hash comparison:",
        auditData?.documentHash?.toLowerCase() ===
          blockchainHash.toLowerCase()
          ? "PASSED"
          : "FAILED"
      );

    } catch (error) {

      // Handle errors for the current document type without stopping
      // the checks for the remaining document types.
      console.log(
        "Could not verify this document type:",
        error instanceof Error ? error.message : error
      );
    }
  }

  // Display a final message once all three document types have been checked.
  console.log("\nAudit Firestore test complete.");
}


// Run the main function and handle any unexpected errors.
main().catch((error) => {
  console.error("Audit verification failed:", error);

  // Set the process exit code to indicate that the script encountered an error.
  process.exitCode = 1;
});
