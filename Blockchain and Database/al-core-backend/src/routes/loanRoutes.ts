
import { Router } from "express";

import {
    createLoan,
    listLoans,
    getLoan,
    updateLoanStatus,
    getLoanAuditEvents,
    assignBroker
} from "../controllers/loanController.js";

import {
    getLoanMessages,
    sendLoanMessage
} from "../controllers/messageController.js";

import {
    authenticate,
    requireRole
} from "../middleware/auth.js";

import {
    CreateLoanSchema,
    ListLoansQuerySchema,
    UpdateLoanStatusSchema,
    AssignBrokerSchema
} from "../validation/loanSchemas.js";

import {
    validateBody,
    validateQuery
} from "../middleware/validate.js";

const router = Router();

// All loan endpoints require authentication.
router.use(authenticate);


// --------------------------------------------------
// GET /api/loans
// Underwriters see all loans.
// Brokers see only their assigned loans.
// Borrowers see only their own loans.
// --------------------------------------------------

router.get(
    "/",
    requireRole("underwriter", "broker", "borrower"),
    validateQuery(ListLoansQuerySchema),
    listLoans
);

// --------------------------------------------------
// GET /api/loans/:loanId/audit-events
// Underwriters see all audit events.
// Brokers see events for assigned loans only.
// Borrowers see events for their own loans only.
// --------------------------------------------------

router.get(
    "/:loanId/audit-events",
    requireRole("underwriter", "broker", "borrower"),
    getLoanAuditEvents
);

// --------------------------------------------------
// GET /api/loans/:loanId
// Underwriters can view all loans.
// Brokers can view assigned loans only.
// Borrowers can view their own loans only.
// --------------------------------------------------

router.get(
    "/:loanId",
    requireRole("underwriter", "broker", "borrower"),
    getLoan
);


// --------------------------------------------------
// POST /api/loans
// Underwriters only.
// --------------------------------------------------

router.post(
    "/",
    requireRole("underwriter", "borrower"),
    validateBody(CreateLoanSchema),
    createLoan
);

// --------------------------------------------------
// PATCH /api/loans/:loanId/status
// Underwriters only.
// --------------------------------------------------

router.patch(
    "/:loanId/status",
    requireRole("underwriter"),
    validateBody(UpdateLoanStatusSchema),
    updateLoanStatus
);

// --------------------------------------------------
// PATCH /api/loans/:loanId/assign-broker
// Underwriters only.
// --------------------------------------------------

router.patch(
    "/:loanId/assign-broker",
    requireRole("underwriter"),
    validateBody(AssignBrokerSchema),
    assignBroker
);

// --------------------------------------------------
// GET /api/loans/:loanId/messages
// Borrower and assigned broker only.
// --------------------------------------------------

router.get(
    "/:loanId/messages",
    requireRole("borrower", "broker"),
    getLoanMessages
);

// --------------------------------------------------
// POST /api/loans/:loanId/messages
// Borrower and assigned broker only.
// --------------------------------------------------

router.post(
    "/:loanId/messages",
    requireRole("borrower", "broker"),
    sendLoanMessage
);

export default router;
