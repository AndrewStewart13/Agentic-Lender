
import { verifyDocument } from "../src/services/documentAuditService.js";

async function main() {
  const loanId = "LOAN-TEST-005";
  const documentType = "CreditMemo" as const;

  // This must exactly match the sample document registered earlier.
  const originalDocument = Buffer.from(
    "AL-Core test credit memo for LOAN-TEST-005. Version 1.",
    "utf8"
  );

  // This document has been deliberately modified.
  const modifiedDocument = Buffer.from(
    "AL-Core test credit memo for LOAN-TEST-005. Version 2.",
    "utf8"
  );

  console.log("Testing original document...");
  const originalResult = await verifyDocument(
    loanId,
    documentType,
    originalDocument
  );

  console.log("Original document status:", originalResult.status);

  console.log("\nTesting modified document...");
  const modifiedResult = await verifyDocument(
    loanId,
    documentType,
    modifiedDocument
  );

  console.log("Modified document status:", modifiedResult.status);

  if (
    originalResult.status === "VALID" &&
    modifiedResult.status === "INVALID"
  ) {
    console.log("\nDocument integrity tests PASSED!");
  } else {
    throw new Error("Document integrity tests FAILED.");
  }
}

main().catch((error) => {
  console.error("Verification test failed:", error);
  process.exitCode = 1;
});
