
import type { Request, Response, NextFunction } from "express";
import { getAuth } from "firebase-admin/auth";

// These roles must be assigned by a trusted administrator
// using Firebase Admin custom claims.
export type UserRole = "borrower" | "broker" | "underwriter";

export interface AuthenticatedUser {
  uid: string;
  email?: string;
  role: UserRole;
}

// Make req.user available throughout the Express application.
declare global {
  namespace Express {
    interface Request {
      user?: AuthenticatedUser;
    }
  }
}

const VALID_ROLES: UserRole[] = [
  "borrower",
  "broker",
  "underwriter",
];

export async function authenticate(
  req: Request,
  res: Response,
  next: NextFunction
) {
  try {
    const authorization = req.headers.authorization;

    if (!authorization?.startsWith("Bearer ")) {
      return res.status(401).json({
        success: false,
        message: "Authentication token is required.",
      });
    }

    const token = authorization.slice(7).trim();

    if (!token) {
      return res.status(401).json({
        success: false,
        message: "Authentication token is missing.",
      });
    }

    // checkRevoked=true also checks whether the user's token
    // has been revoked.
    const decodedToken = await getAuth().verifyIdToken(token, true);

    const role = decodedToken.role as UserRole | undefined;

    if (!role || !VALID_ROLES.includes(role)) {
      return res.status(403).json({
        success: false,
        message: "Your account does not have an authorised role.",
      });
    }

    req.user = {
      uid: decodedToken.uid,
      email: decodedToken.email,
      role,
    };

    next();
  } catch (error) {
    console.error("Authentication error:", error);

    return res.status(401).json({
      success: false,
      message: "Invalid or expired authentication token.",
    });
  }
}

export function requireRole(...allowedRoles: UserRole[]) {
  return (
    req: Request,
    res: Response,
    next: NextFunction
  ) => {
    if (!req.user) {
      return res.status(401).json({
        success: false,
        message: "You must be authenticated.",
      });
    }

    if (!allowedRoles.includes(req.user.role)) {
      return res.status(403).json({
        success: false,
        message: "You do not have permission to perform this action.",
      });
    }

    next();
  };
}
