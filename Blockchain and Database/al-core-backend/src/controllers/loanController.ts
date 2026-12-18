import type { Request, Response } from "express";
import { db } from "../firebase/firebaseAdmin.js";
import {
    createIntegratedLoan,
    updateIntegratedLoanStatus
} from "../services/integratedLoanService.js";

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
    borrowerPublicId: string;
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
// POST /api/loans
// Create a loan in Firestore and register it
// on the blockchain.
// --------------------------------------------------

export async function createLoan(
    req: Request,
    res: Response
) {
    try {
        // Use the validated request body when validation
        // middleware has been applied.
        const body = (
            res.locals.validatedBody ?? req.body
        ) as CreateLoanBody;

        const {
            loanId,
            borrowerPublicId,
            loanType,
            principalAmount,
            aprBps,
            termMonths
        } = body;

        // Validate required fields.
        if (
            !loanId ||
            !borrowerPublicId ||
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

        // Validate loan type.
        if (!["Mortgage", "HELOC"].includes(loanType)) {
            return res.status(400).json({
                success: false,
                message: "Loan type must be Mortgage or HELOC."
            });
        }

        // Principal amount must be a positive integer
        // represented as a string in cents.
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

        // Validate APR.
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

        // Validate loan term.
        if (
            !Number.isInteger(termMonths) ||
            termMonths <= 0
        ) {
            return res.status(400).json({
                success: false,
                message: "Loan term must be a positive number of months."
            });
        }

        // Call the existing integrated loan service.
        const result = await createIntegratedLoan({
            loanId,
            borrowerPublicId,
            loanType,
            principalAmount: BigInt(principalAmount),
            aprBps,
            termMonths
        });

        return res.status(201).json(result);

    } catch (error) {
        console.error("Create loan API error:", error);

        // Firestore duplicate document ID.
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
// Retrieve a list of loans from Firestore.
// Supports optional status and limit filters.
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

        // Optional status filter.
        if (status) {
            query = query.where("status", "==", status);
        }

        // Sort newest loans first and apply a result limit.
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

        if (!loanId) {
            return res.status(400).json({
                success: false,
                message: "Loan ID is required."
            });
        }

        const loanRef = db
            .collection("loans")
            .doc(loanId);

        const snapshot = await loanRef.get();

        if (!snapshot.exists) {
            return res.status(404).json({
                success: false,
                message: "Loan not found."
            });
        }

        return res.status(200).json({
            success: true,
            loan: {
                ...snapshot.data(),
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
// Update loan status on the blockchain first,
// then update Firestore after confirmation.
// --------------------------------------------------

export async function updateLoanStatus(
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

        const body = (
            res.locals.validatedBody ?? req.body
        ) as UpdateStatusBody;

        const { status } = body;

        if (!loanId) {
            return res.status(400).json({
                success: false,
                message: "Loan ID is required."
            });
        }

        if (!status) {
            return res.status(400).json({
                success: false,
                message: "A new loan status is required."
            });
        }

        // Pending is the initial status assigned during
        // loan creation. It is not an update operation.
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

        // The integrated service submits the blockchain
        // transaction and updates Firestore after confirmation.
        const result = await updateIntegratedLoanStatus(
            loanId,
            status as UpdatableLoanStatus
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

        if (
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
