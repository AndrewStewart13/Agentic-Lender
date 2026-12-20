
import type { Request, Response } from "express";
import { TextDecoder } from "node:util";
import { db } from "../firebase/firebaseAdmin.js";

import {
  registerDocumentHash,
  verifyDocument,
  getLoanAuditHistory,
  type AuditDocumentType,
} from "../services/documentAuditService.js";

const allowedDocumentTypes: AuditDocumentType[] = [
  "CreditMemo",
  "PropertyValuation",
  "UnderwriterApproval",
];

const MAX_DOCUMENT_SIZE = 10 * 1024 * 1024;

function getLoanId(req: Request): string | null {
  const loanId = req.params.loanId;

  return typeof loanId === "string" &&
    loanId.trim() &&
    loanId.length <= 128 &&
    !loanId.includes("/") &&
    !/[\u0000-\u001F\u007F]/.test(loanId)
    ? loanId.trim()
    : null;
}

function getDocumentType(value: unknown): AuditDocumentType | null {
  return typeof value === "string" &&
    allowedDocumentTypes.includes(value as AuditDocumentType)
    ? (value as AuditDocumentType)
    : null;
}

/**
 * Validates the actual uploaded file contents.
 *
 * Supported formats:
 * - PDF: checks the PDF file signature and EOF marker.
 * - Plain text: checks valid UTF-8 and rejects binary control characters.
 *
 * MIME type and filename are not trusted as proof of file format.
 */
function isValidUploadedDocument(file: Express.Multer.File): boolean {
  const buffer = file.buffer;

  if (
    !Buffer.isBuffer(buffer) ||
    buffer.length === 0 ||
    buffer.length > MAX_DOCUMENT_SIZE
  ) {
    return false;
  }

  // PDF validation.
  const pdfHeader = Buffer.from("%PDF-");
  const pdfHeaderMatches = buffer
    .subarray(0, pdfHeader.length)
    .equals(pdfHeader);

  if (pdfHeaderMatches) {
    const tail = buffer.subarray(Math.max(0, buffer.length - 1024));

    return tail.includes(Buffer.from("%%EOF"));
  }

  // Plain-text validation.
  try {
    const decoder = new TextDecoder("utf-8", { fatal: true });
    const text = decoder.decode(buffer);

    if (!text.trim()) {
      return false;
    }

    // Reject null bytes and unsupported control characters.
    if (/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/.test(text)) {
      return false;
    }

    return true;
  } catch {
    return false;
  }
}

/**
 * Returns the loan only if the authenticated user is allowed to access it.
 *
 * Underwriters can access all loans.
 * Brokers can access loans assigned to their UID.
 * Borrowers can access loans belonging to their UID.
 */
async function getAccessibleLoan(
  req: Request,
  loanId: string
) {
  const user = req.user;

  if (!user) {
    return null;
  }

  const snapshot = await db.collection("loans").doc(loanId).get();

  if (!snapshot.exists) {
    return null;
  }

  if (user.role === "underwriter") {
    return snapshot;
  }

  const loan = snapshot.data();

  if (!loan) {
    return null;
  }

  if (
    user.role === "borrower" &&
    loan.borrowerUid === user.uid
  ) {
    return snapshot;
  }

  if (
    user.role === "broker" &&
    loan.assignedBrokerUid === user.uid
  ) {
    return snapshot;
  }

  return null;
}

function sendLoanNotFound(res: Response) {
  return res.status(404).json({
    success: false,
    message: "Loan not found.",
  });
}

/**
 * Register a document hash.
 * Only underwriters may register documents.
 */
export async function registerLoanDocument(
  req: Request,
  res: Response
) {
  try {
    if (req.user?.role !== "underwriter") {
      return res.status(403).json({
        success: false,
        message: "Only underwriters can register loan documents.",
      });
    }

    const loanId = getLoanId(req);
    const documentType = getDocumentType(req.body?.documentType);

    if (!loanId) {
      return res.status(400).json({
        success: false,
        message: "A valid loan ID is required.",
      });
    }

    if (!documentType) {
      return res.status(400).json({
        success: false,
        message: "Invalid document type.",
        allowedTypes: allowedDocumentTypes,
      });
    }

    if (!req.file || !isValidUploadedDocument(req.file)) {
      return res.status(400).json({
        success: false,
        message: "Invalid document. Upload a valid PDF or UTF-8 text file.",
      });
    }

    const loan = await getAccessibleLoan(req, loanId);

    if (!loan) {
      return sendLoanNotFound(res);
    }

    const result = await registerDocumentHash(
      loanId,
      documentType,
      req.file.buffer
    );

    return res.status(201).json({
      success: true,
      message: "Document hash registered successfully.",
      data: result,
    });
  } catch (error) {
    console.error("Document registration failed:", error);

    return res.status(500).json({
      success: false,
      message: "Document registration failed.",
    });
  }
}

/**
 * Verify a document against a registered blockchain version.
 */
export async function verifyLoanDocument(
  req: Request,
  res: Response
) {
  try {
    const loanId = getLoanId(req);
    const documentType = getDocumentType(req.body?.documentType);

    if (!loanId) {
      return res.status(400).json({
        success: false,
        message: "A valid loan ID is required.",
      });
    }

    if (!documentType) {
      return res.status(400).json({
        success: false,
        message: "Invalid document type.",
        allowedTypes: allowedDocumentTypes,
      });
    }

    // UnderwriterApproval documents are restricted.
    if (
      documentType === "UnderwriterApproval" &&
      req.user?.role !== "underwriter"
    ) {
      return res.status(403).json({
        success: false,
        message: "You are not permitted to verify underwriter approval documents.",
      });
    }

    if (!req.file || !isValidUploadedDocument(req.file)) {
      return res.status(400).json({
        success: false,
        message: "Invalid document. Upload a valid PDF or UTF-8 text file.",
      });
    }

    // Version is optional. If omitted, the latest version is verified.
    const rawVersion = req.body?.version;
    let requestedVersion: number | undefined;

    if (rawVersion !== undefined && rawVersion !== "") {
      requestedVersion = Number(rawVersion);

      if (
        !Number.isSafeInteger(requestedVersion) ||
        requestedVersion < 1
      ) {
        return res.status(400).json({
          success: false,
          message: "Version must be a positive whole number.",
        });
      }
    }

    const loan = await getAccessibleLoan(req, loanId);

    if (!loan) {
      return sendLoanNotFound(res);
    }

    const registeredDocument = await db
      .collection("loans")
      .doc(loanId)
      .collection("auditTrail")
      .doc(documentType)
      .get();

    if (!registeredDocument.exists) {
      return res.status(404).json({
        success: false,
        message: "No registered document of this type was found for this loan.",
      });
    }

    const result = await verifyDocument(
      loanId,
      documentType,
      req.file.buffer,
      requestedVersion
    );

    return res.status(200).json({
      success: true,
      message: "Document verification completed.",
      data: result,
    });
  } catch (error) {
    console.error("Document verification failed:", error);

    return res.status(500).json({
      success: false,
      message: "Document verification failed.",
    });
  }
}

/**
 * Retrieve the audit trail for an accessible loan.
 * Non-underwriters cannot view UnderwriterApproval audit records.
 */
export async function getLoanDocumentAuditTrail(
  req: Request,
  res: Response
) {
  try {
    const loanId = getLoanId(req);

    if (!loanId) {
      return res.status(400).json({
        success: false,
        message: "A valid loan ID is required.",
      });
    }

    const loan = await getAccessibleLoan(req, loanId);

    if (!loan) {
      return sendLoanNotFound(res);
    }

    const auditTrail = await getLoanAuditHistory(loanId);

    const visibleAuditTrail =
      req.user?.role === "underwriter"
        ? auditTrail
        : auditTrail.filter(
            (entry) => entry.documentType !== "UnderwriterApproval"
          );

    return res.status(200).json({
      success: true,
      loanId,
      count: visibleAuditTrail.length,
      auditTrail: visibleAuditTrail,
    });
  } catch (error) {
    console.error("Retrieving document audit trail failed:", error);

    return res.status(500).json({
      success: false,
      message: "Could not retrieve document audit trail.",
    });
  }
}
