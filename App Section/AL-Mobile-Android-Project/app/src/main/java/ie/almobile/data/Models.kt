
package ie.almobile.data

data class LoanApplication(
    val id: String = "",
    val status: String = "DRAFT",

    // Financial details
    val annualGrossIncome: Double = 0.0,
    val annualDebtPayments: Double = 0.0,
    val deposit: Double = 0.0,
    val requestedTermYears: Int = 30,
    val propertyPrice: Double = 0.0,

    // Property details
    val propertyCounty: String = "",
    val propertyFloorAreaSqM: Double = 0.0,
    val propertyBedrooms: Int = 0,
    val propertyType: String = "",
    val berRating: String = "",

    // Indicative APR shown when the draft was created.
    // The backend must determine the actual lending APR.
    val aprPercent: Double = 4.0,

    val createdAtEpochMs: Long = System.currentTimeMillis()
)

data class AffordabilityInput(
    val annualGrossIncome: Double,
    val annualDebtPayments: Double,
    val deposit: Double,
    val requestedTermYears: Int,
    val estimatedPropertyPrice: Double,
    val aprPercent: Double = 4.0
)

data class AffordabilityResult(
    val estimatedLoanAmount: Double,
    val ltvPercent: Double,
    val dtiPercent: Double,
    val estimatedMonthlyIncome: Double,
    val estimatedMonthlyRepayment: Double,
    val notes: List<String>
)

data class PropertyInput(
    val county: String,
    val floorAreaSqM: Double,
    val bedrooms: Int,
    val propertyType: String,
    val berRating: String
)

data class ValuationResult(
    val estimatedValue: Double,
    val currency: String = "EUR",
    val confidence: Double? = null,
    val modelVersion: String? = null,
    val disclaimer: String =
        "Indicative estimate only; not a formal valuation."
)

data class ChatMessage(
    val id: String = "",
    val senderUid: String = "",
    val body: String = "",
    val sentAtEpochMs: Long = System.currentTimeMillis()
)

data class SupportRequest(
    val category: String,
    val message: String
)

data class ReviewInput(
    val rating: Int,
    val review: String
)
