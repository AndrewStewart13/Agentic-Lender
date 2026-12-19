
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

contract LoanRegistry {
    address public owner;

    // Types of loans
    enum LoanType {
        Mortgage,
        HELOC
    }

    // Loan lifecycle statuses
    enum LoanStatus {
        Pending,
        Approved,
        Active,
        Repaid,
        Defaulted,
        Cancelled
    }

    // Supported document types
    enum DocumentType {
        CreditMemo,
        PropertyValuation,
        UnderwriterApproval
    }

    // Loan information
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

    // Loan storage
    mapping(bytes32 => LoanNote) private loanNotes;
    mapping(bytes32 => bool) public loanExists;

    // Versioned document storage:
    // loanId => documentType => version => documentHash
    mapping(
        bytes32 => mapping(
            DocumentType => mapping(uint256 => bytes32)
        )
    ) private documentVersions;

    // Latest version number for each loan/document type
    mapping(bytes32 => mapping(DocumentType => uint256))
        public documentVersionCount;

    // Whether at least one version has been registered
    mapping(bytes32 => mapping(DocumentType => bool))
        public documentExists;

    // Events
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

    event DocumentHashRegistered(
        bytes32 indexed loanId,
        DocumentType indexed documentType,
        bytes32 documentHash,
        address indexed registeredBy,
        uint256 registeredAt
    );

    // New event identifying the document version
    event DocumentVersionRegistered(
        bytes32 indexed loanId,
        DocumentType indexed documentType,
        uint256 indexed version,
        bytes32 documentHash,
        address registeredBy,
        uint256 registeredAt
    );

    // Access control
    modifier onlyOwner() {
        require(msg.sender == owner, "Not authorised");
        _;
    }

    constructor() {
        owner = msg.sender;
    }

    // Create a loan
    function createLoanNote(
        bytes32 loanId,
        bytes32 borrowerPublicId,
        LoanType loanType,
        uint256 principalAmount,
        uint256 aprBps,
        uint256 termMonths
    ) external onlyOwner {
        require(loanId != bytes32(0), "Invalid loan ID");
        require(
            borrowerPublicId != bytes32(0),
            "Invalid borrower ID"
        );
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

    // Update loan status with enforced transitions
    function updateLoanStatus(
        bytes32 loanId,
        LoanStatus newStatus
    ) external onlyOwner {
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

        emit LoanStatusUpdated(
            loanId,
            oldStatus,
            newStatus
        );
    }

    // Register a new document version.
    // The previous versions are never overwritten.
    function registerDocumentHash(
        bytes32 loanId,
        DocumentType documentType,
        bytes32 documentHash
    ) external onlyOwner returns (uint256) {
        require(loanExists[loanId], "Loan does not exist");
        require(
            documentHash != bytes32(0),
            "Invalid document hash"
        );

        uint256 newVersion =
            documentVersionCount[loanId][documentType] + 1;

        documentVersions[loanId][documentType][newVersion] =
            documentHash;

        documentVersionCount[loanId][documentType] = newVersion;
        documentExists[loanId][documentType] = true;

        emit DocumentHashRegistered(
            loanId,
            documentType,
            documentHash,
            msg.sender,
            block.timestamp
        );

        emit DocumentVersionRegistered(
            loanId,
            documentType,
            newVersion,
            documentHash,
            msg.sender,
            block.timestamp
        );

        return newVersion;
    }

    // Retrieve the latest document hash
    function getDocumentHash(
        bytes32 loanId,
        DocumentType documentType
    ) external view returns (bytes32) {
        require(loanExists[loanId], "Loan does not exist");
        require(
            documentExists[loanId][documentType],
            "Document not registered"
        );

        uint256 latestVersion =
            documentVersionCount[loanId][documentType];

        return documentVersions[loanId][documentType][latestVersion];
    }

    // Retrieve a specific historical document version
    function getDocumentHashVersion(
        bytes32 loanId,
        DocumentType documentType,
        uint256 version
    ) external view returns (bytes32) {
        require(loanExists[loanId], "Loan does not exist");
        require(
            version > 0 &&
            version <= documentVersionCount[loanId][documentType],
            "Invalid document version"
        );

        return documentVersions[loanId][documentType][version];
    }

    // Retrieve the latest version number
    function getLatestDocumentVersion(
        bytes32 loanId,
        DocumentType documentType
    ) external view returns (uint256) {
        require(loanExists[loanId], "Loan does not exist");

        return documentVersionCount[loanId][documentType];
    }

    // Retrieve loan information
    function getLoanNote(
        bytes32 loanId
    ) external view returns (LoanNote memory) {
        require(loanExists[loanId], "Loan does not exist");

        return loanNotes[loanId];
    }
}
