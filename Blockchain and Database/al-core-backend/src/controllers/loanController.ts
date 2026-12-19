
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

// --------------------------------------------------
// Helper: get authenticated Firebase UID
// --------------------------------------------------

function getActorUid(req: Request): string | null {
    return req.user?.uid ?? null;
}

// --------------------------------------------------
// POST /api/loans
// Create loan in Firestore and register on blockchain.
// --------------------------------------------------

export async function createLoan(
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

        const body = (
            res.locals.validatedBody ?? req.body
        ) as CreateLoanBody;

        const {
            loanId,
            borrowerUid,
            loanType,
            principalAmount,
            aprBps,
            termMonths
        } = body;

        if (
            !loanId?.trim() ||
            !borrowerUid?.trim() ||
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

        if (!["Mortgage", "HELOC"].includes(loanType)) {
            return res.status(400).json({
                success: false,
                message: "Loan type must be Mortgage or HELOC."
            });
        }

        if (
            typeof principalAmount !== "string" ||
            !/^\d+$/.test(principalAmount) ||
            BigInt(principalAmount) <= 0n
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

        const borrower = await getAuth().getUser(borrowerUid);

        if (borrower.customClaims?.role !== "borrower") {
            return res.status(400).json({
                success: false,
                message: "The specified Firebase user is not a borrower."
            });
        }

        const result = await createIntegratedLoan({
            loanId,
            borrowerUid,
            assignedBrokerUid: null,
            loanType,
            principalAmount: BigInt(principalAmount),
            aprBps,
            termMonths,
            actorUid
        });

        return res.status(201).json(result);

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
// Brokers only see loans assigned to them.
// Borrowers only see their own loans.
// --------------------------------------------------

export async function listLoans(
    req: Request,
    res: Response
) {
    try {
        const queryParams = (
            res.locals.validatedQuery ?? req.query
        ) as ListLoansQuery;

        const { status, limit } = queryParams;

        let query: FirebaseFirestore.Query =
            db.collection("loans");

        
        // Restrict brokers to their assigned loans.
        if (req.user?.role === "broker") {
            query = query.where(
                "assignedBrokerUid",
                "==",
                req.user.uid
            );
        }

        // Restrict borrowers to loans belonging to their Firebase UID.
        if (req.user?.role === "borrower") {
            query = query.where(
                "borrowerUid",
                "==",
                req.user.uid
            );
        }

        if (status) {
            query = query.where("status", "==", status);
        }

        const snapshot = await query
            .orderBy("createdAt", "desc")
            .limit(limit ?? 25)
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
// Brokers can only access their assigned loans.
// --------------------------------------------------

export async function getLoan(
    req: Request,
    res: Response
) {
    try {
        const loanId = req.params.loanId;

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

        
        // Prevent brokers from accessing loans assigned to others.
        if (
            req.user?.role === "broker" &&
            loanData?.assignedBrokerUid !== req.user.uid
        ) {
            return res.status(404).json({
                success: false,
                message: "Loan not found."
            });
        }

        // Prevent borrowers from accessing another borrower's loan.
        if (
            req.user?.role === "borrower" &&
            loanData?.borrowerUid !== req.user.uid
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

        return res.status(200).json(result);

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
            message.toLowerCase().includes("status unchanged")
        ) {
            return res.status(409).json({
                success: false,
                message
            });
        }

        if (message.toLowerCase().includes("not confirmed")) {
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
// Brokers can only access events for their assigned loans.
// --------------------------------------------------

export async function getLoanAuditEvents(
    req: Request,
    res: Response
) {
    try {
        const loanId = req.params.loanId;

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

        // Prevent brokers from viewing another broker's audit events.
        if (
            req.user?.role === "broker" &&
            loanData?.assignedBrokerUid !== req.user.uid
        ) {
            return res.status(404).json({
                success: false,
                message: "Loan not found."
            });
        }


        // Prevent borrowers from viewing another borrower's audit events.
        if (
            req.user?.role === "borrower" &&
            loanData?.borrowerUid !== req.user.uid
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

        const body = res.locals.validatedBody ?? req.body;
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

        // Confirm that the Firebase user exists and has the broker role.
        let broker;

        try {
            broker = await getAuth().getUser(brokerUid);
        } catch (error) {
            const errorCode = (error as { code?: string }).code;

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

        // Update the loan and record its audit event atomically.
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
