
import type { Request, Response } from "express";
import { createIntegratedLoan } from "../services/integratedLoanService.js";

export async function createLoan(
    req: Request,
    res: Response
) {
    try {
        const {
            loanId,
            borrowerPublicId,
            loanType,
            principalAmount,
            aprBps,
            termMonths
        } = req.body;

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

        // Validate principal amount.
        if (
            typeof principalAmount !== "string" ||
            !/^\d+$/.test(principalAmount)
        ) {
            return res.status(400).json({
                success: false,
                message: "Principal amount must be a positive integer string in cents."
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

        return res.status(500).json({
            success: false,
            message: error instanceof Error
                ? error.message
                : "An unexpected error occurred."
        });
    }
}
