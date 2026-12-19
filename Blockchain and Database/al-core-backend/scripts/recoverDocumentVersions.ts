import { ethers } from "ethers";
import { Timestamp, FieldValue } from "firebase-admin/firestore";
import { db } from "../src/firebase/firebaseAdmin.js";
import { loanRegistry, provider } from "../src/blockchain/loanRegistry.js";

async function main() {
  const loanId = "LOAN-TEST-013";
  const documentType = "PropertyValuation";
  const typeNumber = 1;

  const blockchainLoanId = ethers.id(loanId);
  const contractAddress = await loanRegistry.getAddress();

  const versions = [
    {
      version: 1,
      documentHash:
        "0x3d14e449c307f7fe4cc4bbd480eb3b7f477d01724b0290afab7a0dc0370aaf1f",
      transactionHash:
        "0x8789c415ded9a2d0793d81cb13a70351e43d3e1906b1ee092b0254f2f683d66f",
      blockNumber: 9,
    },
    {
      version: 2,
      documentHash:
        "0x4a44839739bda16005e0e99dc7b12773d19c83d7b492ba4af2a3d90765f3656c",
      transactionHash:
        "0xf2402c7c10fe698224578720a06aee662579e176ec80e71ba244817c504905e5",
      blockNumber: 10,
    },
  ];

  console.log("Checking blockchain records...");

  const latestVersion = Number(
    await loanRegistry.getLatestDocumentVersion(
      blockchainLoanId,
      typeNumber
    )
  );

  if (latestVersion !== 2) {
    throw new Error(`Expected latest version 2, got ${latestVersion}.`);
  }

  // Verify every hash and transaction before writing to Firestore.
  for (const version of versions) {
    const onChainHash = await loanRegistry.getDocumentHashVersion(
      blockchainLoanId,
      typeNumber,
      version.version
    );

    if (onChainHash.toLowerCase() !== version.documentHash.toLowerCase()) {
      throw new Error(`Hash mismatch for version ${version.version}.`);
    }

    const receipt = await provider.getTransactionReceipt(
      version.transactionHash
    );

    if (
      !receipt ||
      receipt.status !== 1 ||
      receipt.blockNumber !== version.blockNumber ||
      receipt.to?.toLowerCase() !== contractAddress.toLowerCase()
    ) {
      throw new Error(
        `Transaction verification failed for version ${version.version}.`
      );
    }
  }

  console.log("Blockchain checks passed.");

  const auditRef = db
    .collection("loans")
    .doc(loanId)
    .collection("auditTrail")
    .doc(documentType);

  const batch = db.batch();

  for (const version of versions) {
    const versionRef = auditRef
      .collection("versions")
      .doc(String(version.version));

    const existing = await versionRef.get();

    if (existing.exists) {
      const existingHash = existing.data()?.documentHash;

      if (existingHash !== version.documentHash) {
        throw new Error(
          `Firestore version ${version.version} already exists with a different hash.`
        );
      }

      console.log(`Version ${version.version} already exists; preserving it.`);
      continue;
    }

    const block = await provider.getBlock(version.blockNumber);

    if (!block) {
      throw new Error(`Block ${version.blockNumber} not found.`);
    }

    batch.set(versionRef, {
      version: version.version,
      documentType,
      documentHash: version.documentHash,
      transactionHash: version.transactionHash,
      blockNumber: version.blockNumber,
      network: "localhost",
      registrationStatus: "confirmed",
      registeredAt: Timestamp.fromMillis(block.timestamp * 1000),
      recoveredFromBlockchain: true,
    });

    console.log(`Prepared version ${version.version}.`);
  }

  batch.set(
    auditRef,
    {
      documentType,
      latestVersion: 2,
      latestDocumentHash: versions[1].documentHash,
      latestTransactionHash: versions[1].transactionHash,
      latestBlockNumber: versions[1].blockNumber,
      network: "localhost",
      registrationStatus: "confirmed",
      recoveredFromBlockchain: true,
      recoveredAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  await batch.commit();

  console.log("\nRecovery completed successfully.");
  console.log("Loan:", loanId);
  console.log("Document type:", documentType);
  console.log("Versions recovered:", 2);
}

main().catch((error) => {
  console.error("Recovery failed:", error);
  process.exitCode = 1;
});