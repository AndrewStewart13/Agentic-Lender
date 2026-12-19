
import fs from "node:fs";

const token = process.argv[2];

if (!token) {
  console.error("Usage: node scripts/testDocumentRegistration.mjs <ID_TOKEN>");
  process.exit(1);
}

const file = new Blob(
  [fs.readFileSync("test-document.txt")],
  { type: "text/plain" }
);

const form = new FormData();
form.append("documentType", "CreditMemo");
form.append("document", file, "test-document.txt");

const response = await fetch(
  "http://localhost:3000/api/loans/LOAN-TEST-012/documents/register",
  {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
    },
    body: form,
  }
);

console.log("HTTP Status:", response.status);
console.log("Response:", await response.text());
