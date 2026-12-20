import type { Request, Response } from "express";
import Stripe from "stripe";
import { FieldValue } from "firebase-admin/firestore";

import { db } from "../firebase/firebaseAdmin.js";
import { getStripe } from "../services/stripeService.js";

const PAYMENT_PRICES = {
  APPRAISAL: 4900,
  VERIFICATION: 2900,
} as const;

type PaymentType = keyof typeof PAYMENT_PRICES;

export async function handleStripeWebhook(
  req: Request,
  res: Response
) {
    console.log("STRIPE WEBHOOK RECEIVED");
    console.log("Request body is Buffer:", Buffer.isBuffer(req.body));
    console.log("Stripe signature present:", !!req.headers["stripe-signature"]);
  const signature = req.headers["stripe-signature"];
  const webhookSecret = process.env.STRIPE_WEBHOOK_SECRET;

  // Check that Stripe's raw request body and signature are available.
  if (!Buffer.isBuffer(req.body)) {
    return res.status(400).json({
      success: false,
      message: "Invalid webhook request body.",
    });
  }

  if (
    typeof signature !== "string" ||
    !webhookSecret ||
    !webhookSecret.startsWith("whsec_")
  ) {
    return res.status(400).json({
      success: false,
      message: "Webhook signature or configuration is missing.",
    });
  }

  let event: Stripe.Event;

  // Verify that this request genuinely came from Stripe.
  try {
    const stripe = getStripe();

    event = stripe.webhooks.constructEvent(
      req.body,
      signature,
      webhookSecret
    );
    console.log("STRIPE SIGNATURE VERIFIED");
    console.log("Stripe event type:", event.type);
  } catch (error) {
    console.error("Stripe webhook signature verification failed:", error);
    console.error("Webhook verification detail:", error);

    return res.status(400).json({
      success: false,
      message: "Invalid Stripe webhook signature.",
    });
  }

  // We only process these three PaymentIntent events.
  const supportedEvents = [
    "payment_intent.succeeded",
    "payment_intent.payment_failed",
    "payment_intent.canceled",
  ];

  if (!supportedEvents.includes(event.type)) {
    return res.status(200).json({
      success: true,
      message: "Event received but not processed.",
    });
  }

  try {
    const paymentIntent = event.data.object as Stripe.PaymentIntent;

    const {
      uid,
      applicationId,
      paymentType,
      paymentRecordId,
    } = paymentIntent.metadata ?? {};

    // Validate the metadata attached when the PaymentIntent was created.
    if (
      !uid ||
      !applicationId ||
      !paymentRecordId ||
      typeof paymentType !== "string" ||
      !Object.hasOwn(PAYMENT_PRICES, paymentType)
    ) {
        console.log("Webhook metadata:", paymentIntent.metadata);
      return res.status(400).json({
        success: false,
        message: "Payment metadata is invalid.",
      });
    }

    const type = paymentType as PaymentType;
    const expectedAmount = PAYMENT_PRICES[type];

    // Verify the amount and currency against our server-side prices.
    const actualAmount =
      event.type === "payment_intent.succeeded"
        ? paymentIntent.amount_received
        : paymentIntent.amount;

    if (
      actualAmount !== expectedAmount ||
      paymentIntent.currency !== "eur"
    ) {
      return res.status(400).json({
        success: false,
        message: "Payment amount or currency does not match.",
      });
    }

    const eventRef = db.collection("stripeEvents").doc(event.id);

    const paymentRecordRef = db
      .collection("borrowers")
      .doc(uid)
      .collection("paymentHistory")
      .doc(paymentRecordId);

    const applicationRef = db
      .collection("users")
      .doc(uid)
      .collection("applications")
      .doc(applicationId);

    await db.runTransaction(async (transaction) => {
      // Read all documents before making any writes.
      const eventSnapshot = await transaction.get(eventRef);

      // Stripe may deliver the same event more than once.
      if (eventSnapshot.exists) {
        return;
      }

      const paymentRecordSnapshot =
        await transaction.get(paymentRecordRef);

      const applicationSnapshot =
        await transaction.get(applicationRef);

      if (!paymentRecordSnapshot.exists) {
        throw new Error("Payment record not found.");
      }

      if (!applicationSnapshot.exists) {
        throw new Error("Application not found.");
      }

      const paymentRecord = paymentRecordSnapshot.data();
      const application = applicationSnapshot.data();

      // Ensure this PaymentIntent matches the original payment record.
      if (
        paymentRecord?.uid !== uid ||
        paymentRecord?.applicationId !== applicationId ||
        paymentRecord?.paymentType !== type ||
        paymentRecord?.amount !== expectedAmount ||
        paymentRecord?.currency !== "eur" ||
        paymentRecord?.stripePaymentIntentId !== paymentIntent.id
      ) {
        throw new Error("Payment record verification failed.");
      }

      // Confirm that the application belongs to this borrower.
      if (application?.ownerUid !== uid) {
        throw new Error("Application ownership verification failed.");
      }

      const currentStatus =
        application?.paymentStatuses?.[type];

      // Never downgrade a payment that has already been confirmed.
      if (currentStatus === "PAID") {
        transaction.set(eventRef, {
          eventId: event.id,
          eventType: event.type,
          processedAt: FieldValue.serverTimestamp(),
        });

        return;
      }

      if (event.type === "payment_intent.succeeded") {
        transaction.update(paymentRecordRef, {
          status: "PAID",
          paidAt: FieldValue.serverTimestamp(),
        });

        transaction.update(applicationRef, {
          [`paymentStatuses.${type}`]: "PAID",
        });
      } else if (event.type === "payment_intent.payment_failed") {
        transaction.update(paymentRecordRef, {
          status: "FAILED",
          updatedAt: FieldValue.serverTimestamp(),
        });

        transaction.update(applicationRef, {
          [`paymentStatuses.${type}`]: "FAILED",
        });
      } else if (event.type === "payment_intent.canceled") {
        transaction.update(paymentRecordRef, {
          status: "CANCELLED",
          updatedAt: FieldValue.serverTimestamp(),
        });

        transaction.update(applicationRef, {
          [`paymentStatuses.${type}`]: "CANCELLED",
        });
      }

      // Record the event so it cannot be processed twice.
      transaction.set(eventRef, {
        eventId: event.id,
        eventType: event.type,
        paymentIntentId: paymentIntent.id,
        uid,
        applicationId,
        paymentType: type,
        processedAt: FieldValue.serverTimestamp(),
      });
    });

    return res.status(200).json({
      success: true,
      message: "Webhook processed successfully.",
    });
  } catch (error) {
    console.error("Stripe webhook processing error:", error);

    // A 500 response tells Stripe that it should retry delivery.
    return res.status(500).json({
      success: false,
      message: "Could not process Stripe webhook.",
    });
  }
}