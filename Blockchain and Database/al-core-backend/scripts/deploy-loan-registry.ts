/* 
Connects to the Hardhat network.
Deploys the LoanRegistry contract.
Waits for deployment to finish.
Prints the contract address.
*/

import { network } from "hardhat";

const { ethers } = await network.connect();

async function main() {
  console.log("Deploying LoanRegistry...");

  const registry = await ethers.deployContract("LoanRegistry");

  await registry.waitForDeployment();

  const address = await registry.getAddress();

  console.log("LoanRegistry deployed successfully!");
  console.log("Contract address:", address);
}

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
