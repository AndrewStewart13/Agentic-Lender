import { Router } from "express";
import { registerBorrowerProfile } from "../controllers/borrowerRegistrationController.js";

const router = Router();

// This endpoint verifies the Firebase ID token itself because a newly
// registered user does not have a role claim yet.
router.post("/register", registerBorrowerProfile);

export default router;
