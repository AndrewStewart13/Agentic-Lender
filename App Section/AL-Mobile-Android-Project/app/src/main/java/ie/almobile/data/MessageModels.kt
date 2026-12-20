package ie.almobile.data

data class SendMessageRequest(
    val message: String
)

data class MessageResponse(
    val success: Boolean,
    val message: String,
    val messageId: String?
)

data class LoanMessage(
    val messageId: String,
    val senderUid: String,
    val senderRole: String,
    val message: String,
    val createdAt: FirestoreTimestamp?
)

data class FirestoreTimestamp(
    val seconds: Long,
    val nanoseconds: Int
)

data class MessagesResponse(
    val success: Boolean,
    val count: Int,
    val messages: List<LoanMessage>
)
