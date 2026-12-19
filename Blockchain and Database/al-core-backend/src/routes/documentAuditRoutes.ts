
import { Router } from "express";
import multer from "multer";

import {
  registerLoanDocument,
  verifyLoanDocument,
  getLoanDocumentAuditTrail,
} from "../controllers/documentAuditController.js";

import {
  authenticate,
  requireRole,
} from "../middleware/auth.js";

const router = Router();

const upload = multer({
  storage: multer.memoryStorage(),
  limits: {
    fileSize: 10 * 1024 * 1024,
    files: 1,
  },
});

router.use(authenticate);

// Only underwriters may register official loan documents.
router.post(
  "/:loanId/documents/register",
  requireRole("underwriter"),
  upload.single("document"),
  registerLoanDocument
);

// Underwriters, the assigned broker, or the borrower may verify
// a document belonging to a loan they are authorised to access.
router.post(
  "/:loanId/documents/verify",
  requireRole("underwriter", "broker", "borrower"),
  upload.single("document"),
  verifyLoanDocument
);

// Same ownership rules apply when viewing document audit history.
router.get(
  "/:loanId/audit-trail",
  requireRole("underwriter", "broker", "borrower"),
  getLoanDocumentAuditTrail
);

export default router;
