
import { Router } from "express";
import { createLoan } from "../controllers/loanController.js";

const router = Router();

router.post("/", createLoan);

export default router;
