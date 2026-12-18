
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
    fileSize: 10 * 1024 * 1024, // 10 MB
    files: 1,
  },
});

router.use(authenticate);
router.use(requireRole("underwriter"));

router.post(
  "/:loanId/documents/register",
  upload.single("document"),
  registerLoanDocument
);

router.post(
  "/:loanId/documents/verify",
  upload.single("document"),
  verifyLoanDocument
);

router.get(
  "/:loanId/audit-trail",
  getLoanDocumentAuditTrail
);

export default router;
