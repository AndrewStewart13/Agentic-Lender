
import type { Request, Response } from "express";
import { FieldValue } from "firebase-admin/firestore";
import { db } from "../firebase/firebaseAdmin.js";
import { getStripe } from "../services/stripeService.js";

const PAYMENT_PRICES = {
  APPRAISAL: 4900,
  VERIFICATION: 2900,
} as const;

type PaymentType = keyof typeof PAYMENT_PRICES;

export async function createPaymentIntent(
  req: Request,
  res: Response
) {
  try {
    const uid = req.user?.uid;

    if (!uid) {
      return res.status(401).json({
        success: false,
        message: "Authentication required.",
      });
    }

    const { applicationId, paymentType } = req.body ?? {};

    if (
      typeof applicationId !== "string" ||
      !/^[a-zA-Z0-9_-]{1,128}$/.test(applicationId) ||
      typeof paymentType !== "string" ||
      !Object.hasOwn(PAYMENT_PRICES, paymentType)
    ) {
      return res.status(400).json({
        success: false,
        message: "A valid applicationId and paymentType are required.",
      });
    }

    const type = paymentType as PaymentType;
    const amount = PAYMENT_PRICES[type];

    console.log("[PAYMENT] Request received", {
        uid,
        applicationId,
        paymentType
    });

    // Confirm the borrower profile exists.
    const borrowerRef = db.collection("borrowers").doc(uid);
    const borrowerSnapshot = await borrowerRef.get();

    console.log("[PAYMENT] Borrower lookup:", {
        uid,
        exists: borrowerSnapshot.exists
    });

    if (!borrowerSnapshot.exists) {
      return res.status(403).json({
        success: false,
        message: "Borrower profile not found.",
      });
    }

    

    // Confirm the application belongs to this authenticated user.
    const applicationRef = db
      .collection("users")
      .doc(uid)
      .collection("applications")
      .doc(applicationId);

    const applicationSnapshot = await applicationRef.get();

    console.log("Payment lookup UID:", uid);
    console.log("Borrower exists:", borrowerSnapshot.exists);
    console.log("Application ID:", applicationId);
    console.log("Application exists:", applicationSnapshot.exists);

    if (!applicationSnapshot.exists) {
      return res.status(404).json({
        success: false,
        message: "Application not found.",
      });
    }

    const applicationData = applicationSnapshot.data();

    if (
      applicationData?.ownerUid &&
      applicationData.ownerUid !== uid
    ) {
      return res.status(403).json({
        success: false,
        message: "You do not own this application.",
      });
    }

    const currentStatus =
      applicationData?.paymentStatuses?.[type];

    if (currentStatus === "PAID") {
      return res.status(409).json({
        success: false,
        message: "This payment has already been completed.",
      });
    }

    const paymentRecordRef = borrowerRef
      .collection("paymentHistory")
      .doc();

    const stripe = getStripe();

    const paymentIntent = await stripe.paymentIntents.create(
      {
        amount,
        currency: "eur",
        automatic_payment_methods: {
          enabled: true,
        },
        metadata: {
          uid,
          applicationId,
          paymentType: type,
          paymentRecordId: paymentRecordRef.id,
        },
      },
      {
        idempotencyKey: paymentRecordRef.id,
      }
    );

    await db.runTransaction(async (transaction) => {
      transaction.set(paymentRecordRef, {
        paymentRecordId: paymentRecordRef.id,
        uid,
        applicationId,
        paymentType: type,
        amount,
        currency: "eur",
        status: "PENDING",
        stripePaymentIntentId: paymentIntent.id,
        createdAt: FieldValue.serverTimestamp(),
      });

      transaction.update(applicationRef, {
        [`paymentStatuses.${type}`]: "PENDING",
      });
    });

    return res.status(201).json({
      success: true,
      clientSecret: paymentIntent.client_secret,
      paymentIntentId: paymentIntent.id,
      paymentRecordId: paymentRecordRef.id,
      amount,
      currency: "eur",
      paymentType: type,
    });
  } catch (error) {
    console.error("Create payment intent error:", error);

    return res.status(500).json({
      success: false,
      message: "Could not create the payment. Please try again.",
    });
  }
}
