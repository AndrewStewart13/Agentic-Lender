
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

// --------------------------------------------------
// Authentication and authorisation
// --------------------------------------------------

// All loan endpoints require a valid Firebase ID token.
router.use(authenticate);

// Temporary access policy: underwriters only.
// Borrower and broker access will be added when trusted
// ownership fields are implemented in the Firestore model.
router.use(requireRole("underwriter"));


// --------------------------------------------------
// GET /api/loans
// Retrieve all loans.
// --------------------------------------------------

router.get(
    "/",
    validateQuery(ListLoansQuerySchema),
    listLoans
);


// --------------------------------------------------
// GET /api/loans/:loanId/audit-events
// Retrieve loan lifecycle audit events.
// This must be registered before /:loanId.
// --------------------------------------------------

router.get(
    "/:loanId/audit-events",
    getLoanAuditEvents
);


// --------------------------------------------------
// GET /api/loans/:loanId
// Retrieve an individual loan.
// --------------------------------------------------

router.get(
    "/:loanId",
    getLoan
);


// --------------------------------------------------
// POST /api/loans
// Create a new loan.
// --------------------------------------------------

router.post(
    "/",
    validateBody(CreateLoanSchema),
    createLoan
);


// --------------------------------------------------
// PATCH /api/loans/:loanId/status
// Update an existing loan's status.
// --------------------------------------------------

router.patch(
    "/:loanId/status",
    validateBody(UpdateLoanStatusSchema),
    updateLoanStatus
);

// --------------------------------------------------
// PATCH /api/loans/:loanId/assign-broker
// Assign or reassign a broker to a loan.
// --------------------------------------------------

router.patch(
    "/:loanId/assign-broker",
    validateBody(AssignBrokerSchema),
    assignBroker
);


// --------------------------------------------------
// Export router
// --------------------------------------------------

export default router;
