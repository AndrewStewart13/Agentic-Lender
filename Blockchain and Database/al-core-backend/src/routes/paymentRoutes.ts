
import { Router } from "express";
import { createPaymentIntent } from "../controllers/paymentController.js";
import { authenticate, requireRole } from "../middleware/auth.js";

const router = Router();

router.post(
  "/create-intent",
  authenticate,
  requireRole("borrower"),
  createPaymentIntent
);

export default router;
