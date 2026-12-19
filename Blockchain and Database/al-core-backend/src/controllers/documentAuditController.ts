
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

/**
 * Returns the loan only if the authenticated user is allowed to access it.
 *
 * Underwriters can access all loans.
 * Brokers can access loans assigned to their UID.
 * Borrowers can access loans belonging to their UID.
 *
 * Returning null for both missing and inaccessible loans avoids
 * disclosing whether another user's loan exists.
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

function isValidTestDocument(buffer: Buffer): boolean {
  return buffer.length > 0 &&
    buffer.toString("utf8").startsWith("AL-Core test");
}

function sendLoanNotFound(res: Response) {
  return res.status(404).json({
    success: false,
    message: "Loan not found.",
  });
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

    // Check that the authenticated user can access this loan.
    const loan = await getAccessibleLoan(req, loanId);

    if (!loan) {
      return sendLoanNotFound(res);
    }

    // A document must already be registered before it can be verified.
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
