// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;


contract LoanRegistry {
    address public owner;

    // types of loans
    // mortgage
    // Home Equity Line of Credit (HELOC)
    enum LoanType {
        Mortgage,
        HELOC
    }

    // list of possible states the loan could be in
    // Pending	    Submitted but not yet approved
    // Approved	    Approval has been given
    // Active	    The loan is active
    // Repaid	    The loan has been repaid
    // Defaulted	The loan is in default
    // Cancelled	The loan has been cancelled
    enum LoanStatus {
        Pending,
        Approved,
        Active,
        Repaid,
        Defaulted,
        Cancelled
    }

    // loanId                       A unique identifier for the loan note
    // borrowerPublicId             A identifier for the borrower
    // loanType                     Mortgage or HELOC.
    // principalAmount              original loan amount
    // aprBps                       The annual percentage rate in basis points. 650 means 6.50%.
    // termMonths                   The length of the loan in months, 240 months for 20 years.
    // status                       The loan's current status.
    // createdAt and updatedAt      When the note was created and last updated.
    struct LoanNote {
        bytes32 loanId;
        bytes32 borrowerPublicId;
        LoanType loanType;
        uint256 principalAmount;
        uint256 aprBps;
        uint256 termMonths;
        LoanStatus status;
        uint256 createdAt;
        uint256 updatedAt;
    }

    mapping(bytes32 => LoanNote) private loanNotes;     // link the loan ID to the full loan record
    mapping(bytes32 => bool) public loanExists;         // has loan ID has already been used.

    event LoanNoteCreated(
        bytes32 indexed loanId,
        bytes32 indexed borrowerPublicId,
        LoanType loanType,
        uint256 principalAmount,
        uint256 aprBps,
        uint256 termMonths
    );

    event LoanStatusUpdated(
        bytes32 indexed loanId,
        LoanStatus oldStatus,
        LoanStatus newStatus
    );

    modifier onlyOwner() {
        require(msg.sender == owner, "Not authorised");
        _;
    }

    constructor() {
        owner = msg.sender;
    }

    function createLoanNote(
        bytes32 loanId,
        bytes32 borrowerPublicId,
        LoanType loanType,
        uint256 principalAmount,
        uint256 aprBps,
        uint256 termMonths
    ) external onlyOwner {
        require(loanId != bytes32(0), "Invalid loan ID");
        require(borrowerPublicId != bytes32(0), "Invalid borrower ID");
        require(!loanExists[loanId], "Loan already exists");
        require(principalAmount > 0, "Principal must be positive");
        require(aprBps <= 10000, "APR exceeds 100%");
        require(termMonths > 0, "Term must be positive");

        loanNotes[loanId] = LoanNote({
            loanId: loanId,
            borrowerPublicId: borrowerPublicId,
            loanType: loanType,
            principalAmount: principalAmount,
            aprBps: aprBps,
            termMonths: termMonths,
            status: LoanStatus.Pending,
            createdAt: block.timestamp,
            updatedAt: block.timestamp
        });

        loanExists[loanId] = true;

        emit LoanNoteCreated(
            loanId,
            borrowerPublicId,
            loanType,
            principalAmount,
            aprBps,
            termMonths
        );
    }

        //      Current status	        Allowed next status
        //      Pending	                Approved, Cancelled
        //      Approved	            Active, Cancelled
        //      Active	                Repaid, Defaulted
        //      Repaid	                None
        //      Defaulted	            None
        //      Cancelled	            None

    function updateLoanStatus(bytes32 loanId, LoanStatus newStatus) external onlyOwner {
        require(loanExists[loanId], "Loan does not exist");

        LoanNote storage note = loanNotes[loanId];
        LoanStatus oldStatus = note.status;

        require(oldStatus != newStatus, "Status unchanged");

        bool validTransition = false;

        if (oldStatus == LoanStatus.Pending) {
            validTransition =
                newStatus == LoanStatus.Approved ||
                newStatus == LoanStatus.Cancelled;
        } else if (oldStatus == LoanStatus.Approved) {
            validTransition =
                newStatus == LoanStatus.Active ||
                newStatus == LoanStatus.Cancelled;
        } else if (oldStatus == LoanStatus.Active) {
            validTransition =
                newStatus == LoanStatus.Repaid ||
                newStatus == LoanStatus.Defaulted;
        }

        require(validTransition, "Invalid status transition");

        note.status = newStatus;
        note.updatedAt = block.timestamp;

        emit LoanStatusUpdated(loanId, oldStatus, newStatus);
    }


    function getLoanNote(
        bytes32 loanId
    ) external view returns (LoanNote memory) {
        require(loanExists[loanId], "Loan does not exist");
        return loanNotes[loanId];
    }
}
