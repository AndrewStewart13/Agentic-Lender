
import type { Request, Response } from "express";
import { db } from "../firebase/firebaseAdmin.js";
import { FieldValue } from "firebase-admin/firestore";

// Check that the signed-in user belongs to this loan.
async function getAuthorisedLoan(
    req: Request,
    res: Response
) {
    const uid = req.user?.uid;
    const role = req.user?.role;
    const loanId = req.params.loanId;

    if (!uid || !role) {
        res.status(401).json({
            success: false,
            message: "Authentication information is missing."
        });
        return null;
    }

    if (
        role !== "borrower" &&
        role !== "broker"
    ) {
        res.status(403).json({
            success: false,
            message: "You cannot access loan messages."
        });
        return null;
    }

    if (
        typeof loanId !== "string" ||
        !loanId.trim()
    ) {
        res.status(400).json({
            success: false,
            message: "A valid loan ID is required."
        });
        return null;
    }

    const loanRef = db.collection("loans").doc(loanId);
    const loanSnapshot = await loanRef.get();

    if (!loanSnapshot.exists) {
        res.status(404).json({
            success: false,
            message: "Loan not found."
        });
        return null;
    }

    const loan = loanSnapshot.data()!;

    const isBorrower =
        role === "borrower" &&
        loan.borrowerUid === uid;

    const isAssignedBroker =
        role === "broker" &&
        loan.assignedBrokerUid === uid;

    if (!isBorrower && !isAssignedBroker) {
        res.status(404).json({
            success: false,
            message: "Loan not found."
        });
        return null;
    }

    // Also confirm that the broker profile is active.
    if (isAssignedBroker) {
        const brokerSnapshot = await db
            .collection("brokers")
            .doc(uid)
            .get();

        if (
            !brokerSnapshot.exists ||
            brokerSnapshot.data()?.active !== true
        ) {
            res.status(403).json({
                success: false,
                message: "Your broker account is not active."
            });
            return null;
        }
    }

    return {
        loanRef,
        uid,
        role
    };
}

// GET /api/loans/:loanId/messages
export async function getLoanMessages(
    req: Request,
    res: Response
) {
    try {
        const access = await getAuthorisedLoan(req, res);

        if (!access) return;

        const snapshot = await access.loanRef
            .collection("messages")
            .orderBy("createdAt", "asc")
            .get();

        const messages = snapshot.docs.map((document) => ({
            messageId: document.id,
            ...document.data()
        }));

        return res.status(200).json({
            success: true,
            count: messages.length,
            messages
        });

    } catch (error) {
        console.error("Get messages error:", error);

        return res.status(500).json({
            success: false,
            message: "Could not retrieve messages."
        });
    }
}

// POST /api/loans/:loanId/messages
export async function sendLoanMessage(
    req: Request,
    res: Response
) {
    try {
        const access = await getAuthorisedLoan(req, res);

        if (!access) return;

        const message =
            typeof req.body?.message === "string"
                ? req.body.message.trim()
                : "";

        if (!message || message.length > 2000) {
            return res.status(400).json({
                success: false,
                message: "Message must contain between 1 and 2000 characters."
            });
        }

        const messageRef = access.loanRef
            .collection("messages")
            .doc();

        await messageRef.set({
            senderUid: access.uid,
            senderRole: access.role,
            message,
            createdAt: FieldValue.serverTimestamp()
        });

        return res.status(201).json({
            success: true,
            message: "Message sent successfully.",
            messageId: messageRef.id
        });

    } catch (error) {
        console.error("Send message error:", error);

        return res.status(500).json({
            success: false,
            message: "Could not send message."
        });
    }
}
