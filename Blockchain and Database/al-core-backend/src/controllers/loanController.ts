
import type { Request, Response } from "express";
import { db } from "../firebase/firebaseAdmin.js";
import {
    createIntegratedLoan,
    updateIntegratedLoanStatus
} from "../services/integratedLoanService.js";
import { getAuth } from "firebase-admin/auth";
import { FieldValue } from "firebase-admin/firestore";

// --------------------------------------------------
// Types
// --------------------------------------------------

type LoanStatus =
    | "Pending"
    | "Approved"
    | "Active"
    | "Repaid"
    | "Defaulted"
    | "Cancelled";

type UpdatableLoanStatus =
    | "Approved"
    | "Active"
    | "Repaid"
    | "Defaulted"
    | "Cancelled";

interface CreateLoanBody {
    loanId: string;
    borrowerUid: string;
    loanType: "Mortgage" | "HELOC";
    principalAmount: string;
    aprBps: number;
    termMonths: number;
}

interface UpdateStatusBody {
    status: LoanStatus;
}

interface ListLoansQuery {
    status?: LoanStatus;
    limit?: number;
}

interface AssignBrokerBody {
    brokerUid: string;
}

// --------------------------------------------------
// Helpers
// --------------------------------------------------

function getActorUid(req: Request): string | null {
    return req.user?.uid ?? null;
}

function getActorRole(req: Request): string | null {
    return req.user?.role ?? null;
}

// --------------------------------------------------
// POST /api/loans
// Create loan in Firestore and register on blockchain.
//
// Borrowers can create loans for themselves.
// Underwriters can create loans for borrowers.
// Brokers cannot create loans.
// --------------------------------------------------

export async function createLoan(
    req: Request,
    res: Response
) {
    try {
        const actorUid = getActorUid(req);
        const actorRole = getActorRole(req);

        if (!actorUid || !actorRole) {
            return res.status(401).json({
                success: false,
                message: "Authenticated user information is missing."
            });
        }

        // Only borrowers and underwriters can create loans.
        if (
            actorRole !== "borrower" &&
            actorRole !== "underwriter"
        ) {
            return res.status(403).json({
                success: false,
                message: "You are not authorised to create loans."
            });
        }

        const body = (
            res.locals.validatedBody ?? req.body
        ) as CreateLoanBody;

        const {
            loanId,
            borrowerUid: requestedBorrowerUid,
            loanType,
            principalAmount,
            aprBps,
            termMonths
        } = body;

        if (
            !loanId?.trim() ||
            !requestedBorrowerUid?.trim() ||
            !loanType ||
            principalAmount === undefined ||
            aprBps === undefined ||
            termMonths === undefined
        ) {
            return res.status(400).json({
                success: false,
                message: "All loan fields are required."
            });
        }

        // IMPORTANT:
        // Never trust a borrowerUid supplied by the Android app.
        // Borrowers must always use their authenticated Firebase UID.
        //
        // Underwriters can create loans for another borrower.
        const borrowerUid =
            actorRole === "borrower"
                ? actorUid
                : requestedBorrowerUid.trim();

        if (!["Mortgage", "HELOC"].includes(loanType)) {
            return res.status(400).json({
                success: false,
                message: "Loan type must be Mortgage or HELOC."
            });
        }

        if (
            typeof principalAmount !== "string" ||
            !/^[1-9]\d*$/.test(principalAmount)
        ) {
            return res.status(400).json({
                success: false,
                message: "Principal amount must be a positive integer string in cents."
            });
        }

        if (
            !Number.isInteger(aprBps) ||
            aprBps < 0 ||
            aprBps > 10000
        ) {
            return res.status(400).json({
                success: false,
                message: "APR must be between 0 and 10000 basis points."
            });
        }

        if (
            !Number.isInteger(termMonths) ||
            termMonths <= 0 ||
            termMonths > 600
        ) {
            return res.status(400).json({
                success: false,
                message: "Loan term must be between 1 and 600 months."
            });
        }

        // Confirm that the borrower exists and has the borrower role.
        let borrower;

        try {
            borrower = await getAuth().getUser(borrowerUid);
        } catch (error) {
            const errorCode = (
                error as { code?: string }
            )?.code;

            if (errorCode === "auth/user-not-found") {
                return res.status(400).json({
                    success: false,
                    message: "The specified borrower account does not exist."
                });
            }

            throw error;
        }

        if (borrower.customClaims?.role !== "borrower") {
            return res.status(400).json({
                success: false,
                message: "The specified Firebase user is not a borrower."
            });
        }

        // Create the Firestore loan and start the blockchain workflow.
        const result = await createIntegratedLoan({
            loanId: loanId.trim(),
            borrowerUid,
            assignedBrokerUid: null,
            loanType,
            principalAmount: BigInt(principalAmount),
            aprBps,
            termMonths,
            actorUid
        });

        return res.status(201).json({
            success: true,
            message: "Loan created successfully.",
            ...result
        });

    } catch (error) {
        console.error("Create loan API error:", error);

        const errorCode = (
            error as { code?: string | number }
        )?.code;

        if (
            errorCode === 6 ||
            errorCode === "6" ||
            errorCode === "already-exists"
        ) {
            return res.status(409).json({
                success: false,
                message: "A loan with this loan ID already exists."
            });
        }

        return res.status(500).json({
            success: false,
            message: error instanceof Error
                ? error.message
                : "An unexpected error occurred while creating the loan."
        });
    }
}

// --------------------------------------------------
// GET /api/loans
// Retrieve loans from Firestore.
//
// Underwriters see all loans.
// Brokers see assigned loans.
// Borrowers see their own loans.
// --------------------------------------------------

export async function listLoans(
    req: Request,
    res: Response
) {
    try {
        const actorUid = getActorUid(req);
        const actorRole = getActorRole(req);

        if (!actorUid || !actorRole) {
            return res.status(401).json({
                success: false,
                message: "Authenticated user information is missing."
            });
        }

        if (
            !["underwriter", "broker", "borrower"].includes(actorRole)
        ) {
            return res.status(403).json({
                success: false,
                message: "You are not authorised to view loans."
            });
        }

        const queryParams = (
            res.locals.validatedQuery ?? req.query
        ) as ListLoansQuery;

        const { status, limit } = queryParams;

        const safeLimit = Math.min(
            Math.max(Number(limit) || 25, 1),
            100
        );

        let query: FirebaseFirestore.Query =
            db.collection("loans");

        if (actorRole === "broker") {
            query = query.where(
                "assignedBrokerUid",
                "==",
                actorUid
            );
        }

        if (actorRole === "borrower") {
            query = query.where(
                "borrowerUid",
                "==",
                actorUid
            );
        }

        if (status) {
            query = query.where("status", "==", status);
        }

        const snapshot = await query
            .orderBy("createdAt", "desc")
            .limit(safeLimit)
            .get();

        const loans = snapshot.docs.map((document) => ({
            ...document.data(),
            loanId: document.id
        }));

        return res.status(200).json({
            success: true,
            count: loans.length,
            loans
        });

    } catch (error) {
        console.error("List loans API error:", error);

        return res.status(500).json({
            success: false,
            message: "Could not retrieve loans."
        });
    }
}

// --------------------------------------------------
// GET /api/loans/:loanId
// Retrieve one loan from Firestore.
// --------------------------------------------------

export async function getLoan(
    req: Request,
    res: Response
) {
    try {
        const actorUid = getActorUid(req);
        const actorRole = getActorRole(req);
        const loanId = req.params.loanId;

        if (!actorUid || !actorRole) {
            return res.status(401).json({
                success: false,
                message: "Authenticated user information is missing."
            });
        }

        if (
            !["underwriter", "broker", "borrower"].includes(actorRole)
        ) {
            return res.status(403).json({
                success: false,
                message: "You are not authorised to view loans."
            });
        }

        if (typeof loanId !== "string" || !loanId.trim()) {
            return res.status(400).json({
                success: false,
                message: "A valid loan ID is required."
            });
        }

        const snapshot = await db
            .collection("loans")
            .doc(loanId)
            .get();

        if (!snapshot.exists) {
            return res.status(404).json({
                success: false,
                message: "Loan not found."
            });
        }

        const loanData = snapshot.data();

        if (
            actorRole === "broker" &&
            loanData?.assignedBrokerUid !== actorUid
        ) {
            return res.status(404).json({
                success: false,
                message: "Loan not found."
            });
        }

        if (
            actorRole === "borrower" &&
            loanData?.borrowerUid !== actorUid
        ) {
            return res.status(404).json({
                success: false,
                message: "Loan not found."
            });
        }

        return res.status(200).json({
            success: true,
            loan: {
                ...loanData,
                loanId: snapshot.id
            }
        });

    } catch (error) {
        console.error("Get loan API error:", error);

        return res.status(500).json({
            success: false,
            message: "Could not retrieve the loan."
        });
    }
}

// --------------------------------------------------
// PATCH /api/loans/:loanId/status
// Update blockchain and Firestore loan status.
// --------------------------------------------------

export async function updateLoanStatus(
    req: Request,
    res: Response
) {
    try {
        const actorUid = getActorUid(req);

        if (!actorUid) {
            return res.status(401).json({
                success: false,
                message: "Authenticated user information is missing."
            });
        }

        const loanId = req.params.loanId;

        if (typeof loanId !== "string" || !loanId.trim()) {
            return res.status(400).json({
                success: false,
                message: "A valid loan ID is required."
            });
        }

        const body = (
            res.locals.validatedBody ?? req.body
        ) as UpdateStatusBody;

        const { status } = body;

        const allowedStatuses: UpdatableLoanStatus[] = [
            "Approved",
            "Active",
            "Repaid",
            "Defaulted",
            "Cancelled"
        ];

        if (
            !allowedStatuses.includes(
                status as UpdatableLoanStatus
            )
        ) {
            return res.status(400).json({
                success: false,
                message: "Invalid status. Allowed values: Approved, Active, Repaid, Defaulted, Cancelled."
            });
        }

        const result = await updateIntegratedLoanStatus(
            loanId,
            status as UpdatableLoanStatus,
            actorUid
        );

        return res.status(200).json({
            success: true,
            ...result
        });

    } catch (error) {
        console.error("Update loan status API error:", error);

        const message = error instanceof Error
            ? error.message
            : "Could not update loan status.";

        if (
            message.toLowerCase().includes("not found") ||
            message.toLowerCase().includes("does not exist")
        ) {
            return res.status(404).json({
                success: false,
                message
            });
        }

        if (
            message.toLowerCase().includes("invalid status") ||
            message.toLowerCase().includes("status unchanged") ||
            message.toLowerCase().includes("not confirmed")
        ) {
            return res.status(409).json({
                success: false,
                message
            });
        }

        return res.status(500).json({
            success: false,
            message
        });
    }
}

// --------------------------------------------------
// GET /api/loans/:loanId/audit-events
// Retrieve loan lifecycle audit events.
// --------------------------------------------------

export async function getLoanAuditEvents(
    req: Request,
    res: Response
) {
    try {
        const actorUid = getActorUid(req);
        const actorRole = getActorRole(req);
        const loanId = req.params.loanId;

        if (!actorUid || !actorRole) {
            return res.status(401).json({
                success: false,
                message: "Authenticated user information is missing."
            });
        }

        if (
            !["underwriter", "broker", "borrower"].includes(actorRole)
        ) {
            return res.status(403).json({
                success: false,
                message: "You are not authorised to view audit events."
            });
        }

        if (typeof loanId !== "string" || !loanId.trim()) {
            return res.status(400).json({
                success: false,
                message: "A valid loan ID is required."
            });
        }

        const loanRef = db.collection("loans").doc(loanId);
        const loanSnapshot = await loanRef.get();

        if (!loanSnapshot.exists) {
            return res.status(404).json({
                success: false,
                message: "Loan not found."
            });
        }

        const loanData = loanSnapshot.data();

        if (
            actorRole === "broker" &&
            loanData?.assignedBrokerUid !== actorUid
        ) {
            return res.status(404).json({
                success: false,
                message: "Loan not found."
            });
        }

        if (
            actorRole === "borrower" &&
            loanData?.borrowerUid !== actorUid
        ) {
            return res.status(404).json({
                success: false,
                message: "Loan not found."
            });
        }

        const auditSnapshot = await loanRef
            .collection("auditEvents")
            .orderBy("timestamp", "asc")
            .get();

        const events = auditSnapshot.docs.map((document) => ({
            id: document.id,
            ...document.data()
        }));

        return res.status(200).json({
            success: true,
            loanId,
            count: events.length,
            events
        });

    } catch (error) {
        console.error("Get loan audit events API error:", error);

        return res.status(500).json({
            success: false,
            message: "Could not retrieve loan audit events."
        });
    }
}

// --------------------------------------------------
// PATCH /api/loans/:loanId/assign-broker
// Assign or reassign a broker to a loan.
// --------------------------------------------------

export async function assignBroker(
    req: Request,
    res: Response
) {
    try {
        const actorUid = getActorUid(req);
        const actorRole = getActorRole(req);

        if (!actorUid || !actorRole) {
            return res.status(401).json({
                success: false,
                message: "Authenticated user information is missing."
            });
        }

        // Only underwriters can assign brokers.
        if (actorRole !== "underwriter") {
            return res.status(403).json({
                success: false,
                message: "Only underwriters can assign brokers."
            });
        }

        const loanId = req.params.loanId;

        if (typeof loanId !== "string" || !loanId.trim()) {
            return res.status(400).json({
                success: false,
                message: "A valid loan ID is required."
            });
        }

        const body = (
            res.locals.validatedBody ?? req.body
        ) as AssignBrokerBody;

        const brokerUid = body.brokerUid;

        if (
            typeof brokerUid !== "string" ||
            !brokerUid.trim()
        ) {
            return res.status(400).json({
                success: false,
                message: "A valid broker UID is required."
            });
        }

        let broker;

        try {
            broker = await getAuth().getUser(brokerUid);
        } catch (error) {
            const errorCode = (
                error as { code?: string }
            ).code;

            if (errorCode === "auth/user-not-found") {
                return res.status(400).json({
                    success: false,
                    message: "The specified broker does not exist."
                });
            }

            throw error;
        }

        if (broker.customClaims?.role !== "broker") {
            return res.status(400).json({
                success: false,
                message: "The specified Firebase user is not a broker."
            });
        }

        const loanRef = db.collection("loans").doc(loanId);
        const auditRef = loanRef.collection("auditEvents").doc();

        let previousBrokerUid: string | null = null;

        await db.runTransaction(async (transaction) => {
            const loanSnapshot = await transaction.get(loanRef);

            if (!loanSnapshot.exists) {
                throw new Error("LOAN_NOT_FOUND");
            }

            const loanData = loanSnapshot.data();

            previousBrokerUid =
                typeof loanData?.assignedBrokerUid === "string"
                    ? loanData.assignedBrokerUid
                    : null;

            transaction.update(loanRef, {
                assignedBrokerUid: brokerUid,
                updatedAt: FieldValue.serverTimestamp()
            });

            transaction.create(auditRef, {
                eventType: "BROKER_ASSIGNED",
                actorUid,
                timestamp: FieldValue.serverTimestamp(),
                metadata: {
                    previousBrokerUid,
                    assignedBrokerUid: brokerUid
                }
            });
        });

        return res.status(200).json({
            success: true,
            message: "Broker assigned successfully.",
            data: {
                loanId,
                previousBrokerUid,
                assignedBrokerUid: brokerUid
            }
        });

    } catch (error) {
        console.error("Assign broker API error:", error);

        if (
            error instanceof Error &&
            error.message === "LOAN_NOT_FOUND"
        ) {
            return res.status(404).json({
                success: false,
                message: "Loan not found."
            });
        }

        return res.status(500).json({
            success: false,
            message: "Could not assign broker."
        });
    }
}
