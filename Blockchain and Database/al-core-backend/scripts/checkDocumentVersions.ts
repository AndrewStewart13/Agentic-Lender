import { ethers } from "ethers";
import { loanRegistry, provider } from "../src/blockchain/loanRegistry.js";

async function main() {
  const loanId = "LOAN-TEST-013";
  const documentType = 1; // PropertyValuation

  const blockchainLoanId = ethers.id(loanId);

  console.log("\n--- DOCUMENT VERSION DIAGNOSTICS ---");
  console.log("Loan ID:", loanId);
  console.log("Document type: PropertyValuation");

  const latestVersion = Number(
    await loanRegistry.getLatestDocumentVersion(
      blockchainLoanId,
      documentType
    )
  );

  console.log("Latest version:", latestVersion);

  for (let version = 1; version <= latestVersion; version++) {
    const hash = await loanRegistry.getDocumentHashVersion(
      blockchainLoanId,
      documentType,
      version
    );

    console.log(`\nVersion ${version}:`);
    console.log("Document hash:", hash);
  }

  const address = await loanRegistry.getAddress();
  console.log("\nContract address:", address);

  const network = await provider.getNetwork();
  console.log("Chain ID:", network.chainId.toString());
}

main().catch((error) => {
  console.error("Version diagnostic failed:", error);
  process.exitCode = 1;
});