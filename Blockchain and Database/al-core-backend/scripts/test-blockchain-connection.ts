import { loanRegistry, wallet } from "../src/blockchain/loanRegistry.js";

async function main() {
  console.log("Checking blockchain connection...");

  // Read the contract owner
  const owner = await loanRegistry.owner();

  console.log("Connected successfully!");
  console.log("Wallet address:", wallet.address);
  console.log("Contract owner:", owner);

  if (owner.toLowerCase() === wallet.address.toLowerCase()) {
    console.log("Wallet is the contract owner.");
  } else {
    console.log("Warning: Wallet is not the contract owner.");
  }
}

main().catch((error) => {
  console.error("Connection test failed:", error);
  process.exitCode = 1;
});