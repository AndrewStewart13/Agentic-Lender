/* 
Connects to the Hardhat network.
Deploys the LoanRegistry contract.
Waits for deployment to finish.
Prints the contract address.
*/


import { network } from "hardhat";
import { mkdir, writeFile } from "node:fs/promises";

const { ethers } = await network.connect();

async function main() {
  console.log("Deploying LoanRegistry...");

  const registry = await ethers.deployContract("LoanRegistry");
  await registry.waitForDeployment();

  const address = await registry.getAddress();
  const networkInfo = await ethers.provider.getNetwork();

  const deployment = {
    contractName: "LoanRegistry",
    network: "localhost",
    chainId: Number(networkInfo.chainId),
    address
  };

  await mkdir("deployments", { recursive: true });
  await writeFile(
    "deployments/localhost.json",
    JSON.stringify(deployment, null, 2)
  );

  console.log("LoanRegistry deployed successfully!");
  console.log("Contract address:", address);
  console.log("Deployment details saved to deployments/localhost.json");
}

main().catch((error) => {
  console.error("Deployment failed:", error);
  process.exitCode = 1;
});
