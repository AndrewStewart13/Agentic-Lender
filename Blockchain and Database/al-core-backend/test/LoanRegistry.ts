// test to see if loan contracts can be made

import { expect } from "chai";
import { network } from "hardhat";

const { ethers } = await network.connect();

describe("LoanRegistry", function () {
  async function deployRegistry() {
  const [owner, otherAccount] = await ethers.getSigners();

  const registry = await ethers.deployContract("LoanRegistry");
  await registry.waitForDeployment();

  const loanRegistry = registry as any;

  return {
    registry: loanRegistry,
    owner,
    otherAccount,
  };
}

  async function createTestLoan(registry: any) {
    const loanId = ethers.id("loan-001");
    const borrowerId = ethers.id("borrower-001");

    await registry.createLoanNote(
      loanId,
      borrowerId,
      0,          // Mortgage
      25000000n,  // Mortgage ammount: €250,000 in cents
      650,        // APR: 6.50%
      240         // Term: 20 years
    );

    return { loanId, borrowerId };
  }

  describe("Loan creation", function () {
    it("creates a loan note with the correct details", async function () {
      const { registry } = await deployRegistry();

      const { loanId, borrowerId } =
        await createTestLoan(registry);

      const loan = await registry.getLoanNote(loanId);

      expect(loan.loanId).to.equal(loanId);
      expect(loan.borrowerPublicId).to.equal(borrowerId);
      expect(loan.loanType).to.equal(0);
      expect(loan.principalAmount).to.equal(25000000n);
      expect(loan.aprBps).to.equal(650n);
      expect(loan.termMonths).to.equal(240n);
      expect(loan.status).to.equal(0); // Pending
    });

    it("emits a LoanNoteCreated event", async function () {
      const { registry } = await deployRegistry();

      const loanId = ethers.id("loan-event");
      const borrowerId = ethers.id("borrower-event");

      await expect(
        registry.createLoanNote(
          loanId,
          borrowerId,
          0,
          25000000n,
          650,
          240
        )
      )
        .to.emit(registry, "LoanNoteCreated")
        .withArgs(
          loanId,
          borrowerId,
          0,
          25000000n,
          650,
          240
        );
    });

    it("does not allow a duplicate loan ID", async function () {
      const { registry } = await deployRegistry();

      const { loanId, borrowerId } =
        await createTestLoan(registry);

      await expect(
        registry.createLoanNote(
          loanId,
          borrowerId,
          0,
          25000000n,
          650,
          240
        )
      ).to.be.revertedWith("Loan already exists");
    });

    it("rejects a zero principal", async function () {
      const { registry } = await deployRegistry();

      await expect(
        registry.createLoanNote(
          ethers.id("zero-principal"),
          ethers.id("borrower-zero"),
          0,
          0,
          650,
          240
        )
      ).to.be.revertedWith("Principal must be positive");
    });

    it("rejects an APR above 100%", async function () {
      const { registry } = await deployRegistry();

      await expect(
        registry.createLoanNote(
          ethers.id("high-apr"),
          ethers.id("borrower-high-apr"),
          0,
          25000000n,
          10001,
          240
        )
      ).to.be.revertedWith("APR exceeds 100%");
    });

    it("rejects a zero loan term", async function () {
      const { registry } = await deployRegistry();

      await expect(
        registry.createLoanNote(
          ethers.id("zero-term"),
          ethers.id("borrower-zero-term"),
          0,
          25000000n,
          650,
          0
        )
      ).to.be.revertedWith("Term must be positive");
    });
  });

  describe("Permissions", function () {
    it("prevents another account from creating a loan", async function () {
      const { registry, otherAccount } =
        await deployRegistry();

      await expect(
        registry.connect(otherAccount).createLoanNote(
          ethers.id("unauthorised-loan"),
          ethers.id("unauthorised-borrower"),
          0,
          25000000n,
          650,
          240
        )
      ).to.be.revertedWith("Not authorised");
    });

    it("prevents another account from updating a loan", async function () {
      const { registry, otherAccount } =
        await deployRegistry();

      const { loanId } = await createTestLoan(registry);

      await expect(
        registry.connect(otherAccount).updateLoanStatus(
          loanId,
          1
        )
      ).to.be.revertedWith("Not authorised");
    });
  });


  // 0	Pending
  // 1	Approved
  // 2	Active
  // 3	Repaid
  // 4	Defaulted
  // 5	Cancelled
  describe("Loan status", function () {
    it("requires approval before activation", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      await expect(
        registry.updateLoanStatus(loanId, 2)
      ).to.be.revertedWith("Invalid status transition");
    });

    it("allows a loan to be approved and activated", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      await registry.updateLoanStatus(loanId, 1);
      await registry.updateLoanStatus(loanId, 2);

      const loan = await registry.getLoanNote(loanId);
      expect(loan.status).to.equal(2);
    });

    it("does not allow an approved loan to return to pending", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      await registry.updateLoanStatus(loanId, 1);

      await expect(
        registry.updateLoanStatus(loanId, 0)
      ).to.be.revertedWith("Invalid status transition");
    });

    it("does not allow an active loan to be cancelled", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      await registry.updateLoanStatus(loanId, 1);
      await registry.updateLoanStatus(loanId, 2);

      await expect(
        registry.updateLoanStatus(loanId, 5)
      ).to.be.revertedWith("Invalid status transition");
    });

    it("does not allow a repaid loan to become defaulted", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      await registry.updateLoanStatus(loanId, 1);
      await registry.updateLoanStatus(loanId, 2);
      await registry.updateLoanStatus(loanId, 3);

      await expect(
        registry.updateLoanStatus(loanId, 4)
      ).to.be.revertedWith("Invalid status transition");
    });

    it("allows a pending loan to be cancelled", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      await registry.updateLoanStatus(loanId, 5);

      const loan = await registry.getLoanNote(loanId);
      expect(loan.status).to.equal(5);
    });
  });


  describe("Document audit trail", function () {
    it("registers and retrieves a credit memo hash", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      const documentHash = ethers.id("credit-memo-test");

      await expect(
        registry.registerDocumentHash(loanId, 0, documentHash)
      ).to.emit(registry, "DocumentHashRegistered");

      const storedHash = await registry.getDocumentHash(loanId, 0);

      expect(storedHash).to.equal(documentHash);
    });

    it("supports all three document types", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      const hashes = [
        ethers.id("credit-memo"),
        ethers.id("property-valuation"),
        ethers.id("underwriter-approval")
      ];

      for (let i = 0; i < 3; i++) {
        await registry.registerDocumentHash(loanId, i, hashes[i]);
        expect(await registry.getDocumentHash(loanId, i))
          .to.equal(hashes[i]);
      }
    });

    it("prevents duplicate document registration", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      const documentHash = ethers.id("credit-memo");

      await registry.registerDocumentHash(loanId, 0, documentHash);

      await expect(
        registry.registerDocumentHash(loanId, 0, documentHash)
      ).to.be.revertedWith("Document already registered");
    });

    it("rejects an empty document hash", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      await expect(
        registry.registerDocumentHash(loanId, 0, ethers.ZeroHash)
      ).to.be.revertedWith("Invalid document hash");
    });

    it("prevents unauthorised document registration", async function () {
      const { registry, otherAccount } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      await expect(
        registry.connect(otherAccount).registerDocumentHash(
          loanId,
          0,
          ethers.id("unauthorised-document")
        )
      ).to.be.revertedWith("Not authorised");
    });

    it("rejects retrieval of an unregistered document", async function () {
      const { registry } = await deployRegistry();
      const { loanId } = await createTestLoan(registry);

      await expect(
        registry.getDocumentHash(loanId, 0)
      ).to.be.revertedWith("Document not registered");
    });
  });



});
