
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
// --------------------------------------------------

router.get(
    "/",
    requireRole("underwriter", "broker"),
    validateQuery(ListLoansQuerySchema),
    listLoans
);

// --------------------------------------------------
// GET /api/loans/:loanId/audit-events
// Underwriters see all audit events.
// Brokers see events for assigned loans only.
// --------------------------------------------------

router.get(
    "/:loanId/audit-events",
    requireRole("underwriter", "broker"),
    getLoanAuditEvents
);

// --------------------------------------------------
// GET /api/loans/:loanId
// Underwriters see all loans.
// Brokers see assigned loans only.
// --------------------------------------------------

router.get(
    "/:loanId",
    requireRole("underwriter", "broker"),
    getLoan
);

// --------------------------------------------------
// POST /api/loans
// Underwriters only.
// --------------------------------------------------

router.post(
    "/",
    requireRole("underwriter"),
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

export default router;
