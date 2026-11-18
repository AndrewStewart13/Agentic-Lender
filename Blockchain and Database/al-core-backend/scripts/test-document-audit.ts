/*
This script tests the blockchain-backed document audit functionality for a test loan 
(LOAN-TEST-006)

It processes three document types:
  - CreditMemo
  - PropertyValuation
  - UnderwriterApproval

  For each document, the script:
1. Checks that the test loan exists on the blockchain and creates it
    if it does not already exist.
2. Registers the document's cryptographic hash on the blockchain
    if it has not already been registered.
3. Verifies the document by comparing its submitted hash with the
    hash stored on the blockchain.
4. Saves the verification result and history in Firestore.

iT skips PropertyValuation registration because it has already been registered
*/
import { registerDocumentHash, verifyDocument, type AuditDocumentType, } from "../src/services/documentAuditService.js";
import { loanRegistry } from "../src/blockchain/loanRegistry.js";
import { ethers } from "ethers";


async function main() {
    const loanId = "LOAN-TEST-006";

    const borrowerId = ethers.id("BORROWER-TEST-006");

    console.log("Creating test loan on the new contract...");

    const loanExists = await loanRegistry.loanExists(ethers.id(loanId));

    if (!loanExists) {
    const transaction = await loanRegistry.createLoanNote(
        ethers.id(loanId),
        borrowerId,
        0,          // Mortgage
        25000000n,  // €250,000 in cents
        650,        // 6.50% APR
        240         // 240 months
    );

    await transaction.wait();
    console.log("Test loan created successfully.");
    } else {
    console.log("Test loan already exists.");
    }
    
    // Define the three document types that belong to this loan.
    const documents: {
            documentType: AuditDocumentType;
            content: string;
            alreadyRegistered: boolean;
        }[] = [
        {
            // Credit memo document
            documentType: "CreditMemo",
            content: "AL-Core test credit memo for LOAN-TEST-006. Version 1.",

            // This document has not been registered yet.
            alreadyRegistered: false,
        },
        {
            // Property valuation document
            documentType: "PropertyValuation",

            // Keep this text exactly the same as the original registered document.
            // Changing even one character would produce a different hash.
            content: "AL-Core test property valuation for LOAN-TEST-005. Version 1.",

            // This document is already registered on the blockchain.
            alreadyRegistered: true,
        },
        {
            // Underwriter approval document
            documentType: "UnderwriterApproval",
            content: "AL-Core test underwriter approval for LOAN-TEST-006. Version 1.",

            // This document has not been registered yet.
            alreadyRegistered: false,
        },
    ];

    // Process each document one at a time.
    for (const document of documents) {

        // Convert the document's text into a Buffer before hashing.
        const sampleDocument = Buffer.from(document.content, "utf8");

        console.log(`\nProcessing ${document.documentType}...`);

        // Only register documents that have not already been registered.
        // This avoids the blockchain's "Document already registered" error.
        if (!document.alreadyRegistered) {

            // Register the document's hash on the blockchain
            // and save its registration details in Firestore.
            const registration = await registerDocumentHash(
                loanId,
                document.documentType,
                sampleDocument
            );

            console.log("Registration complete:", registration);

        } else {

            // PropertyValuation was registered previously, so skip registration.
            console.log("Already registered. Skipping registration.");
        }

        // Verify the document by comparing its calculated hash
        // against the hash stored on the blockchain.
        const verification = await verifyDocument(
            loanId,
            document.documentType,
            sampleDocument
        );

        // Display the verification result in the terminal.
        console.log("Verification result:", verification);
    }
}

main().catch((error) => {
  console.error("Document audit test failed:", error);
  process.exitCode = 1;
});