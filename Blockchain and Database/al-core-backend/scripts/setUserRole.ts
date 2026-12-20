
import { getAuth } from "firebase-admin/auth";
import { FieldValue } from "firebase-admin/firestore";
import { firebaseApp, db } from "../src/firebase/firebaseAdmin.js";

async function main() {
    const email = process.argv[2];
    const role = process.argv[3];

    if (!email || !role) {
        throw new Error(
            "Usage: setUserRoles.ts <email> <role>"
        );
    }

    const allowedRoles = ["borrower", "broker", "underwriter"];

    if (!allowedRoles.includes(role)) {
        throw new Error("Invalid role.");
    }

    const auth = getAuth(firebaseApp);
    const user = await auth.getUserByEmail(email);

    // Preserve any other existing custom claims.
    const existingClaims = user.customClaims ?? {};

    await auth.setCustomUserClaims(user.uid, {
        ...existingClaims,
        role
    });

    // Automatically create or update the broker profile.
    const brokerRef = db.collection("brokers").doc(user.uid);

    if (role === "broker") {
        await brokerRef.set({
            uid: user.uid,
            name: user.displayName ?? "",
            email: user.email ?? email,
            role: "broker",
            active: true,
            updatedAt: FieldValue.serverTimestamp(),
            createdAt: FieldValue.serverTimestamp()
        }, { merge: true });

        console.log(`Broker profile created/updated for ${email}`);
    } else {
        // Deactivate an existing broker profile if their role changes.
        const brokerSnapshot = await brokerRef.get();

        if (brokerSnapshot.exists) {
            await brokerRef.update({
                active: false,
                updatedAt: FieldValue.serverTimestamp()
            });

            console.log(`Broker profile deactivated for ${email}`);
        }
    }

    console.log(`Assigned role '${role}' to ${email}`);
}

main().catch((error) => {
    console.error("Failed to assign role:", error);
    process.exitCode = 1;
});
