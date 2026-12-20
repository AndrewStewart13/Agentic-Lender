
package ie.almobile.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

import java.math.BigDecimal
import java.math.RoundingMode

class FirebaseRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    companion object {
        private const val API_BASE_URL = "http://10.0.2.2:3000"

        private const val BORROWER_REGISTRATION_URL =
            "$API_BASE_URL/api/borrowers/register"

        private const val CONNECT_TIMEOUT = 15000
        private const val READ_TIMEOUT = 20000

        private const val APPLICATIONS_COLLECTION = "applications"
        private const val USERS_COLLECTION = "users"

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
            } catch (e: Exception) {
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
    // HTTP GET HELPER
    // ---------------------------------------------------------

    private suspend fun getJson(
        endpoint: String,
        idToken: String
    ): JSONObject = withContext(Dispatchers.IO) {

        val connection = URL(endpoint)
            .openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT
            connection.readTimeout = READ_TIMEOUT

            connection.setRequestProperty(
                "Accept",
                "application/json"
            )

            connection.setRequestProperty(
                "Authorization",
                "Bearer $idToken"
            )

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

            val response = JSONObject(responseText.ifBlank { "{}" })

            if (responseCode !in 200..299) {
                error(
                    response.optString(
                        "message",
                        "Request failed. HTTP $responseCode"
                    )
                )
            }

            response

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

        getFirebaseIdToken(forceRefresh = true)
    }

    // ---------------------------------------------------------
    // SAVE LOAN APPLICATION
    // ---------------------------------------------------------

    suspend fun saveApplication(
        app: LoanApplication,
        aprPercent: Double = 4.0,
        loanType: String = DEFAULT_LOAN_TYPE
    ): String {

        val user = auth.currentUser
            ?: error("Please sign in before saving your application.")

        val uid = user.uid

        require(app.annualGrossIncome.isFinite() &&
                app.annualGrossIncome > 0.0) {
            "Annual gross income must be greater than zero."
        }

        require(app.annualDebtPayments.isFinite() &&
                app.annualDebtPayments >= 0.0) {
            "Annual debt repayments cannot be negative."
        }

        require(app.deposit.isFinite() && app.deposit >= 0.0) {
            "Deposit cannot be negative."
        }

        require(app.propertyPrice.isFinite() &&
                app.propertyPrice > 0.0) {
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

        val applicationId = UUID.randomUUID().toString()

        val applicationData = hashMapOf<String, Any>(
            "id" to applicationId,
            "ownerUid" to uid,
            "annualGrossIncome" to app.annualGrossIncome,
            "annualDebtPayments" to app.annualDebtPayments,
            "deposit" to app.deposit,
            "propertyPrice" to app.propertyPrice,
            "requestedTermYears" to app.requestedTermYears,
            "propertyCounty" to app.propertyCounty.trim(),
            "loanType" to loanType.trim(),
            "aprPercent" to aprPercent,
            "status" to "DRAFT",
            "createdAtEpochMs" to System.currentTimeMillis()
        )

        applicationData["propertyFloorAreaSqM"] =
            app.propertyFloorAreaSqM

        applicationData["propertyBedrooms"] =
            app.propertyBedrooms

        applicationData["propertyType"] =
            app.propertyType

        applicationData["berRating"] =
            app.berRating

        db.collection(USERS_COLLECTION)
            .document(uid)
            .collection(APPLICATIONS_COLLECTION)
            .document(applicationId)
            .set(applicationData)
            .await()

        return applicationId
    }



    suspend fun submitLoanApplication(
        app: LoanApplication
    ): String {

        val uid = currentUid()
            ?: error("Please sign in first.")

        require(app.propertyPrice > app.deposit) {
            "Property price must be greater than the deposit."
        }

        require(app.requestedTermYears in 1..50) {
            "Mortgage term must be between 1 and 50 years."
        }

        // Calculate the loan principal in cents.
        val principalCents = BigDecimal.valueOf(app.propertyPrice)
            .subtract(BigDecimal.valueOf(app.deposit))
            .setScale(2, RoundingMode.HALF_UP)
            .movePointRight(2)
            .toBigIntegerExact()
            .toString()

        // Convert APR percentage into basis points.
        // Example: 4.0% becomes 400 basis points.
        val aprBps = BigDecimal.valueOf(app.aprPercent)
            .movePointRight(2)
            .intValueExact()

        val loanId = UUID.randomUUID().toString()

        val requestBody = JSONObject().apply {
            put("loanId", loanId)
            put("borrowerUid", uid)
            put("loanType", "Mortgage")
            put("principalAmount", principalCents)
            put("aprBps", aprBps)
            put("termMonths", app.requestedTermYears * 12)
        }

        val token = getFirebaseIdToken()

        val response = postJson(
            "$API_BASE_URL/api/loans",
            requestBody,
            token
        )

        if (!response.optBoolean("success", false)) {
            error(
                response.optString(
                    "message",
                    "Could not submit your mortgage application."
                )
            )
        }

        val returnedLoanId = response.optString("loanId")

        if (returnedLoanId.isBlank() || returnedLoanId == "null") {
            error("The server did not return a valid loan ID.")
        }

        return returnedLoanId
    }


    // ---------------------------------------------------------
    // RETRIEVE APPLICATIONS
    // ---------------------------------------------------------

    suspend fun getApplications(): List<Map<String, Any>> {

        val uid = currentUid()
            ?: error("Please sign in first.")

        val snapshot = db.collection(USERS_COLLECTION)
            .document(uid)
            .collection(APPLICATIONS_COLLECTION)
            .get()
            .await()

        return snapshot.documents.mapNotNull {
            it.data
        }
    }

    // ---------------------------------------------------------
    // RETRIEVE SINGLE APPLICATION
    // ---------------------------------------------------------

    suspend fun getApplication(
        applicationId: String
    ): Map<String, Any>? {

        require(applicationId.isNotBlank()) {
            "Application ID is required."
        }

        val uid = currentUid()
            ?: error("Please sign in first.")

        val document = db.collection(USERS_COLLECTION)
            .document(uid)
            .collection(APPLICATIONS_COLLECTION)
            .document(applicationId)
            .get()
            .await()

        return if (document.exists()) {
            document.data
        } else {
            null
        }
    }

    // ---------------------------------------------------------
    // UPDATE APPLICATION STATUS
    // ---------------------------------------------------------

    suspend fun updateApplicationStatus(
        applicationId: String,
        status: String
    ) {

        require(applicationId.isNotBlank()) {
            "Application ID is required."
        }

        require(status.isNotBlank()) {
            "Application status is required."
        }

        val uid = currentUid()
            ?: error("Please sign in first.")

        db.collection(USERS_COLLECTION)
            .document(uid)
            .collection(APPLICATIONS_COLLECTION)
            .document(applicationId)
            .update(
                mapOf(
                    "status" to status.trim(),
                    "updatedAtEpochMs" to System.currentTimeMillis()
                )
            )
            .await()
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

        require(paymentType in listOf("APPRAISAL", "VERIFICATION")) {
            "Invalid payment type."
        }

        // Get the authenticated Firebase user's ID token.
        val token = getFirebaseIdToken()

        // Prepare the payment request.
        val requestBody = JSONObject().apply {
            put("applicationId", applicationId)
            put("paymentType", paymentType)
        }

        // Send the request directly to AL-Core.
        val response = postJson(
            "$API_BASE_URL/api/payments/create-intent",
            requestBody,
            token
        )

        if (!response.optBoolean("success", false)) {
            error(
                response.optString(
                    "message",
                    "Could not create payment."
                )
            )
        }

        val clientSecret = response.optString("clientSecret")

        if (clientSecret.isBlank() || clientSecret == "null") {
            error("Payment server did not return a valid client secret.")
        }

        return mapOf(
            "clientSecret" to clientSecret,
            "paymentIntentId" to response.getString("paymentIntentId"),
            "paymentRecordId" to response.getString("paymentRecordId"),
            "amount" to response.getInt("amount"),
            "currency" to response.getString("currency"),
            "paymentType" to response.getString("paymentType")
        )
    }


    // ---------------------------------------------------------
    // RETRIEVE PAYMENT STATUS FROM AL-CORE BACKEND
    // ---------------------------------------------------------

    suspend fun getPaymentStatus(
        paymentId: String
    ): Map<String, Any> {

        require(paymentId.isNotBlank()) {
            "Payment ID is required."
        }

        val token = getFirebaseIdToken()

        val response = getJson(
            "$API_BASE_URL/api/payments/$paymentId",
            token
        )

        val paymentData = mutableMapOf<String, Any>()

        val iterator = response.keys()

        while (iterator.hasNext()) {
            val key = iterator.next()
            val value = response.opt(key)

            if (value != null && value != JSONObject.NULL) {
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
    // MESSAGING - AL-CORE BACKEND
    // ---------------------------------------------------------

    suspend fun getLoanMessages(
        loanId: String
    ): List<LoanMessage> {

        require(loanId.isNotBlank()) {
            "Loan ID is required."
        }

        val token = getFirebaseIdToken()

        val response = MessagingApi.create().getMessages(
            loanId = loanId,
            authorization = "Bearer $token"
        )

        if (!response.success) {
            error("Could not retrieve messages.")
        }

        return response.messages
    }

    suspend fun sendLoanMessage(
        loanId: String,
        body: String
    ): String {

        require(loanId.isNotBlank()) {
            "Loan ID is required."
        }

        require(body.isNotBlank() && body.length <= 2000) {
            "Message must contain between 1 and 2000 characters."
        }

        val token = getFirebaseIdToken()

        val response = MessagingApi.create().sendMessage(
            loanId = loanId,
            request = SendMessageRequest(
                message = body.trim()
            ),
            authorization = "Bearer $token"
        )

        if (!response.success) {
            error(response.message)
        }

        return response.messageId
            ?: error("The server did not return a message ID.")
    }



}
