
package ie.almobile.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class FirebaseRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance()
) {

    companion object {
        // Android emulator address for your local computer's backend.
        // Change this for a physical device or production server.
        private const val BORROWER_REGISTRATION_URL =
            "http://10.0.2.2:3000/api/borrowers/register"
    }

    suspend fun register(email: String, password: String) {
        require(email.isNotBlank() && password.length >= 10) {
            "Use a valid email and a password of at least 10 characters."
        }

        auth.createUserWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun login(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun sendPasswordReset(email: String) {
        require(email.isNotBlank())
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    fun signOut() = auth.signOut()

    fun currentUid(): String? = auth.currentUser?.uid

    fun currentEmail(): String = auth.currentUser?.email.orEmpty()

    /**
     * Registers the signed-in Firebase user as a borrower
     * through the AL-Core backend.
     *
     * The backend assigns the borrower role and creates
     * the corresponding Firestore borrower profile.
     */
    suspend fun registerBorrowerProfile(
        firstName: String,
        lastName: String,
        dateOfBirth: String
    ) {
        require(firstName.isNotBlank()) {
            "Please enter your first name."
        }

        require(lastName.isNotBlank()) {
            "Please enter your last name."
        }

        require(Regex("""\d{4}-\d{2}-\d{2}""").matches(dateOfBirth)) {
            "Enter your date of birth in YYYY-MM-DD format."
        }

        val user = auth.currentUser
            ?: error("Please create an account or sign in first.")

        // Obtain the Firebase ID token for backend authentication.
        val idToken = user.getIdToken(false).await().token
            ?: error("Unable to retrieve your Firebase authentication token.")

        withContext(Dispatchers.IO) {
            val connection = URL(BORROWER_REGISTRATION_URL)
                .openConnection() as HttpURLConnection

            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.doOutput = true

                connection.setRequestProperty(
                    "Content-Type",
                    "application/json"
                )

                connection.setRequestProperty(
                    "Authorization",
                    "Bearer $idToken"
                )

                val requestBody = JSONObject().apply {
                    put("firstName", firstName.trim())
                    put("lastName", lastName.trim())
                    put("dateOfBirth", dateOfBirth.trim())
                }

                connection.outputStream.use { output ->
                    output.write(
                        requestBody.toString().toByteArray(Charsets.UTF_8)
                    )
                }

                val responseCode = connection.responseCode

                val responseText = (
                        if (responseCode in 200..299) {
                            connection.inputStream
                        } else {
                            connection.errorStream
                        }
                        )?.bufferedReader()?.use { it.readText() } ?: ""

                val response = if (responseText.isNotBlank()) {
                    JSONObject(responseText)
                } else {
                    JSONObject()
                }

                if (responseCode !in 200..299 ||
                    !response.optBoolean("success", false)
                ) {
                    val errorMessage = response.optString(
                        "message",
                        "Borrower registration failed. Please try again."
                    )

                    error(errorMessage)
                }

            } finally {
                connection.disconnect()
            }
        }

        // The backend has assigned the borrower custom claim.
        // Force-refresh the token so subsequent API requests
        // include the updated role claim.
        val signedInUser = auth.currentUser
            ?: error("Your Firebase session has expired. Please sign in again.")

        signedInUser.getIdToken(true).await()
    }

    suspend fun saveApplication(app: LoanApplication): String {
        val uid = currentUid() ?: error("Please sign in first.")

        val ref = db.collection("users")
            .document(uid)
            .collection("applications")
            .document()

        val data = mapOf(
            "id" to ref.id,
            "ownerUid" to uid,
            "status" to app.status,
            "annualGrossIncome" to app.annualGrossIncome,
            "annualDebtPayments" to app.annualDebtPayments,
            "deposit" to app.deposit,
            "requestedTermYears" to app.requestedTermYears,
            "propertyCounty" to app.propertyCounty,
            "propertyPrice" to app.propertyPrice,
            "createdAtEpochMs" to app.createdAtEpochMs
        )

        ref.set(data).await()

        return ref.id
    }

    suspend fun createPaymentIntent(
        applicationId: String,
        paymentType: String
    ): Map<String, Any> {

        val result = functions
            .getHttpsCallable("createPaymentIntent")
            .call(
                mapOf(
                    "applicationId" to applicationId,
                    "paymentType" to paymentType
                )
            )
            .await()

        val response = result.getData()

        if (response !is Map<*, *>) {
            error("Invalid payment response.")
        }

        val paymentData = mutableMapOf<String, Any>()

        for ((key, value) in response) {
            if (key is String && value != null) {
                paymentData[key] = value
            }
        }

        return paymentData
    }

    suspend fun sendSupportRequest(request: SupportRequest) {
        val uid = currentUid() ?: error("Please sign in first.")

        db.collection("supportRequests").add(
            mapOf(
                "ownerUid" to uid,
                "category" to request.category,
                "message" to request.message.take(4000),
                "createdAtEpochMs" to System.currentTimeMillis(),
                "status" to "OPEN"
            )
        ).await()
    }

    suspend fun submitReview(review: ReviewInput) {
        val uid = currentUid() ?: error("Please sign in first.")

        require(review.rating in 1..5)

        db.collection("reviews").add(
            mapOf(
                "ownerUid" to uid,
                "rating" to review.rating,
                "review" to review.review.take(1000),
                "createdAtEpochMs" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun sendMessage(applicationId: String, body: String) {
        val uid = currentUid() ?: error("Please sign in first.")

        require(body.isNotBlank() && body.length <= 2000)

        db.collection("messages")
            .document(applicationId)
            .collection("items")
            .add(
                mapOf(
                    "senderUid" to uid,
                    "body" to body.trim(),
                    "sentAtEpochMs" to System.currentTimeMillis()
                )
            ).await()
    }
}
