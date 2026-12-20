
package ie.almobile.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class FirebaseRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance()
) {

    companion object {

        // Android emulator -> local computer backend.
        private const val API_BASE_URL = "http://10.0.2.2:3000"

        private const val BORROWER_REGISTRATION_URL =
            "$API_BASE_URL/api/borrowers/register"

        private const val LOANS_URL =
            "$API_BASE_URL/api/loans"

        private const val CONNECT_TIMEOUT = 15000
        private const val READ_TIMEOUT = 20000

        // IMPORTANT:
        // This value must exist in your backend LoanTypeSchema.
        private const val DEFAULT_LOAN_TYPE = "MORTGAGE"
    }

    // ---------------------------------------------------------
    // AUTHENTICATION
    // ---------------------------------------------------------

    suspend fun register(email: String, password: String) {

        require(email.isNotBlank()) {
            "Please enter your email address."
        }

        require(password.length >= 10) {
            "Use a password of at least 10 characters."
        }

        auth.createUserWithEmailAndPassword(
            email.trim(),
            password
        ).await()
    }

    suspend fun login(email: String, password: String) {

        require(email.isNotBlank()) {
            "Please enter your email address."
        }

        require(password.isNotBlank()) {
            "Please enter your password."
        }

        auth.signInWithEmailAndPassword(
            email.trim(),
            password
        ).await()
    }

    suspend fun sendPasswordReset(email: String) {

        require(email.isNotBlank()) {
            "Please enter your email address."
        }

        auth.sendPasswordResetEmail(email.trim()).await()
    }

    fun signOut() {
        auth.signOut()
    }

    fun currentUid(): String? {
        return auth.currentUser?.uid
    }

    fun currentEmail(): String {
        return auth.currentUser?.email.orEmpty()
    }

    // ---------------------------------------------------------
    // FIREBASE AUTHENTICATION TOKEN
    // ---------------------------------------------------------

    private suspend fun getFirebaseIdToken(
        forceRefresh: Boolean = false
    ): String {

        val user = auth.currentUser
            ?: error("Please sign in first.")

        return user.getIdToken(forceRefresh)
            .await()
            .token
            ?: error("Unable to retrieve your authentication token.")
    }

    // ---------------------------------------------------------
    // HTTP POST HELPER
    // ---------------------------------------------------------

    private suspend fun postJson(
        endpoint: String,
        body: JSONObject,
        idToken: String
    ): JSONObject = withContext(Dispatchers.IO) {

        val connection = URL(endpoint)
            .openConnection() as HttpURLConnection

        try {

            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
            connection.doOutput = true

            connection.setRequestProperty(
                "Content-Type",
                "application/json; charset=utf-8"
            )

            connection.setRequestProperty(
                "Accept",
                "application/json"
            )

            connection.setRequestProperty(
                "Authorization",
                "Bearer $idToken"
            )

            connection.outputStream.use { output ->

                output.write(
                    body.toString().toByteArray(Charsets.UTF_8)
                )
            }

            val responseCode = connection.responseCode

            val responseText = (
                    if (responseCode in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }
                    )?.bufferedReader()?.use {
                    it.readText()
                }.orEmpty()

            val response = try {

                if (responseText.isNotBlank()) {
                    JSONObject(responseText)
                } else {
                    JSONObject()
                }

            } catch (_: Exception) {

                JSONObject().put(
                    "message",
                    responseText.ifBlank {
                        "The server returned an invalid response."
                    }
                )
            }

            if (responseCode !in 200..299) {

                val message = response.optString(
                    "message",
                    response.optString(
                        "error",
                        "Request failed. HTTP $responseCode"
                    )
                )

                error(message)
            }

            response

        } catch (e: Exception) {

            if (e is IllegalStateException) {
                throw e
            }

            throw IllegalStateException(
                e.message ?: "Unable to connect to the AL-Core server.",
                e
            )

        } finally {
            connection.disconnect()
        }
    }

    // ---------------------------------------------------------
    // BORROWER REGISTRATION
    // ---------------------------------------------------------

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

        require(
            Regex("""\d{4}-\d{2}-\d{2}""")
                .matches(dateOfBirth)
        ) {
            "Enter your date of birth in YYYY-MM-DD format."
        }

        val requestBody = JSONObject().apply {

            put("firstName", firstName.trim())
            put("lastName", lastName.trim())
            put("dateOfBirth", dateOfBirth.trim())
        }

        val token = getFirebaseIdToken()

        val response = postJson(
            BORROWER_REGISTRATION_URL,
            requestBody,
            token
        )

        if (!response.optBoolean("success", false)) {

            error(
                response.optString(
                    "message",
                    "Borrower registration failed. Please try again."
                )
            )
        }

        // Refresh the token so updated borrower claims are available.
        getFirebaseIdToken(forceRefresh = true)
    }

    // ---------------------------------------------------------
    // LOAN APPLICATION
    // ---------------------------------------------------------

    /**
     * Submits a mortgage application to:
     *
     * POST /api/loans
     *
     * The backend CreateLoanSchema expects:
     *
     * loanId
     * borrowerUid
     * loanType
     * principalAmount
     * aprBps
     * termMonths
     *
     * Returns the created loan ID.
     */

    suspend fun saveApplication(
        app: LoanApplication,
        aprPercent: Double = 4.0,
        loanType: String = DEFAULT_LOAN_TYPE
    ): String {

        val user = auth.currentUser
            ?: error("Please sign in before saving your application.")

        val uid = user.uid

        // Validate financial information.
        require(app.annualGrossIncome > 0.0) {
            "Annual gross income must be greater than zero."
        }

        require(app.annualDebtPayments >= 0.0) {
            "Annual debt repayments cannot be negative."
        }

        require(app.deposit >= 0.0) {
            "Deposit cannot be negative."
        }

        require(app.propertyPrice > 0.0) {
            "Property price must be greater than zero."
        }

        require(app.deposit < app.propertyPrice) {
            "Deposit must be less than the property price."
        }

        require(app.requestedTermYears in 1..50) {
            "Mortgage term must be between 1 and 50 years."
        }

        require(app.propertyCounty.isNotBlank()) {
            "Please enter the property county."
        }

        require(aprPercent.isFinite() && aprPercent in 0.0..100.0) {
            "APR must be between 0% and 100%."
        }

        require(loanType.isNotBlank()) {
            "Loan type is required."
        }

        // Calculate the requested mortgage principal.
        val principalEuros = BigDecimal.valueOf(app.propertyPrice)
            .subtract(BigDecimal.valueOf(app.deposit))

        require(principalEuros > BigDecimal.ZERO) {
            "Requested mortgage amount must be greater than zero."
        }

        // Backend stores principalAmount as an integer string in cents.
        val principalCents = principalEuros
            .movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .toPlainString()

        // APR basis points:
        // 4.0% = 400 basis points.
        val aprBps = (aprPercent * 100.0)
            .toInt()

        // Backend expects months, not years.
        val termMonths = app.requestedTermYears * 12

        require(termMonths <= 600) {
            "Mortgage term cannot exceed 600 months."
        }

        // Generate a unique application ID.
        val loanId = UUID.randomUUID().toString()

        // Refresh token before submitting the loan.
        val idToken = getFirebaseIdToken(forceRefresh = true)

        val requestBody = JSONObject().apply {

            put("loanId", loanId)

            // The backend must verify this matches the authenticated token UID.
            put("borrowerUid", uid)

            put("loanType", loanType)

            put("principalAmount", principalCents)

            put("aprBps", aprBps)

            put("termMonths", termMonths)
        }

        val response = postJson(
            LOANS_URL,
            requestBody,
            idToken
        )

        if (!response.optBoolean("success", false)) {

            error(
                response.optString(
                    "message",
                    "Your loan application could not be saved."
                )
            )
        }

        // Support common response formats:
        // { success: true, loanId: "..." }
        // { success: true, data: { loanId: "..." } }
        // { success: true, loan: { loanId: "..." } }

        val data = response.optJSONObject("data")
        val loan = response.optJSONObject("loan")

        return response.optString("loanId")
            .takeIf { it.isNotBlank() }
            ?: data?.optString("loanId")
                ?.takeIf { it.isNotBlank() }
            ?: loan?.optString("loanId")
                ?.takeIf { it.isNotBlank() }
            ?: loanId
    }

    // ---------------------------------------------------------
    // STRIPE PAYMENT INTENT
    // ---------------------------------------------------------

    suspend fun createPaymentIntent(
        applicationId: String,
        paymentType: String
    ): Map<String, Any> {

        require(applicationId.isNotBlank()) {
            "Application ID is required."
        }

        require(paymentType.isNotBlank()) {
            "Payment type is required."
        }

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

    // ---------------------------------------------------------
    // CUSTOMER SUPPORT
    // ---------------------------------------------------------

    suspend fun sendSupportRequest(
        request: SupportRequest
    ) {

        val uid = currentUid()
            ?: error("Please sign in first.")

        require(request.message.isNotBlank()) {
            "Please enter a support message."
        }

        db.collection("supportRequests")
            .add(
                mapOf(
                    "ownerUid" to uid,
                    "category" to request.category,
                    "message" to request.message.trim().take(4000),
                    "createdAtEpochMs" to System.currentTimeMillis(),
                    "status" to "OPEN"
                )
            )
            .await()
    }

    // ---------------------------------------------------------
    // REVIEWS
    // ---------------------------------------------------------

    suspend fun submitReview(
        review: ReviewInput
    ) {

        val uid = currentUid()
            ?: error("Please sign in first.")

        require(review.rating in 1..5) {
            "Rating must be between 1 and 5."
        }

        db.collection("reviews")
            .add(
                mapOf(
                    "ownerUid" to uid,
                    "rating" to review.rating,
                    "review" to review.review.take(1000),
                    "createdAtEpochMs" to System.currentTimeMillis()
                )
            )
            .await()
    }

    // ---------------------------------------------------------
    // MESSAGING
    // ---------------------------------------------------------

    suspend fun sendMessage(
        applicationId: String,
        body: String
    ) {

        val uid = currentUid()
            ?: error("Please sign in first.")

        require(applicationId.isNotBlank()) {
            "Application ID is required."
        }

        require(body.isNotBlank() && body.length <= 2000) {
            "Message must contain between 1 and 2000 characters."
        }

        db.collection("messages")
            .document(applicationId)
            .collection("items")
            .add(
                mapOf(
                    "senderUid" to uid,
                    "body" to body.trim(),
                    "sentAtEpochMs" to System.currentTimeMillis()
                )
            )
            .await()
    }
}
