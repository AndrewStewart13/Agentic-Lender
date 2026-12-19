import { ethers } from "ethers";
import { loanRegistry, provider } from "../src/blockchain/loanRegistry.js";

async function main() {
  const address = await loanRegistry.getAddress();

  const network = await provider.getNetwork();
  const code = await provider.getCode(address);

  const transactionHash =
    "0x738fe6a7578d5202ce40a311a1a177ce8b65252c3fabefc1e533214eefa9231e";

  const receipt = await provider.getTransactionReceipt(transactionHash);

  console.log("\n--- BLOCKCHAIN DIAGNOSTICS ---");

  console.log("Network chain ID:", network.chainId.toString());
  console.log("Contract address:", address);
  console.log("Contract bytecode length:", code.length);
  console.log("Contract deployed:", code !== "0x");

  console.log(
    "getDocumentHash selector:",
    loanRegistry.interface.getFunction("getDocumentHash")?.selector
  );

  console.log("\n--- REGISTRATION TRANSACTION ---");

  if (receipt) {
    console.log("Transaction status:", receipt.status);
    console.log("Transaction destination:", receipt.to);
    console.log("Transaction block:", receipt.blockNumber);
    console.log("Events emitted:", receipt.logs.length);
  } else {
    console.log("Transaction receipt not found.");
  }
}

main().catch(console.error);