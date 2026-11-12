/*
dotenv/config	            Loads your .env variables
JsonRpcProvider	            Connects to your local Hardhat blockchain
Wallet	                    Creates a blockchain account using your test private key
ethers.Contract	            Connects to your deployed LoanRegistry contract
LoanRegistryArtifact.abi	Gives Ethers.js the contract's available functions
*/
import "dotenv/config";
import { ethers } from "ethers";
import LoanRegistryArtifact from "../../artifacts/contracts/LoanRegistry.sol/LoanRegistry.json" with { type: "json" };

const rpcUrl = process.env.LOCAL_RPC_URL;
const privateKey = process.env.LOCAL_PRIVATE_KEY;
const contractAddress = process.env.LOAN_REGISTRY_ADDRESS;

if (!rpcUrl || !privateKey || !contractAddress) {
  throw new Error("Missing blockchain environment variables. Check your .env file.");
}

const provider = new ethers.JsonRpcProvider(rpcUrl);

const wallet = new ethers.NonceManager(
  new ethers.Wallet(privateKey, provider)
);

export const loanRegistry = new ethers.Contract(
  contractAddress,
  LoanRegistryArtifact.abi,
  wallet
);

export { provider, wallet };
