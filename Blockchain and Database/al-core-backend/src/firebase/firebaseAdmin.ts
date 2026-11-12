import { initializeApp, cert, getApps, type ServiceAccount } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import serviceAccount from "../../firebase-service-account.json" with { type: "json" };

// Reuse the existing Firebase app if it has already been initialized
const firebaseApp =
  getApps().length > 0
    ? getApps()[0]
    : initializeApp({
        credential: cert(serviceAccount as ServiceAccount),
      });

// Export Firestore so other backend files can use it
export const db = getFirestore(firebaseApp);

console.log("Firebase Admin connected successfully.");