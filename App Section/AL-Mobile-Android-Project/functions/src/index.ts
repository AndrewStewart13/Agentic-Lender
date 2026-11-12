import { initializeApp } from "firebase-admin/app";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import Stripe from "stripe";

initializeApp();
const db = getFirestore();
const stripeSecret = defineSecret("STRIPE_SECRET_KEY");

export const createPaymentIntent = onCall({ secrets: [stripeSecret], enforceAppCheck: true }, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Sign in required.");
  const { applicationId, paymentType } = request.data as { applicationId?: string; paymentType?: string };
  if (!applicationId || !["APPRAISAL", "VERIFICATION"].includes(paymentType ?? "")) {
    throw new HttpsError("invalid-argument", "Provide applicationId and a supported paymentType.");
  }
  const appRef = db.collection("users").doc(request.auth.uid).collection("applications").doc(applicationId);
  const appSnap = await appRef.get();
  if (!appSnap.exists) throw new HttpsError("not-found", "Application not found.");
  // Configure these fixed amounts in server-side policy; never accept an amount from the client.
  const amount = paymentType === "APPRAISAL" ? 4900 : 2900; // EUR cents; change to approved pricing
  const stripe = new Stripe(stripeSecret.value());
  const intent = await stripe.paymentIntents.create({
    amount, currency: "eur",
    automatic_payment_methods: { enabled: true },
    metadata: { uid: request.auth.uid, applicationId, paymentType }
  }, { idempotencyKey: `${request.auth.uid}:${applicationId}:${paymentType}` });
  await db.collection("paymentRecords").add({
    ownerUid: request.auth.uid, applicationId, paymentType, amount, currency: "eur",
    stripePaymentIntentId: intent.id, status: "CREATED", createdAt: FieldValue.serverTimestamp()
  });
  return { clientSecret: intent.client_secret, paymentIntentId: intent.id, amount, currency: "eur" };
});

/**
 * Example webhook endpoint intentionally omitted: production must verify Stripe-Signature
 * against the raw request body and update payment status only from verified webhook events.
 * Do not mark a fee paid merely because the Android client reports success.
 */
