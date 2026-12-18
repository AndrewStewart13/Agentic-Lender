import { Router } from "express";

import {
    createLoan,
    listLoans,
    getLoan,
    updateLoanStatus
} from "../controllers/loanController.js";

import { authenticate, requireRole } from "../middleware/auth.js";

import {
    CreateLoanSchema,
    ListLoansQuerySchema,
    UpdateLoanStatusSchema
} from "../validation/loanSchemas.js";

import {
    validateBody,
    validateQuery
} from "../middleware/validate.js";

const router = Router();

// All loan endpoints require a valid Firebase ID token.
router.use(authenticate);

// Temporary access policy: underwriters only.
// We'll add borrower and broker ownership checks when the
// Firestore loan model contains their trusted user IDs.
router.use(requireRole("underwriter"));

// GET /api/loans
router.get(
    "/",
    validateQuery(ListLoansQuerySchema),
    listLoans
);

// GET /api/loans/:loanId
router.get(
    "/:loanId",
    getLoan
);

// POST /api/loans
router.post(
    "/",
    validateBody(CreateLoanSchema),
    createLoan
);

// PATCH /api/loans/:loanId/status
router.patch(
    "/:loanId/status",
    validateBody(UpdateLoanStatusSchema),
    updateLoanStatus
);

export default router;