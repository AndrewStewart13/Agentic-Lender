
import {
    initializeApp,
    cert,
    getApps,
    type ServiceAccount
} from "firebase-admin/app";

import { getFirestore } from "firebase-admin/firestore";

import serviceAccount from "../../firebase-service-account.json" with {
    type: "json"
};

export const firebaseApp =
    getApps().length > 0
        ? getApps()[0]
        : initializeApp({
            credential: cert(serviceAccount as ServiceAccount),
        });

export const db = getFirestore(firebaseApp);

console.log("Firebase Admin connected successfully.");
