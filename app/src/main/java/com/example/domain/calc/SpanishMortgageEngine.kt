package com.example.domain.calc

import com.example.data.model.MortgageRateType
import com.example.data.model.MortgageScenario
import com.example.data.model.PropertyCondition
import com.example.data.model.SpanishRegion
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

enum class AffordabilityStatus(val label: String) {
    COMFORTABLE("Comfortable (≤30%)"),
    CAUTION("Manageable (30–35%)"),
    STRETCHED("Stretched (>35%)"),
    UNKNOWN("Add income"),
}

data class SpanishPurchaseCosts(
    val taxLabel: String,
    val taxRatePct: Double,
    val transferTaxEur: Double,
    val ajdTaxEur: Double,
    val notaryEur: Double,
    val registryEur: Double,
    val gestoriaEur: Double,
    val valuationEur: Double,
) {
    val totalTaxesEur: Double get() = transferTaxEur + ajdTaxEur
    val totalFeesEur: Double get() = notaryEur + registryEur + gestoriaEur + valuationEur
    val totalExpensesEur: Double get() = totalTaxesEur + totalFeesEur
}

data class YearlyAmortizationPoint(
    val year: Int,
    val principalPaidCumEur: Double,
    val interestPaidCumEur: Double,
    val remainingBalanceEur: Double,
)

data class MortgageCalculationResult(
    val loanPrincipalEur: Double,
    val ltvPct: Double,
    val monthlyPaymentEur: Double,
    val totalPaidOverTermEur: Double,
    val totalInterestEur: Double,
    val purchaseCosts: SpanishPurchaseCosts,
    val totalCashNeededEur: Double,
    val totalPropertyCostEur: Double,
    val debtToIncomePct: Double,
    val affordabilityStatus: AffordabilityStatus,
    val maxAffordablePriceEur: Double,
    val exceedsStandardLtv: Boolean,
    val yearlySchedule: List<YearlyAmortizationPoint>,
)

/**
 * Pure Kotlin financial engine implementing the French amortization system (sistema francés),
 * Spanish autonomous community purchase tax estimates (ITP / IVA / IGIC / AJD), notary/registry/
 * gestoría/tasación fees, and Banco de España 35% effort-rate affordability guidance.
 */
object SpanishMortgageEngine {

    private const val MAX_RECOMMENDED_DTI = 0.35
    private const val COMFORTABLE_DTI = 0.30
    private const val STANDARD_SPANISH_LTV_LIMIT = 80.0
    private const val DEFAULT_VALUATION_EUR = 350.0
    private const val DEFAULT_GESTORIA_EUR = 380.0

    fun calculateMonthlyPayment(
        principalEur: Double,
        annualInterestPct: Double,
        durationYears: Int,
    ): Double {
        if (principalEur <= 0.0 || durationYears <= 0) return 0.0
        val months = durationYears * 12
        val monthlyRate = (annualInterestPct / 100.0) / 12.0
        if (monthlyRate <= 0.0) return principalEur / months
        val factor = (1.0 + monthlyRate).pow(months)
        return principalEur * (monthlyRate * factor) / (factor - 1.0)
    }

    fun calculateMaxPrincipalFromPayment(
        maxMonthlyPaymentEur: Double,
        annualInterestPct: Double,
        durationYears: Int,
    ): Double {
        if (maxMonthlyPaymentEur <= 0.0 || durationYears <= 0) return 0.0
        val months = durationYears * 12
        val monthlyRate = (annualInterestPct / 100.0) / 12.0
        if (monthlyRate <= 0.0) return maxMonthlyPaymentEur * months
        val factor = (1.0 + monthlyRate).pow(months)
        return maxMonthlyPaymentEur * (factor - 1.0) / (monthlyRate * factor)
    }

    fun estimatePurchaseCosts(
        propertyPriceEur: Double,
        region: SpanishRegion,
        condition: PropertyCondition,
        youngBuyerDiscount: Boolean,
    ): SpanishPurchaseCosts {
        val safePrice = max(0.0, propertyPriceEur)

        // Indicative Spanish notary & registry fee tiers (aranceles aproximados)
        val notaryEur = (450.0 + safePrice * 0.0022).coerceIn(550.0, 1850.0)
        val registryEur = (260.0 + safePrice * 0.0014).coerceIn(320.0, 1150.0)

        return when (condition) {
            PropertyCondition.RESALE -> {
                val itpRate = if (youngBuyerDiscount) region.itpYoungReducedPct else region.itpStandardPct
                val label = buildString {
                    append(if (region == SpanishRegion.CANARIAS) "ITP" else "ITP")
                    if (youngBuyerDiscount) append(" (young buyer est.)")
                }
                SpanishPurchaseCosts(
                    taxLabel = label,
                    taxRatePct = itpRate,
                    transferTaxEur = safePrice * (itpRate / 100.0),
                    ajdTaxEur = 0.0,
                    notaryEur = round2(notaryEur),
                    registryEur = round2(registryEur),
                    gestoriaEur = DEFAULT_GESTORIA_EUR,
                    valuationEur = DEFAULT_VALUATION_EUR,
                )
            }
            PropertyCondition.NEW_BUILD -> {
                val vatName = if (region == SpanishRegion.CANARIAS) "IGIC" else "IVA"
                val vatEur = safePrice * (region.newBuildVatPct / 100.0)
                val ajdEur = safePrice * (region.ajdPct / 100.0)
                SpanishPurchaseCosts(
                    taxLabel = "$vatName + AJD",
                    taxRatePct = region.newBuildVatPct + region.ajdPct,
                    transferTaxEur = round2(vatEur),
                    ajdTaxEur = round2(ajdEur),
                    notaryEur = round2(notaryEur),
                    registryEur = round2(registryEur),
                    gestoriaEur = DEFAULT_GESTORIA_EUR,
                    valuationEur = DEFAULT_VALUATION_EUR,
                )
            }
        }
    }

    fun calculate(
        propertyPriceEur: Double,
        downPaymentEur: Double,
        annualInterestPct: Double,
        durationYears: Int,
        region: SpanishRegion,
        condition: PropertyCondition,
        monthlyIncomeEur: Double,
        existingDebtEur: Double,
        youngBuyerDiscount: Boolean = false,
    ): MortgageCalculationResult {
        val safePrice = max(0.0, propertyPriceEur)
        val safeDownPayment = downPaymentEur.coerceIn(0.0, safePrice)
        val safeRate = annualInterestPct.coerceIn(0.0, 20.0)
        val safeYears = durationYears.coerceIn(1, 40)
        val safeIncome = max(0.0, monthlyIncomeEur)
        val safeDebt = max(0.0, existingDebtEur)

        val loanPrincipal = max(0.0, safePrice - safeDownPayment)
        val ltvPct = if (safePrice > 0.0) (loanPrincipal / safePrice) * 100.0 else 0.0
        val monthlyPayment = calculateMonthlyPayment(loanPrincipal, safeRate, safeYears)
        val totalMonths = safeYears * 12
        val totalPaidOverTerm = monthlyPayment * totalMonths
        val totalInterest = max(0.0, totalPaidOverTerm - loanPrincipal)

        val costs = estimatePurchaseCosts(safePrice, region, condition, youngBuyerDiscount)
        val totalCashNeeded = safeDownPayment + costs.totalExpensesEur
        val totalPropertyCost = safePrice + costs.totalExpensesEur + totalInterest

        val dtiRatio = if (safeIncome > 0.0) (monthlyPayment + safeDebt) / safeIncome else 0.0
        val dtiPct = dtiRatio * 100.0
        val affordabilityStatus = when {
            safeIncome <= 0.0 -> AffordabilityStatus.UNKNOWN
            dtiRatio <= COMFORTABLE_DTI -> AffordabilityStatus.COMFORTABLE
            dtiRatio <= MAX_RECOMMENDED_DTI -> AffordabilityStatus.CAUTION
            else -> AffordabilityStatus.STRETCHED
        }

        val maxMortgagePayment = max(0.0, safeIncome * MAX_RECOMMENDED_DTI - safeDebt)
        val maxLoanPrincipal = calculateMaxPrincipalFromPayment(maxMortgagePayment, safeRate, safeYears)
        val maxAffordablePrice = max(0.0, maxLoanPrincipal + safeDownPayment)

        val schedule = buildYearlySchedule(loanPrincipal, safeRate, safeYears, monthlyPayment)

        return MortgageCalculationResult(
            loanPrincipalEur = round2(loanPrincipal),
            ltvPct = round2(ltvPct),
            monthlyPaymentEur = round2(monthlyPayment),
            totalPaidOverTermEur = round2(totalPaidOverTerm),
            totalInterestEur = round2(totalInterest),
            purchaseCosts = costs,
            totalCashNeededEur = round2(totalCashNeeded),
            totalPropertyCostEur = round2(totalPropertyCost),
            debtToIncomePct = round2(dtiPct),
            affordabilityStatus = affordabilityStatus,
            maxAffordablePriceEur = round2(maxAffordablePrice),
            exceedsStandardLtv = ltvPct > STANDARD_SPANISH_LTV_LIMIT + 0.01,
            yearlySchedule = schedule,
        )
    }

    fun calculate(scenario: MortgageScenario): MortgageCalculationResult = calculate(
        propertyPriceEur = scenario.propertyPriceEur,
        downPaymentEur = scenario.downPaymentEur,
        annualInterestPct = scenario.annualInterestPct,
        durationYears = scenario.durationYears.toInt(),
        region = scenario.regionEnum(),
        condition = scenario.conditionEnum(),
        monthlyIncomeEur = scenario.monthlyIncomeEur,
        existingDebtEur = scenario.existingDebtEur,
        youngBuyerDiscount = scenario.youngBuyerDiscount,
    )

    private fun buildYearlySchedule(
        principalEur: Double,
        annualInterestPct: Double,
        durationYears: Int,
        monthlyPayment: Double,
    ): List<YearlyAmortizationPoint> {
        if (principalEur <= 0.0 || durationYears <= 0) return emptyList()
        val monthlyRate = (annualInterestPct / 100.0) / 12.0
        var remaining = principalEur
        var cumPrincipal = 0.0
        var cumInterest = 0.0
        val points = mutableListOf<YearlyAmortizationPoint>()

        for (year in 1..durationYears) {
            for (month in 1..12) {
                if (remaining <= 0.01) break
                val interest = remaining * monthlyRate
                val principalPortion = min(remaining, max(0.0, monthlyPayment - interest))
                remaining = max(0.0, remaining - principalPortion)
                cumPrincipal += principalPortion
                cumInterest += interest
            }
            points.add(
                YearlyAmortizationPoint(
                    year = year,
                    principalPaidCumEur = round2(cumPrincipal),
                    interestPaidCumEur = round2(cumInterest),
                    remainingBalanceEur = round2(remaining),
                )
            )
        }
        return points
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
