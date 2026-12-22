package com.example.domain.calc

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
    val taxRatePct: Double, // effective combined tax rate on property price
    val transferTaxEur: Double, // ITP, IVA, IGIC, or IPSI
    val ajdTaxEur: Double,
    val ajdEffectiveRatePct: Double = 0.0,
    val notaryEur: Double,
    val registryEur: Double,
    val gestoriaEur: Double,
    val valuationEur: Double,
    val appliedReducedRate: Boolean = false,
    val isProgressiveBracket: Boolean = false,
    val isTotalBaseJump: Boolean = false,
    val verificationStatus: TaxVerificationStatus = TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
    val sourceName: String = "",
    val effectivePeriod: String = "",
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

data class LtvSavingsRequirement(
    val financedPct: Double, // e.g. 80.0, 90.0, 0.0 (cash)
    val loanAmountEur: Double,
    val downPaymentEur: Double,
    val purchaseExpensesEur: Double,
    val totalOwnCashNeededEur: Double,
    val savingsGapEur: Double, // positive = extra cash needed, 0 = covered
    val savingsSurplusEur: Double, // remaining cash if covered
)

data class MortgageAffordabilityBreakdown(
    val availableSavingsEur: Double,
    val maxLtvAssumptionPct: Double,
    val maxLoanFromIncomeEur: Double,
    val maxAffordablePriceEur: Double,
    val purchaseExpensesAtMaxPriceEur: Double,
    val downPaymentAfterExpensesEur: Double,
    val financedAmountAtMaxPriceEur: Double,
    val ltvAtMaxPricePct: Double,
    val bindingConstraint: AffordabilityConstraint,
)

enum class AffordabilityConstraint {
    NONE,
    INSUFFICIENT_SAVINGS,
    INCOME_DTI_LIMIT,
    LTV_PRUDENTIAL_LIMIT,
}

data class MortgageCalculationResult(
    val propertyPriceEur: Double,
    val desiredDownPaymentEur: Double,
    val availableSavingsEur: Double,
    val maxLtvAssumptionPct: Double,
    val loanPrincipalEur: Double,
    val ltvPct: Double,
    val monthlyPaymentEur: Double,
    val totalPaidOverTermEur: Double,
    val totalInterestEur: Double,
    val purchaseCosts: SpanishPurchaseCosts,
    val totalCashNeededEur: Double, // desiredDownPayment + taxes + fees
    val remainingSavingsAfterPurchaseEur: Double, // availableSavings - totalCashNeeded (negative if shortfall)
    val hasSufficientSavings: Boolean,
    val totalPropertyCostEur: Double,
    val debtToIncomePct: Double,
    val affordabilityStatus: AffordabilityStatus,
    val maxAffordablePriceEur: Double,
    val maxLoanFromIncomeEur: Double,
    val affordabilityBreakdown: MortgageAffordabilityBreakdown,
    val exceedsStandardLtv: Boolean,
    val reqAtStandardLtv: LtvSavingsRequirement,
    val reqAtHighLtv: LtvSavingsRequirement,
    val reqAtCashPurchase: LtvSavingsRequirement,
    val yearlySchedule: List<YearlyAmortizationPoint>,
)

/**
 * Pure Kotlin financial engine implementing the French amortization system (sistema francés),
 * date-aware Spanish autonomous community purchase tax estimates using [SpanishTaxRules],
 * notary/registry/gestoría/tasación fees, and 3-constraint affordability:
 * 1) Banco de España 35% effort rate (net monthly income minus existing debt).
 * 2) Total available savings covering down payment + taxes + purchase fees.
 * 3) Configurable prudential LTV cap (default 80%, NOT a bank approval guarantee).
 */
object SpanishMortgageEngine {

    const val DEFAULT_MAX_LTV_PCT = 80.0
    const val HIGH_LTV_COMPARISON_PCT = 90.0
    private const val MAX_RECOMMENDED_DTI = 0.35
    private const val COMFORTABLE_DTI = 0.30
    private const val DEFAULT_VALUATION_EUR = 350.0
    private const val DEFAULT_GESTORIA_EUR = 380.0
    private const val MAX_SEARCH_PRICE_EUR = 20_000_000.0

    fun calculateMonthlyPayment(
        principalEur: Double,
        annualInterestPct: Double,
        durationYears: Int,
    ): Double {
        if (!principalEur.isFinite() || principalEur <= 0.0 || durationYears <= 0) return 0.0
        val months = durationYears * 12
        val monthlyRate = (annualInterestPct.coerceAtLeast(0.0) / 100.0) / 12.0
        if (monthlyRate <= 0.0) return principalEur / months
        val factor = (1.0 + monthlyRate).pow(months)
        if (!factor.isFinite() || factor <= 1.0) return 0.0
        return principalEur * (monthlyRate * factor) / (factor - 1.0)
    }

    fun calculateMaxPrincipalFromPayment(
        maxMonthlyPaymentEur: Double,
        annualInterestPct: Double,
        durationYears: Int,
    ): Double {
        if (!maxMonthlyPaymentEur.isFinite() || maxMonthlyPaymentEur <= 0.0 || durationYears <= 0) return 0.0
        val months = durationYears * 12
        val monthlyRate = (annualInterestPct.coerceAtLeast(0.0) / 100.0) / 12.0
        if (monthlyRate <= 0.0) return maxMonthlyPaymentEur * months
        val factor = (1.0 + monthlyRate).pow(months)
        if (!factor.isFinite() || factor <= 1.0) return 0.0
        return maxMonthlyPaymentEur * (factor - 1.0) / (monthlyRate * factor)
    }

    /**
     * Estimates Spanish property purchase taxes and fees.
     *
     * IMPORTANT: Reduced rates are NEVER applied automatically unless BOTH
     * [youngBuyerDiscount] AND [eligibilityConfirmed] are true AND the region defines
     * an eligible reduced rate rule (and price respects any `maxPriceEur` cap).
     */
    fun estimatePurchaseCosts(
        propertyPriceEur: Double,
        region: SpanishRegion,
        condition: PropertyCondition,
        youngBuyerDiscount: Boolean,
        eligibilityConfirmed: Boolean = youngBuyerDiscount,
        primaryResidenceAjdConfirmed: Boolean = false,
        evaluationDateIso: String = SpanishTaxRules.DEFAULT_EVALUATION_DATE_ISO,
    ): SpanishPurchaseCosts {
        val safePrice = if (propertyPriceEur.isFinite()) max(0.0, propertyPriceEur) else 0.0
        val rule = SpanishTaxRules.ruleFor(region, evaluationDateIso)

        // Indicative Spanish notary & registry fee tiers (aranceles aproximados, buyer purchase deed)
        val notaryEur = (450.0 + safePrice * 0.0022).coerceIn(550.0, 1850.0)
        val registryEur = (260.0 + safePrice * 0.0014).coerceIn(320.0, 1150.0)

        return when (condition) {
            PropertyCondition.RESALE -> {
                val reducedRule = rule.reducedResaleRule
                val canApplyReduced = youngBuyerDiscount &&
                    eligibilityConfirmed &&
                    reducedRule != null &&
                    (reducedRule.marginalCapOnly || reducedRule.maxPriceEur == null || safePrice <= reducedRule.maxPriceEur)

                val rawTaxEur = if (canApplyReduced) {
                    if (reducedRule.marginalCapOnly && reducedRule.maxPriceEur != null) {
                        val capped = min(safePrice, reducedRule.maxPriceEur)
                        val excess = max(0.0, safePrice - reducedRule.maxPriceEur)
                        val quotaDiscountPct = SpanishTaxRules.resaleQuotaDiscountPct(region)
                        val cappedTax = capped * (reducedRule.ratePct / 100.0)
                        val excessTax = excess * ((rule.generalItpBrackets.lastOrNull()?.ratePct ?: rule.baseItpPct) / 100.0)
                        (cappedTax + excessTax) * (1.0 - quotaDiscountPct / 100.0)
                    } else {
                        safePrice * (reducedRule.ratePct / 100.0)
                    }
                } else {
                    val baseTax = SpanishTaxRules.computeItpTax(safePrice, rule)
                    val quotaDiscountPct = SpanishTaxRules.resaleQuotaDiscountPct(region)
                    baseTax * (1.0 - quotaDiscountPct / 100.0)
                }

                val transferTaxEur = round2(rawTaxEur)
                val effectiveRatePct = if (safePrice > 0.0) {
                    round2((transferTaxEur / safePrice) * 100.0)
                } else {
                    if (canApplyReduced) reducedRule.ratePct else rule.baseItpPct
                }
                val label = when {
                    canApplyReduced && reducedRule.marginalCapOnly -> "ITP (reduced brackets)"
                    canApplyReduced -> "ITP (reduced est.)"
                    SpanishTaxRules.resaleQuotaDiscountPct(region) > 0.0 -> "ITP (50% bonus)"
                    rule.hasTotalBaseJumpItp -> "ITP (total-base tier)"
                    rule.isProgressiveItp -> "ITP (progressive)"
                    else -> "ITP"
                }
                SpanishPurchaseCosts(
                    taxLabel = label,
                    taxRatePct = effectiveRatePct,
                    transferTaxEur = transferTaxEur,
                    ajdTaxEur = 0.0,
                    ajdEffectiveRatePct = 0.0,
                    notaryEur = round2(notaryEur),
                    registryEur = round2(registryEur),
                    gestoriaEur = DEFAULT_GESTORIA_EUR,
                    valuationEur = DEFAULT_VALUATION_EUR,
                    appliedReducedRate = canApplyReduced,
                    isProgressiveBracket = (!canApplyReduced && rule.isProgressiveItp) || (canApplyReduced && reducedRule.marginalCapOnly),
                    isTotalBaseJump = !canApplyReduced && rule.hasTotalBaseJumpItp,
                    verificationStatus = rule.verificationStatus,
                    sourceName = rule.sourceName,
                    effectivePeriod = rule.effectivePeriod,
                )
            }
            PropertyCondition.NEW_BUILD -> {
                val vatEur = round2(safePrice * (rule.newBuildTaxPct / 100.0))
                val youthAjd = rule.youthNewBuildAjdRule
                val primaryAjd = rule.primaryResidenceAjdRule
                val generalAjdPct = rule.effectiveAjdPctFor(safePrice)

                val (rawAjdEur, appliedReducedAjd) = when {
                    youngBuyerDiscount && eligibilityConfirmed && youthAjd != null &&
                        (youthAjd.marginalCapOnly || youthAjd.maxPriceEur == null || safePrice <= youthAjd.maxPriceEur) -> {
                        computeReducedAjd(safePrice, youthAjd, generalAjdPct, rule.ajdQuotaDiscountPct) to true
                    }
                    primaryResidenceAjdConfirmed && primaryAjd != null &&
                        (primaryAjd.marginalCapOnly || primaryAjd.maxPriceEur == null || safePrice <= primaryAjd.maxPriceEur) -> {
                        computeReducedAjd(safePrice, primaryAjd, generalAjdPct, rule.ajdQuotaDiscountPct) to true
                    }
                    else -> (safePrice * (generalAjdPct / 100.0)) to false
                }

                val ajdEur = round2(rawAjdEur)
                val ajdEffectivePct = if (safePrice > 0.0) round2((ajdEur / safePrice) * 100.0) else round2(generalAjdPct)
                val totalTax = vatEur + ajdEur
                val effectiveCombinedPct = if (safePrice > 0.0) {
                    round2((totalTax / safePrice) * 100.0)
                } else {
                    round2(rule.newBuildTaxPct + ajdEffectivePct)
                }
                val label = when {
                    rule.ajdQuotaDiscountPct > 0.0 -> "${rule.newBuildTaxName} + AJD (50% bonus)"
                    appliedReducedAjd -> "${rule.newBuildTaxName} + AJD (reduced)"
                    else -> "${rule.newBuildTaxName} + AJD"
                }
                SpanishPurchaseCosts(
                    taxLabel = label,
                    taxRatePct = effectiveCombinedPct,
                    transferTaxEur = vatEur,
                    ajdTaxEur = ajdEur,
                    ajdEffectiveRatePct = ajdEffectivePct,
                    notaryEur = round2(notaryEur),
                    registryEur = round2(registryEur),
                    gestoriaEur = DEFAULT_GESTORIA_EUR,
                    valuationEur = DEFAULT_VALUATION_EUR,
                    appliedReducedRate = appliedReducedAjd,
                    isProgressiveBracket = false,
                    isTotalBaseJump = false,
                    verificationStatus = rule.verificationStatus,
                    sourceName = rule.sourceName,
                    effectivePeriod = rule.effectivePeriod,
                )
            }
        }
    }

    private fun computeReducedAjd(
        safePrice: Double,
        reduced: ReducedAjdRule,
        generalAjdPct: Double,
        quotaDiscountPct: Double,
    ): Double {
        val raw = if (reduced.marginalCapOnly && reduced.maxPriceEur != null) {
            val capped = min(safePrice, reduced.maxPriceEur)
            val excess = max(0.0, safePrice - reduced.maxPriceEur)
            capped * (reduced.ratePct / 100.0) + excess * (generalAjdPct / 100.0)
        } else {
            safePrice * (reduced.ratePct / 100.0)
        }
        return raw * (1.0 - quotaDiscountPct / 100.0)
    }

    /**
     * Solves for the maximum affordable property price `P` satisfying ALL THREE constraints simultaneously:
     * 1) `purchaseExpenses(P) <= availableSavingsEur` (cash covers taxes + fees + non-negative down payment)
     * 2) `loanRequired = max(0, P - (availableSavingsEur - purchaseExpenses(P))) <= maxLoanFromIncomeEur`
     *    where `maxLoanFromIncomeEur` enforces `(monthlyPayment + existingDebtEur) <= monthlyIncomeEur * 35%`.
     * 3) `loanRequired <= P * (maxLtvPct / 100.0)` (configurable prudential LTV cap, default 80%).
     */
    fun calculateMaxAffordablePrice(
        availableSavingsEur: Double,
        monthlyIncomeEur: Double,
        existingDebtEur: Double,
        annualInterestPct: Double,
        durationYears: Int,
        region: SpanishRegion,
        condition: PropertyCondition,
        youngBuyerDiscount: Boolean = false,
        eligibilityConfirmed: Boolean = false,
        primaryResidenceAjdConfirmed: Boolean = false,
        maxLtvPct: Double = DEFAULT_MAX_LTV_PCT,
        evaluationDateIso: String = SpanishTaxRules.DEFAULT_EVALUATION_DATE_ISO,
    ): MortgageAffordabilityBreakdown {
        val safeSavings = if (availableSavingsEur.isFinite()) max(0.0, availableSavingsEur) else 0.0
        val safeIncome = if (monthlyIncomeEur.isFinite()) max(0.0, monthlyIncomeEur) else 0.0
        val safeDebt = if (existingDebtEur.isFinite()) max(0.0, existingDebtEur) else 0.0
        val safeRate = if (annualInterestPct.isFinite()) annualInterestPct.coerceIn(0.0, 20.0) else 0.0
        val safeYears = durationYears.coerceIn(1, 40)
        val safeMaxLtv = if (maxLtvPct.isFinite()) maxLtvPct.coerceIn(0.0, 100.0) else DEFAULT_MAX_LTV_PCT

        val maxMortgagePayment = max(0.0, safeIncome * MAX_RECOMMENDED_DTI - safeDebt)
        val maxLoan = calculateMaxPrincipalFromPayment(maxMortgagePayment, safeRate, safeYears)

        if (safeSavings <= 0.0) {
            return MortgageAffordabilityBreakdown(
                availableSavingsEur = 0.0,
                maxLtvAssumptionPct = safeMaxLtv,
                maxLoanFromIncomeEur = round2(maxLoan),
                maxAffordablePriceEur = 0.0,
                purchaseExpensesAtMaxPriceEur = 0.0,
                downPaymentAfterExpensesEur = 0.0,
                financedAmountAtMaxPriceEur = 0.0,
                ltvAtMaxPricePct = 0.0,
                bindingConstraint = AffordabilityConstraint.INSUFFICIENT_SAVINGS,
            )
        }

        val minCostsAtOne = estimatePurchaseCosts(
            propertyPriceEur = 1.0,
            region = region,
            condition = condition,
            youngBuyerDiscount = youngBuyerDiscount,
            eligibilityConfirmed = eligibilityConfirmed,
            primaryResidenceAjdConfirmed = primaryResidenceAjdConfirmed,
            evaluationDateIso = evaluationDateIso,
        ).totalExpensesEur
        if (safeSavings < minCostsAtOne) {
            return MortgageAffordabilityBreakdown(
                availableSavingsEur = round2(safeSavings),
                maxLtvAssumptionPct = safeMaxLtv,
                maxLoanFromIncomeEur = round2(maxLoan),
                maxAffordablePriceEur = 0.0,
                purchaseExpensesAtMaxPriceEur = round2(minCostsAtOne),
                downPaymentAfterExpensesEur = 0.0,
                financedAmountAtMaxPriceEur = 0.0,
                ltvAtMaxPricePct = 0.0,
                bindingConstraint = AffordabilityConstraint.INSUFFICIENT_SAVINGS,
            )
        }

        var low = 0.0
        // Upper bound accounts for both income loan cap and cash purchase capacity
        val ltvUpperBound = if (safeMaxLtv < 100.0) {
            val minDownFraction = (100.0 - safeMaxLtv) / 100.0
            safeSavings / minDownFraction
        } else {
            MAX_SEARCH_PRICE_EUR
        }
        var high = min(MAX_SEARCH_PRICE_EUR, min(maxLoan + safeSavings, ltvUpperBound))

        repeat(64) {
            val mid = (low + high) / 2.0
            val expenses = estimatePurchaseCosts(
                propertyPriceEur = mid,
                region = region,
                condition = condition,
                youngBuyerDiscount = youngBuyerDiscount,
                eligibilityConfirmed = eligibilityConfirmed,
                primaryResidenceAjdConfirmed = primaryResidenceAjdConfirmed,
                evaluationDateIso = evaluationDateIso,
            ).totalExpensesEur
            val downPaymentAvailable = safeSavings - expenses
            val loanRequired = max(0.0, mid - max(0.0, downPaymentAvailable))
            val ltvLoanCap = mid * (safeMaxLtv / 100.0)

            val feasible = downPaymentAvailable >= 0.0 &&
                loanRequired <= maxLoan + 1e-6 &&
                loanRequired <= ltvLoanCap + 1e-6

            if (feasible) {
                low = mid
            } else {
                high = mid
            }
        }

        val finalPrice = round2(low)
        val finalExpenses = if (finalPrice > 0.0) {
            estimatePurchaseCosts(
                propertyPriceEur = finalPrice,
                region = region,
                condition = condition,
                youngBuyerDiscount = youngBuyerDiscount,
                eligibilityConfirmed = eligibilityConfirmed,
                primaryResidenceAjdConfirmed = primaryResidenceAjdConfirmed,
                evaluationDateIso = evaluationDateIso,
            ).totalExpensesEur
        } else {
            0.0
        }
        val finalDownPayment = round2(min(finalPrice, max(0.0, safeSavings - finalExpenses)))
        val finalLoan = round2(max(0.0, finalPrice - finalDownPayment))
        val finalLtvPct = if (finalPrice > 0.0) round2((finalLoan / finalPrice) * 100.0) else 0.0

        val binding = when {
            finalPrice <= 0.0 -> AffordabilityConstraint.INSUFFICIENT_SAVINGS
            finalLoan <= 0.01 -> AffordabilityConstraint.INSUFFICIENT_SAVINGS
            safeMaxLtv < 100.0 && finalLoan >= finalPrice * (safeMaxLtv / 100.0) - 5.0 && maxLoan > finalLoan + 50.0 ->
                AffordabilityConstraint.LTV_PRUDENTIAL_LIMIT
            finalLoan >= maxLoan - 5.0 -> AffordabilityConstraint.INCOME_DTI_LIMIT
            else -> AffordabilityConstraint.INSUFFICIENT_SAVINGS
        }

        return MortgageAffordabilityBreakdown(
            availableSavingsEur = round2(safeSavings),
            maxLtvAssumptionPct = safeMaxLtv,
            maxLoanFromIncomeEur = round2(maxLoan),
            maxAffordablePriceEur = finalPrice,
            purchaseExpensesAtMaxPriceEur = round2(finalExpenses),
            downPaymentAfterExpensesEur = finalDownPayment,
            financedAmountAtMaxPriceEur = finalLoan,
            ltvAtMaxPricePct = finalLtvPct,
            bindingConstraint = binding,
        )
    }

    fun calculateSavingsRequirement(
        propertyPriceEur: Double,
        financedPct: Double,
        purchaseCosts: SpanishPurchaseCosts,
        availableSavingsEur: Double,
    ): LtvSavingsRequirement {
        val safePrice = max(0.0, propertyPriceEur)
        val safeFinanced = financedPct.coerceIn(0.0, 100.0)
        val safeSavings = max(0.0, availableSavingsEur)
        val loanEur = round2(safePrice * (safeFinanced / 100.0))
        val downPaymentEur = round2(max(0.0, safePrice - loanEur))
        val totalNeeded = round2(downPaymentEur + purchaseCosts.totalExpensesEur)
        val diff = round2(safeSavings - totalNeeded)
        return LtvSavingsRequirement(
            financedPct = safeFinanced,
            loanAmountEur = loanEur,
            downPaymentEur = downPaymentEur,
            purchaseExpensesEur = purchaseCosts.totalExpensesEur,
            totalOwnCashNeededEur = totalNeeded,
            savingsGapEur = if (diff < 0.0) round2(-diff) else 0.0,
            savingsSurplusEur = if (diff > 0.0) diff else 0.0,
        )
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
        eligibilityConfirmed: Boolean = false,
        primaryResidenceAjdConfirmed: Boolean = false,
        availableSavingsEur: Double? = null,
        maxLtvPct: Double = DEFAULT_MAX_LTV_PCT,
        evaluationDateIso: String = SpanishTaxRules.DEFAULT_EVALUATION_DATE_ISO,
    ): MortgageCalculationResult {
        val safePrice = if (propertyPriceEur.isFinite()) max(0.0, propertyPriceEur) else 0.0
        val safeDownPayment = if (downPaymentEur.isFinite()) downPaymentEur.coerceIn(0.0, safePrice) else 0.0
        val safeRate = if (annualInterestPct.isFinite()) annualInterestPct.coerceIn(0.0, 20.0) else 0.0
        val safeYears = durationYears.coerceIn(1, 40)
        val safeIncome = if (monthlyIncomeEur.isFinite()) max(0.0, monthlyIncomeEur) else 0.0
        val safeDebt = if (existingDebtEur.isFinite()) max(0.0, existingDebtEur) else 0.0
        val safeMaxLtv = if (maxLtvPct.isFinite()) maxLtvPct.coerceIn(0.0, 100.0) else DEFAULT_MAX_LTV_PCT

        val loanPrincipal = max(0.0, safePrice - safeDownPayment)
        val ltvPct = if (safePrice > 0.0) (loanPrincipal / safePrice) * 100.0 else 0.0
        val monthlyPayment = calculateMonthlyPayment(loanPrincipal, safeRate, safeYears)
        val totalMonths = safeYears * 12
        val totalPaidOverTerm = monthlyPayment * totalMonths
        val totalInterest = max(0.0, totalPaidOverTerm - loanPrincipal)

        val costs = estimatePurchaseCosts(
            propertyPriceEur = safePrice,
            region = region,
            condition = condition,
            youngBuyerDiscount = youngBuyerDiscount,
            eligibilityConfirmed = eligibilityConfirmed,
            primaryResidenceAjdConfirmed = primaryResidenceAjdConfirmed,
            evaluationDateIso = evaluationDateIso,
        )
        val totalCashNeeded = round2(safeDownPayment + costs.totalExpensesEur)
        val totalPropertyCost = round2(safePrice + costs.totalExpensesEur + totalInterest)

        val effectiveAvailableSavings = if (availableSavingsEur != null && availableSavingsEur.isFinite()) {
            max(0.0, availableSavingsEur)
        } else {
            // Backward compatibility when caller didn't supply separate savings:
            // treat total cash needed as implied savings only for standalone scenario calls.
            totalCashNeeded
        }
        val remainingSavings = round2(effectiveAvailableSavings - totalCashNeeded)

        val dtiRatio = if (safeIncome > 0.0) (monthlyPayment + safeDebt) / safeIncome else 0.0
        val dtiPct = dtiRatio * 100.0
        val affordabilityStatus = when {
            safeIncome <= 0.0 -> AffordabilityStatus.UNKNOWN
            dtiRatio <= COMFORTABLE_DTI -> AffordabilityStatus.COMFORTABLE
            dtiRatio <= MAX_RECOMMENDED_DTI -> AffordabilityStatus.CAUTION
            else -> AffordabilityStatus.STRETCHED
        }

        val affordability = calculateMaxAffordablePrice(
            availableSavingsEur = effectiveAvailableSavings,
            monthlyIncomeEur = safeIncome,
            existingDebtEur = safeDebt,
            annualInterestPct = safeRate,
            durationYears = safeYears,
            region = region,
            condition = condition,
            youngBuyerDiscount = youngBuyerDiscount,
            eligibilityConfirmed = eligibilityConfirmed,
            primaryResidenceAjdConfirmed = primaryResidenceAjdConfirmed,
            maxLtvPct = safeMaxLtv,
            evaluationDateIso = evaluationDateIso,
        )

        val reqStandard = calculateSavingsRequirement(
            propertyPriceEur = safePrice,
            financedPct = safeMaxLtv,
            purchaseCosts = costs,
            availableSavingsEur = effectiveAvailableSavings,
        )
        val reqHigh = calculateSavingsRequirement(
            propertyPriceEur = safePrice,
            financedPct = HIGH_LTV_COMPARISON_PCT,
            purchaseCosts = costs,
            availableSavingsEur = effectiveAvailableSavings,
        )
        val reqCash = calculateSavingsRequirement(
            propertyPriceEur = safePrice,
            financedPct = 0.0,
            purchaseCosts = costs,
            availableSavingsEur = effectiveAvailableSavings,
        )

        val schedule = buildYearlySchedule(loanPrincipal, safeRate, safeYears, monthlyPayment)

        return MortgageCalculationResult(
            propertyPriceEur = round2(safePrice),
            desiredDownPaymentEur = round2(safeDownPayment),
            availableSavingsEur = round2(effectiveAvailableSavings),
            maxLtvAssumptionPct = safeMaxLtv,
            loanPrincipalEur = round2(loanPrincipal),
            ltvPct = round2(ltvPct),
            monthlyPaymentEur = round2(monthlyPayment),
            totalPaidOverTermEur = round2(totalPaidOverTerm),
            totalInterestEur = round2(totalInterest),
            purchaseCosts = costs,
            totalCashNeededEur = totalCashNeeded,
            remainingSavingsAfterPurchaseEur = remainingSavings,
            hasSufficientSavings = remainingSavings >= -0.01,
            totalPropertyCostEur = totalPropertyCost,
            debtToIncomePct = round2(dtiPct),
            affordabilityStatus = affordabilityStatus,
            maxAffordablePriceEur = affordability.maxAffordablePriceEur,
            maxLoanFromIncomeEur = affordability.maxLoanFromIncomeEur,
            affordabilityBreakdown = affordability,
            exceedsStandardLtv = ltvPct > safeMaxLtv + 0.01,
            reqAtStandardLtv = reqStandard,
            reqAtHighLtv = reqHigh,
            reqAtCashPurchase = reqCash,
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
        eligibilityConfirmed = scenario.youngBuyerDiscount,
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

    private fun round2(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return (value * 100.0).roundToLong() / 100.0
    }
}
