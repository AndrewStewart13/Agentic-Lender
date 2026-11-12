package ie.almobile.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await

class FirebaseRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance()
) {
    suspend fun register(email: String, password: String) {
        require(email.isNotBlank() && password.length >= 10) { "Use a valid email and a password of at least 10 characters." }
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

    suspend fun saveApplication(app: LoanApplication): String {
        val uid = currentUid() ?: error("Please sign in first.")
        val ref = db.collection("users").document(uid).collection("applications").document()
        val data = mapOf(
            "id" to ref.id, "ownerUid" to uid, "status" to app.status,
            "annualGrossIncome" to app.annualGrossIncome,
            "annualDebtPayments" to app.annualDebtPayments,
            "deposit" to app.deposit, "requestedTermYears" to app.requestedTermYears,
            "propertyCounty" to app.propertyCounty, "propertyPrice" to app.propertyPrice,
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
        db.collection("supportRequests").add(mapOf(
            "ownerUid" to uid, "category" to request.category,
            "message" to request.message.take(4000), "createdAtEpochMs" to System.currentTimeMillis(),
            "status" to "OPEN"
        )).await()
    }

    suspend fun submitReview(review: ReviewInput) {
        val uid = currentUid() ?: error("Please sign in first.")
        require(review.rating in 1..5)
        db.collection("reviews").add(mapOf(
            "ownerUid" to uid, "rating" to review.rating,
            "review" to review.review.take(1000), "createdAtEpochMs" to System.currentTimeMillis()
        )).await()
    }

    suspend fun sendMessage(applicationId: String, body: String) {
        val uid = currentUid() ?: error("Please sign in first.")
        require(body.isNotBlank() && body.length <= 2000)
        db.collection("messages").document(applicationId).collection("items").add(mapOf(
            "senderUid" to uid, "body" to body.trim(),
            "sentAtEpochMs" to System.currentTimeMillis()
        )).await()
    }
}
