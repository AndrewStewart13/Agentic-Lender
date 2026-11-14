
import { loanRegistry, wallet } from "../src/blockchain/loanRegistry.js";

async function main() {
  console.log("Checking blockchain connection...");

  const owner = await loanRegistry.owner();
  const walletAddress = await wallet.getAddress();

  console.log("Connected successfully!");
  console.log("Wallet address:", walletAddress);
  console.log("Contract owner:", owner);

  if (owner.toLowerCase() === walletAddress.toLowerCase()) {
    console.log("Wallet is the contract owner.");
  } else {
    console.log("Warning: Wallet is not the contract owner.");
  }
}

main().catch((error) => {
  console.error("Connection test failed:", error);
  process.exitCode = 1;
});
