import { db } from "../src/firebase/firebaseAdmin.js";
import { FieldValue } from "firebase-admin/firestore";

async function main() {
  console.log("Creating a test loan in Firestore...");

  const loanId = "LOAN-TEST-001";

  const loanData = {
    loanId,
    borrowerPublicId: "BORROWER-TEST-001",
    loanType: "Mortgage",
    principalAmount: 25000000,
    aprBps: 650,
    termMonths: 240,
    status: "Active",
    blockchain: {
      status: "confirmed",
      network: "localhost",
      transactionHash:
        "0x43123e5865ed7be588cd909c10de2d3e38b8470be9842f69ce7b111f451071c5"
    },
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp()
  };

  await db.collection("loans").doc(loanId).create(loanData);

  console.log("Loan saved successfully!");

  const savedLoan = await db.collection("loans").doc(loanId).get();

  console.log("Saved loan:");
  console.log(savedLoan.data());
}

main().catch((error) => {
  console.error("Firestore loan creation failed:", error);
  process.exitCode = 1;
});