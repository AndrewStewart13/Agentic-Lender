
import "dotenv/config";
import express from "express";

import loanRoutes from "./routes/loanRoutes.js";
import documentAuditRoutes from "./routes/documentAuditRoutes.js";
import borrowerRoutes from "./routes/borrowerRoutes.js";
import paymentRoutes from "./routes/paymentRoutes.js";
import { handleStripeWebhook } from "./controllers/stripeWebhookController.js";

const app = express();
const PORT = Number(process.env.PORT) || 3000;

// ---------------------------------------------------------
// STRIPE WEBHOOK
// ---------------------------------------------------------

// IMPORTANT:
// This route must be registered BEFORE express.json().
// Stripe requires the raw request body to verify signatures.

app.post(
  "/api/payments/stripe/webhook",
  express.raw({ type: "application/json" }),
  handleStripeWebhook
);

// ---------------------------------------------------------
// MIDDLEWARE
// ---------------------------------------------------------

app.use(express.json());

// ---------------------------------------------------------
// BORROWER REGISTRATION
// ---------------------------------------------------------

// Self-registration verifies the Firebase ID token itself.
// It must remain outside the role-based authentication middleware.

app.use("/api/borrowers", borrowerRoutes);

// ---------------------------------------------------------
// PAYMENT ROUTES
// ---------------------------------------------------------

console.log("Registering payment routes at /api/payments");

app.use("/api/payments", paymentRoutes);

// ---------------------------------------------------------
// LOAN ROUTES
// ---------------------------------------------------------

console.log("Registering loan routes at /api/loans");

app.use("/api/loans", loanRoutes);
app.use("/api/loans", documentAuditRoutes);

// ---------------------------------------------------------
// HEALTH CHECK
// ---------------------------------------------------------

app.get("/api/health", (_req, res) => {
  res.status(200).json({
    success: true,
    message: "AL-Core API is running.",
    timestamp: new Date().toISOString(),
  });
});

// ---------------------------------------------------------
// START SERVER
// ---------------------------------------------------------

app.listen(PORT, () => {
  console.log(`AL-Core API running on http://localhost:${PORT}`);
});

export default app;
