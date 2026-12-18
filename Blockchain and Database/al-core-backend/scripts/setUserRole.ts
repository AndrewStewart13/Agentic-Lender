
import { getAuth } from "firebase-admin/auth";
import { firebaseApp } from "../src/firebase/firebaseAdmin.js";

async function main() {
    const email = process.argv[2];
    const role = process.argv[3];

    if (!email || !role) {
        throw new Error(
            "Usage: setUserRole.ts <email> <role>"
        );
    }

    const allowedRoles = ["borrower", "broker", "underwriter"];

    if (!allowedRoles.includes(role)) {
        throw new Error("Invalid role.");
    }

    const auth = getAuth(firebaseApp);
    const user = await auth.getUserByEmail(email);

    await auth.setCustomUserClaims(user.uid, { role });

    console.log(`Assigned role '${role}' to ${email}`);
}

main().catch((error) => {
    console.error("Failed to assign role:", error);
    process.exitCode = 1;
});
