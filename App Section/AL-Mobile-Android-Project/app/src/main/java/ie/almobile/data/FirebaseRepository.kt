
package ie.almobile.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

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

                throw IllegalStateException(message)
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

            val response = try {
                JSONObject(responseText.ifBlank { "{}" })
            } catch (e: Exception) {
                throw IllegalStateException(
                    "The server returned an invalid response.",
                    e
                )
            }

            if (responseCode !in 200..299) {
                throw IllegalStateException(
                    response.optString(
                        "message",
                        response.optString(
                            "error",
                            "Request failed. HTTP $responseCode"
                        )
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

    suspend fun register(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        dateOfBirth: String
    ) {
        require(email.isNotBlank()) {
            "Please enter your email address."
        }

        require(password.length >= 10) {
            "Use a password of at least 10 characters."
        }

        // Create Firebase Authentication account.
        auth.createUserWithEmailAndPassword(
            email.trim(),
            password
        ).await()

        try {
            // Automatically create the borrower's Firestore profile.
            registerBorrowerProfile(
                firstName = firstName,
                lastName = lastName,
                dateOfBirth = dateOfBirth
            )
        } catch (e: Exception) {
            // Do not silently leave an incomplete registration.
            throw IllegalStateException(
                "Your account was created, but borrower registration failed: ${e.message}",
                e
            )
        }
    }

    // ---------------------------------------------------------
    // SAVE OR UPDATE A DRAFT APPLICATION
    // ---------------------------------------------------------

    suspend fun saveApplication(
        app: LoanApplication,
        aprPercent: Double = app.aprPercent,
        loanType: String = DEFAULT_LOAN_TYPE
    ): String {

        val user = auth.currentUser
            ?: error("Please sign in before saving your application.")

        val uid = user.uid

        require(
            app.annualGrossIncome.isFinite() &&
                    app.annualGrossIncome > 0.0
        ) {
            "Annual gross income must be greater than zero."
        }

        require(
            app.annualDebtPayments.isFinite() &&
                    app.annualDebtPayments >= 0.0
        ) {
            "Annual debt repayments cannot be negative."
        }

        require(
            app.deposit.isFinite() &&
                    app.deposit >= 0.0
        ) {
            "Deposit cannot be negative."
        }

        require(
            app.propertyPrice.isFinite() &&
                    app.propertyPrice > 0.0
        ) {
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

        require(
            app.propertyFloorAreaSqM.isFinite() &&
                    app.propertyFloorAreaSqM > 0.0
        ) {
            "Please enter a valid property floor area."
        }

        require(app.propertyBedrooms > 0) {
            "Please enter the number of bedrooms."
        }

        require(aprPercent.isFinite() && aprPercent in 0.0..100.0) {
            "APR must be between 0% and 100%."
        }

        require(loanType.isNotBlank()) {
            "Loan type is required."
        }

        val applicationId = app.id.ifBlank {
            UUID.randomUUID().toString()
        }

        val applicationRef = db.collection(USERS_COLLECTION)
            .document(uid)
            .collection(APPLICATIONS_COLLECTION)
            .document(applicationId)

        val now = System.currentTimeMillis()

        db.runTransaction { transaction ->

            val existingSnapshot = transaction.get(applicationRef)

            if (existingSnapshot.exists()) {
                val existingStatus =
                    existingSnapshot.getString("status") ?: "DRAFT"

                require(existingStatus == "DRAFT") {
                    "This application is no longer a draft and cannot be overwritten."
                }
            }

            val originalCreatedAt =
                existingSnapshot.getLong("createdAtEpochMs")
                    ?: app.createdAtEpochMs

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
                "createdAtEpochMs" to originalCreatedAt,
                "updatedAtEpochMs" to now,
                "propertyFloorAreaSqM" to app.propertyFloorAreaSqM,
                "propertyBedrooms" to app.propertyBedrooms,
                "propertyType" to app.propertyType.trim(),
                "berRating" to app.berRating.trim()
            )

            transaction.set(applicationRef, applicationData)

            true
        }.await()

        return applicationId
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
            Regex("""\d{4}-\d{2}-\d{2}""").matches(dateOfBirth)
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

        // Refresh the token to obtain the updated borrower role.
        getFirebaseIdToken(forceRefresh = true)
    }


    // ---------------------------------------------------------
    // SUBMIT EXISTING DRAFT TO AL-CORE
    // ---------------------------------------------------------

    suspend fun submitLoanApplication(
        applicationId: String
    ): String {

        val uid = currentUid()
            ?: error("Please sign in first.")

        require(applicationId.isNotBlank()) {
            "Application ID is required."
        }

        val draftRef = db.collection(USERS_COLLECTION)
            .document(uid)
            .collection(APPLICATIONS_COLLECTION)
            .document(applicationId)

        /*
         * Allocate and persist one stable loan ID.
         *
         * DRAFT -> SUBMITTING
         *
         * If the app closes or the network fails, a retry uses
         * the same submissionLoanId rather than creating a new one.
         */

        val submissionData = db.runTransaction { transaction ->

            val snapshot = transaction.get(draftRef)

            require(snapshot.exists()) {
                "This application could not be found."
            }

            val draft = snapshot.data
                ?: error("Unable to read your application.")

            require(draft["ownerUid"] == uid) {
                "You are not authorised to submit this application."
            }

            val currentStatus =
                draft["status"] as? String ?: "DRAFT"

            if (currentStatus == "SUBMITTED") {
                val existingLoanId = draft["loanId"] as? String
                    ?: error("Submitted application is missing its loan ID.")

                return@runTransaction mapOf(
                    "status" to "SUBMITTED",
                    "loanId" to existingLoanId
                )
            }

            require(
                currentStatus == "DRAFT" ||
                        currentStatus == "SUBMITTING"
            ) {
                "This application cannot currently be submitted."
            }

            val loanId = draft["submissionLoanId"] as? String
                ?: UUID.randomUUID().toString()

            transaction.update(
                draftRef,
                mapOf(
                    "status" to "SUBMITTING",
                    "submissionLoanId" to loanId,
                    "updatedAtEpochMs" to System.currentTimeMillis()
                )
            )

            draft + mapOf(
                "status" to "SUBMITTING",
                "submissionLoanId" to loanId
            )

        }.await()

        // Already submitted: return its existing AL-Core loan ID.
        if (submissionData["status"] == "SUBMITTED") {
            return submissionData["loanId"] as String
        }

        val loanId = submissionData["submissionLoanId"] as? String
            ?: error("Unable to generate a loan ID.")

        val propertyPrice =
            (submissionData["propertyPrice"] as? Number)?.toDouble()
                ?: error("Property price is missing.")

        val deposit =
            (submissionData["deposit"] as? Number)?.toDouble()
                ?: error("Deposit is missing.")

        val termYears =
            (submissionData["requestedTermYears"] as? Number)?.toInt()
                ?: error("Mortgage term is missing.")

        val aprPercent =
            (submissionData["aprPercent"] as? Number)?.toDouble()
                ?: 4.0

        require(
            propertyPrice.isFinite() &&
                    deposit.isFinite() &&
                    propertyPrice > deposit &&
                    deposit >= 0.0
        ) {
            "Please check your property price and deposit."
        }

        require(termYears in 1..50) {
            "Mortgage term must be between 1 and 50 years."
        }

        require(aprPercent.isFinite() && aprPercent in 0.0..100.0) {
            "Invalid APR."
        }

        val loanType = when (
            (submissionData["loanType"] as? String)
                ?.uppercase() ?: DEFAULT_LOAN_TYPE
        ) {
            "MORTGAGE" -> "Mortgage"
            "HELOC" -> "HELOC"
            else -> error("Unsupported loan type.")
        }

        // Convert the loan principal to cents.
        val principalCents = BigDecimal.valueOf(propertyPrice)
            .subtract(BigDecimal.valueOf(deposit))
            .setScale(2, RoundingMode.HALF_UP)
            .movePointRight(2)
            .toBigIntegerExact()
            .toString()

        // Convert APR percentage into basis points.
        val aprBps = BigDecimal.valueOf(aprPercent)
            .movePointRight(2)
            .intValueExact()

        val requestBody = JSONObject().apply {
            put("loanId", loanId)
            put("borrowerUid", uid)
            put("loanType", loanType)
            put("principalAmount", principalCents)
            put("aprBps", aprBps)
            put("termMonths", termYears * 12)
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
                    "Could not submit your application."
                )
            )
        }

        val returnedLoanId = response.optString("loanId")

        require(returnedLoanId == loanId) {
            "The server returned an unexpected loan ID."
        }

        // Backend has confirmed the loan. Update the same document.
        val submittedAt = System.currentTimeMillis()

        draftRef.update(
            mapOf(
                "status" to "SUBMITTED",
                "loanId" to returnedLoanId,
                "submittedAtEpochMs" to submittedAt,
                "updatedAtEpochMs" to submittedAt
            )
        ).await()

        return returnedLoanId
    }

    // ---------------------------------------------------------
    // RETRIEVE ALL APPLICATIONS FOR THE SIGNED-IN USER
    // ---------------------------------------------------------

    suspend fun getApplications(): List<Map<String, Any>> {

        val uid = currentUid()
            ?: error("Please sign in first.")

        val snapshot = db.collection(USERS_COLLECTION)
            .document(uid)
            .collection(APPLICATIONS_COLLECTION)
            .get()
            .await()

        return snapshot.documents
            .mapNotNull { document ->

                val data = document.data
                    ?: return@mapNotNull null

                // Always include the actual Firestore document ID.
                // This is the ID required for editing and payments.
                data.toMutableMap().apply {
                    put("id", document.id)
                }.toMap()
            }
            .sortedByDescending { application ->

                (application["updatedAtEpochMs"] as? Number)
                    ?.toLong() ?: 0L
            }
    }

    // ---------------------------------------------------------
    // RETRIEVE ONE APPLICATION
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

        if (!document.exists()) {
            return null
        }

        val data = document.data
            ?: return null

        return data.toMutableMap().apply {
            put("id", document.id)
        }.toMap()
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

        val applicationRef = db.collection(USERS_COLLECTION)
            .document(uid)
            .collection(APPLICATIONS_COLLECTION)
            .document(applicationId)

        applicationRef.update(
            mapOf(
                "status" to status.trim(),
                "updatedAtEpochMs" to System.currentTimeMillis()
            )
        ).await()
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

        val token = getFirebaseIdToken()

        val requestBody = JSONObject().apply {
            put("applicationId", applicationId)
            put("paymentType", paymentType)
        }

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
