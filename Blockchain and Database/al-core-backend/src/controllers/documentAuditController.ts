
import type { Request, Response } from "express";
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

function getLoanId(req: Request): string | null {
  const loanId = req.params.loanId;
  return typeof loanId === "string" && loanId.trim()
    ? loanId.trim()
    : null;
}

function getDocumentType(value: unknown): AuditDocumentType | null {
  return typeof value === "string" &&
    allowedDocumentTypes.includes(value as AuditDocumentType)
    ? (value as AuditDocumentType)
    : null;
}

async function loanExists(loanId: string): Promise<boolean> {
  const snapshot = await db.collection("loans").doc(loanId).get();
  return snapshot.exists;
}

function isValidTestDocument(buffer: Buffer): boolean {
  return buffer.length > 0 &&
    buffer.toString("utf8").startsWith("AL-Core test");
}

export async function registerLoanDocument(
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

    if (!req.file || !isValidTestDocument(req.file.buffer)) {
      return res.status(400).json({
        success: false,
        message: "A valid AL-Core test document is required.",
      });
    }

    if (!(await loanExists(loanId))) {
      return res.status(404).json({
        success: false,
        message: "Loan not found.",
      });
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
      error: error instanceof Error ? error.message : "Unknown error",
    });
  }
}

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

    if (!req.file || !isValidTestDocument(req.file.buffer)) {
      return res.status(400).json({
        success: false,
        message: "A valid AL-Core test document is required.",
      });
    }

    if (!(await loanExists(loanId))) {
      return res.status(404).json({
        success: false,
        message: "Loan not found.",
      });
    }

    const result = await verifyDocument(
      loanId,
      documentType,
      req.file.buffer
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
      error: error instanceof Error ? error.message : "Unknown error",
    });
  }
}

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

    if (!(await loanExists(loanId))) {
      return res.status(404).json({
        success: false,
        message: "Loan not found.",
      });
    }

    const auditTrail = await getLoanAuditHistory(loanId);

    return res.status(200).json({
      success: true,
      loanId,
      count: auditTrail.length,
      auditTrail,
    });
  } catch (error) {
    console.error("Retrieving document audit trail failed:", error);

    return res.status(500).json({
      success: false,
      message: "Could not retrieve document audit trail.",
    });
  }
}
