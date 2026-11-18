
import { registerDocumentHash } from "../src/services/documentAuditService.js";
import { loanRegistry } from "../src/blockchain/loanRegistry.js";
import { ethers } from "ethers";

async function main() {
    const loanId = "LOAN-TEST-005";

    const borrowerId = ethers.id("BORROWER-TEST-005");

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

    const documentType = "UnderwriterApproval";

    // Sample text representing a final credit memo.
    const sampleDocument = Buffer.from(
        "AL-Core test underwriter approval for LOAN-TEST-005. Version 1.",
        "utf8"
    );

    console.log("Registering document audit hash...");

    const result = await registerDocumentHash(
        loanId,
        documentType,
        sampleDocument
    );

    console.log("Document hash registered successfully!");
    console.log("Loan ID:", result.loanId);
    console.log("Document type:", result.documentType);
    console.log("SHA-256 hash:", result.documentHash);
    console.log("Transaction hash:", result.transactionHash);
    console.log("Block number:", result.blockNumber);

    // Read the hash back from the smart contract.
    const storedHash = await loanRegistry.getDocumentHash(
        ethers.id(loanId),
        1
    );

    console.log("Stored blockchain hash:", storedHash);
    console.log(
        "Hash verification:",
        storedHash === result.documentHash ? "PASSED" : "FAILED"
    );
}

main().catch((error) => {
  console.error("Document audit test failed:", error);
  process.exitCode = 1;
});
