
import { getAuth } from "firebase-admin/auth";
import "../src/firebase/firebaseAdmin.js";

async function main() {
  const user = await getAuth().getUserByEmail("testbroker2@gmail.com");

  console.log("Broker UID:", user.uid);
  console.log("Broker role:", user.customClaims?.role);
}

main().catch(console.error);
