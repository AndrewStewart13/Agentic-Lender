package ie.almobile.domain

import ie.almobile.data.AffordabilityInput
import ie.almobile.data.AffordabilityResult
import kotlin.math.max

/**
 * Transparent indicative calculations, not a lending decision.
 * DTI here means annual debt payments / annual gross income.
 * Actual lender policies and regulatory definitions may differ.
 */
object AffordabilityCalculator {
    fun calculate(input: AffordabilityInput): AffordabilityResult {
        require(input.annualGrossIncome > 0) { "Annual gross income must be greater than zero." }
        require(input.annualDebtPayments >= 0 && input.deposit >= 0 && input.estimatedPropertyPrice >= 0)
        require(input.requestedTermYears in 1..40)
        val loan = max(0.0, input.estimatedPropertyPrice - input.deposit)
        val ltv = if (input.estimatedPropertyPrice > 0) loan / input.estimatedPropertyPrice * 100 else 0.0
        val dti = input.annualDebtPayments / input.annualGrossIncome * 100
        val notes = buildList {
            if (ltv > 90) add("High LTV: lender deposit requirements may apply.")
            if (dti > 35) add("Debt commitments are a substantial share of gross income.")
            add("This estimate excludes interest-rate stress tests, taxes, fees and lender-specific criteria.")
        }
        return AffordabilityResult(
            estimatedLoanAmount = loan,
            ltvPercent = ltv,
            dtiPercent = dti,
            estimatedMonthlyIncome = input.annualGrossIncome / 12.0,
            notes = notes
        )
    }
}
