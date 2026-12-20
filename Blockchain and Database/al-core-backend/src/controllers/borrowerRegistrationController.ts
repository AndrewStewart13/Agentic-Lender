import type { Request, Response } from "express";
import { getAuth } from "firebase-admin/auth";
import { FieldValue } from "firebase-admin/firestore";
import { db } from "../firebase/firebaseAdmin.js";

interface RegistrationBody {
  firstName: string;
  lastName: string;
  dateOfBirth: string;
}

function parseRegistrationBody(body: unknown): RegistrationBody | null {
  if (!body || typeof body !== "object" || Array.isArray(body)) return null;
  const value = body as Record<string, unknown>;
  const allowedKeys = new Set(["firstName", "lastName", "dateOfBirth"]);
  if (Object.keys(value).some((key) => !allowedKeys.has(key))) return null;
  if (typeof value.firstName !== "string" || typeof value.lastName !== "string" || typeof value.dateOfBirth !== "string") return null;

  const firstName = value.firstName.trim();
  const lastName = value.lastName.trim();
  const dateOfBirth = value.dateOfBirth.trim();
  if (!firstName || firstName.length > 80 || !lastName || lastName.length > 80) return null;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(dateOfBirth)) return null;
  return { firstName, lastName, dateOfBirth };
}

function isRealDate(value: string): boolean {
  const [year, month, day] = value.split("-").map(Number);
  const date = new Date(Date.UTC(year, month - 1, day));
  return date.getUTCFullYear() === year
    && date.getUTCMonth() === month - 1
    && date.getUTCDate() === day
    && year >= 1900
    && date.getTime() <= Date.now();
}

/**
 * POST /api/borrowers/register
 *
 * Called after Firebase email/password account creation. The caller's
 * Firebase ID token identifies the account; UID and email are never
 * accepted from the request body.
 */
export async function registerBorrowerProfile(
  req: Request,
  res: Response
) {
  try {
    const authorization = req.headers.authorization;
    if (!authorization?.startsWith("Bearer ")) {
      return res.status(401).json({
        success: false,
        message: "A Firebase ID token is required.",
      });
    }

    const idToken = authorization.slice(7).trim();
    if (!idToken) {
      return res.status(401).json({
        success: false,
        message: "A Firebase ID token is required.",
      });
    }

    let decoded;
    try {
      decoded = await getAuth().verifyIdToken(idToken, true);
    } catch {
      return res.status(401).json({
        success: false,
        message: "Invalid or expired Firebase ID token.",
      });
    }

    if (!decoded.email) {
      return res.status(400).json({
        success: false,
        message: "The authenticated Firebase account has no email address.",
      });
    }

    const parsed = parseRegistrationBody(req.body);
    if (!parsed) {
      return res.status(400).json({
        success: false,
        message: "Provide firstName, lastName and dateOfBirth (YYYY-MM-DD).",
      });
    }

    const { firstName, lastName, dateOfBirth } = parsed;
    if (!isRealDate(dateOfBirth)) {
      return res.status(400).json({
        success: false,
        message: "Date of birth must be a valid past date in YYYY-MM-DD format.",
      });
    }

    const auth = getAuth();
    const userRecord = await auth.getUser(decoded.uid);
    const existingRole = userRecord.customClaims?.role;

    // This public self-registration endpoint may only grant borrower.
    // It must never downgrade or overwrite broker/underwriter privileges.
    if (existingRole && existingRole !== "borrower") {
      return res.status(403).json({
        success: false,
        message: "This account already has a different authorised role.",
      });
    }

    if (existingRole !== "borrower") {
      await auth.setCustomUserClaims(decoded.uid, {
        ...(userRecord.customClaims ?? {}),
        role: "borrower",
      });
    }

    const borrowerRef = db.collection("borrowers").doc(decoded.uid);
    const existingProfile = await borrowerRef.get();

    await borrowerRef.set({
      email: decoded.email,
      firebaseUid: decoded.uid,
      firstName,
      lastName,
      dateOfBirth,
      role: "borrower",
      ...(existingProfile.exists
        ? {}
        : { createdAt: FieldValue.serverTimestamp() }),
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });

    return res.status(existingProfile.exists ? 200 : 201).json({
      success: true,
      message: "Borrower profile registered successfully.",
      borrower: {
        firebaseUid: decoded.uid,
        email: decoded.email,
        firstName,
        lastName,
        dateOfBirth,
        role: "borrower",
      },
      // The client must force-refresh its ID token after this response
      // before calling endpoints protected by the role middleware.
      refreshIdToken: true,
    });
  } catch (error) {
    console.error("Borrower registration error:", error);
    return res.status(500).json({
      success: false,
      message: "Could not register the borrower profile.",
    });
  }
}
