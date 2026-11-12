import { db } from "../src/firebase/firebaseAdmin.js";

async function main() {
  console.log("Checking Firebase connection...");

  const collections = await db.listCollections();

  console.log("Connected to Firestore successfully!");
  console.log("Existing collections:");

  if (collections.length === 0) {
    console.log("No collections found yet. That's okay!");
  } else {
    for (const collection of collections) {
      console.log("-", collection.id);
    }
  }
}

main().catch((error) => {
  console.error("Firebase connection failed:", error);
  process.exitCode = 1;
});