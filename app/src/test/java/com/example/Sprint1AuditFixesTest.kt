package com.example

import com.example.data.ai.AiSendGateResult
import com.example.data.ai.AiUsageEvaluator
import com.example.data.ai.AiUsagePolicy
import com.example.data.model.FinancialTransaction
import com.example.data.model.PlanTier
import com.example.data.model.PropertyCondition
import com.example.data.model.SpanishRegion
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.network.BackendApiFactory
import com.example.domain.calc.IncomeCalculator
import com.example.domain.calc.SpanishMortgageEngine
import com.example.domain.calc.SpanishTaxRules
import com.example.domain.calc.TaxVerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Sprint1AuditFixesTest {

    // --- Task 1: IncomeCalculator ---

    private fun incomeTx(
        id: String,
        amount: Double,
        category: TransactionCategory,
        monthKey: String = "2026-12",
    ) = FinancialTransaction(
        id = id,
        title = id,
        amountEur = amount,
        type = TransactionType.INCOME.name,
        category = category.name,
        monthKey = monthKey,
    )

    @Test
    fun income_baselinePlusSmallAdditional_doesNotOverwriteBaseline() {
        val result = IncomeCalculator.calculateMonthlyIncome(
            baselineMonthlyIncomeEur = 2_500.0,
            monthTransactions = listOf(incomeTx("bonus", 50.0, TransactionCategory.OTHER_INCOME)),
        )
        assertTrue(result.usedBaselineSalary)
        assertEquals(2_500.0, result.effectiveSalaryEur, 0.001)
        assertEquals(50.0, result.additionalIncomeEur, 0.001)
        assertEquals(2_550.0, result.effectiveMonthlyIncomeEur, 0.001)
        assertEquals(30_600.0, result.effectiveAnnualIncomeEur, 0.001)
    }

    @Test
    fun income_zeroAdditional_preservesBaselineAndAnnualConsistency() {
        val result = IncomeCalculator.calculateMonthlyIncome(
            baselineMonthlyIncomeEur = 2_500.0,
            monthTransactions = emptyList(),
        )
        assertTrue(result.usedBaselineSalary)
        assertEquals(2_500.0, result.effectiveMonthlyIncomeEur, 0.001)
        assertEquals(30_000.0, result.effectiveAnnualIncomeEur, 0.001)
        assertEquals(0.0, result.totalLoggedIncomeEur, 0.001)
    }

    @Test
    fun income_multipleAdditionalEntries_stacksOnBaseline() {
        val txs = listOf(
            incomeTx("f1", 400.0, TransactionCategory.FREELANCE),
            incomeTx("r1", 650.0, TransactionCategory.RENTAL_INCOME),
            incomeTx("i1", 125.50, TransactionCategory.INVESTMENTS),
        )
        val result = IncomeCalculator.calculateMonthlyIncome(2_500.0, txs)
        assertEquals(1_175.50, result.additionalIncomeEur, 0.001)
        assertEquals(3_675.50, result.effectiveMonthlyIncomeEur, 0.001)
        assertEquals(3_675.50 * 12.0, result.effectiveAnnualIncomeEur, 0.01)
        assertEquals(3, result.loggedIncomeCount)
    }

    @Test
    fun income_noBaselineUser_usesOnlyLoggedIncome() {
        val txs = listOf(
            incomeTx("f1", 1_200.0, TransactionCategory.FREELANCE),
            incomeTx("o1", 300.0, TransactionCategory.OTHER_INCOME),
        )
        val result = IncomeCalculator.calculateMonthlyIncome(0.0, txs)
        assertFalse(result.usedBaselineSalary)
        assertEquals(0.0, result.effectiveSalaryEur, 0.001)
        assertEquals(1_500.0, result.effectiveMonthlyIncomeEur, 0.001)
        assertEquals(18_000.0, result.effectiveAnnualIncomeEur, 0.001)
    }

    @Test
    fun income_explicitSalaryReplacesBaselineWithoutDoubleCounting() {
        val txs = listOf(
            incomeTx("sal", 2_700.0, TransactionCategory.SALARY),
            incomeTx("side", 200.0, TransactionCategory.FREELANCE),
        )
        val result = IncomeCalculator.calculateMonthlyIncome(2_500.0, txs)
        assertFalse(result.usedBaselineSalary)
        assertEquals(2_700.0, result.effectiveSalaryEur, 0.001)
        assertEquals(2_900.0, result.effectiveMonthlyIncomeEur, 0.001)
        assertEquals(34_800.0, result.effectiveAnnualIncomeEur, 0.001)
    }

    @Test
    fun income_updateAndDeletion_recomputesCorrectly() {
        val initial = listOf(
            incomeTx("sal", 2_500.0, TransactionCategory.SALARY),
            incomeTx("side", 300.0, TransactionCategory.FREELANCE),
        )
        val afterUpdate = listOf(
            incomeTx("sal", 2_600.0, TransactionCategory.SALARY),
            incomeTx("side", 450.0, TransactionCategory.FREELANCE),
        )
        val afterDeleteSalary = listOf(
            incomeTx("side", 450.0, TransactionCategory.FREELANCE),
        )

        assertEquals(2_800.0, IncomeCalculator.calculateMonthlyIncome(2_500.0, initial).effectiveMonthlyIncomeEur, 0.001)
        assertEquals(3_050.0, IncomeCalculator.calculateMonthlyIncome(2_500.0, afterUpdate).effectiveMonthlyIncomeEur, 0.001)
        val deletedRes = IncomeCalculator.calculateMonthlyIncome(2_500.0, afterDeleteSalary)
        assertTrue(deletedRes.usedBaselineSalary)
        assertEquals(2_950.0, deletedRes.effectiveMonthlyIncomeEur, 0.001)
    }

    // --- Task 2: Mortgage Affordability ---

    @Test
    fun affordability_higherSavingsIncreasesMaxAffordablePriceAndRespectsCash() {
        val low = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 15_000.0,
            monthlyIncomeEur = 4_000.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
        )
        val mid = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 50_000.0,
            monthlyIncomeEur = 4_000.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
        )
        val high = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 120_000.0,
            monthlyIncomeEur = 4_000.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
        )

        assertTrue(low.maxAffordablePriceEur < mid.maxAffordablePriceEur)
        assertTrue(mid.maxAffordablePriceEur < high.maxAffordablePriceEur)

        listOf(low, mid, high).forEach { b ->
            assertEquals(
                b.availableSavingsEur,
                b.purchaseExpensesAtMaxPriceEur + b.downPaymentAfterExpensesEur,
                1.0,
            )
            val loan = (b.maxAffordablePriceEur - b.downPaymentAfterExpensesEur).coerceAtLeast(0.0)
            val payment = SpanishMortgageEngine.calculateMonthlyPayment(loan, 3.0, 30)
            assertTrue(payment <= 4_000.0 * 0.35 + 0.5)
        }
    }

    @Test
    fun affordability_higherIncomeAndLowerDebtRaiseMaxPrice() {
        val lowIncome = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 180_000.0,
            monthlyIncomeEur = 2_000.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.2,
            durationYears = 30,
            region = SpanishRegion.CATALUNYA,
            condition = PropertyCondition.RESALE,
        )
        val midIncome = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 180_000.0,
            monthlyIncomeEur = 4_000.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.2,
            durationYears = 30,
            region = SpanishRegion.CATALUNYA,
            condition = PropertyCondition.RESALE,
        )
        val highIncome = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 180_000.0,
            monthlyIncomeEur = 8_000.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.2,
            durationYears = 30,
            region = SpanishRegion.CATALUNYA,
            condition = PropertyCondition.RESALE,
        )
        assertTrue(lowIncome.maxAffordablePriceEur < midIncome.maxAffordablePriceEur)
        assertTrue(midIncome.maxAffordablePriceEur < highIncome.maxAffordablePriceEur)

        val debt400 = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 180_000.0,
            monthlyIncomeEur = 4_000.0,
            existingDebtEur = 400.0,
            annualInterestPct = 3.2,
            durationYears = 30,
            region = SpanishRegion.CATALUNYA,
            condition = PropertyCondition.RESALE,
        )
        val debt1000 = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 180_000.0,
            monthlyIncomeEur = 4_000.0,
            existingDebtEur = 1_000.0,
            annualInterestPct = 3.2,
            durationYears = 30,
            region = SpanishRegion.CATALUNYA,
            condition = PropertyCondition.RESALE,
        )
        assertTrue(debt400.maxAffordablePriceEur < midIncome.maxAffordablePriceEur)
        assertTrue(debt1000.maxAffordablePriceEur < debt400.maxAffordablePriceEur)
        val loanAtDebt1000 = debt1000.maxAffordablePriceEur - debt1000.downPaymentAfterExpensesEur
        val pmtAtDebt1000 = SpanishMortgageEngine.calculateMonthlyPayment(loanAtDebt1000, 3.2, 30)
        assertTrue(pmtAtDebt1000 + 1_000.0 <= 4_000.0 * 0.35 + 0.5)
    }

    @Test
    fun affordability_tinySavingsBelowClosingCosts_returnsZero() {
        val result = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 1_000.0,
            monthlyIncomeEur = 5_000.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
        )
        assertEquals(0.0, result.maxAffordablePriceEur, 0.001)
        assertEquals(0.0, result.downPaymentAfterExpensesEur, 0.001)
    }

    // --- Task 3: Spanish Regional Tax Engine ---

    @Test
    fun spanishTaxes_all19RegionsDefinedWithSources() {
        assertEquals(19, SpanishRegion.entries.size)
        SpanishRegion.entries.forEach { region ->
            val rule = SpanishTaxRules.ruleFor(region)
            assertTrue(rule.sourceName.isNotBlank())
            assertTrue(rule.sourceUrl.startsWith("https://"))
            assertTrue(rule.effectivePeriod.isNotBlank())
        }
    }

    @Test
    fun spanishTaxes_catalunyaProgressiveBracketsAccurate() {
        // 600k * 10% + 100k * 11% = 71,000
        val c700 = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 700_000.0,
            region = SpanishRegion.CATALUNYA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(71_000.0, c700.transferTaxEur, 0.01)
        assertTrue(c700.isProgressiveBracket)

        // 600k * 10% + 300k * 11% + 600k * 12% + 100k * 13% = 60k + 33k + 72k + 13k = 178,000
        val c1600 = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 1_600_000.0,
            region = SpanishRegion.CATALUNYA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(178_000.0, c1600.transferTaxEur, 0.01)
    }

    @Test
    fun spanishTaxes_otherProgressiveRegionsMatchBrackets() {
        // Castilla y León: 250k * 8% + 100k * 10% = 30,000
        val cyl = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 350_000.0,
            region = SpanishRegion.CASTILLA_LEON,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(30_000.0, cyl.transferTaxEur, 0.01)

        // Asturias: 300k * 8% + 100k * 9% = 33,000
        val ast = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 400_000.0,
            region = SpanishRegion.ASTURIAS,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(33_000.0, ast.transferTaxEur, 0.01)

        // Baleares: 400k * 8% + 100k * 9% = 41,000
        val bal = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 500_000.0,
            region = SpanishRegion.BALEARES,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(41_000.0, bal.transferTaxEur, 0.01)

        // Aragón: 400k * 8% + 50k * 8.5% + 50k * 9% = 32,000 + 4,250 + 4,500 = 40,750
        val ara = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 500_000.0,
            region = SpanishRegion.ARAGON,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(40_750.0, ara.transferTaxEur, 0.01)

        // Extremadura: 360k * 8% + 40k * 10% = 28,800 + 4,000 = 32,800
        val ext = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 400_000.0,
            region = SpanishRegion.EXTREMADURA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(32_800.0, ext.transferTaxEur, 0.01)
    }

    @Test
    fun spanishTaxes_ceutaMelillaAndFlatRatesVerified() {
        val ceutaResale = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.CEUTA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(6_000.0, ceutaResale.transferTaxEur, 0.01) // 6% * 50% bonus = 3%

        val ceutaNew = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.CEUTA,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = false,
        )
        assertEquals(1_000.0, ceutaNew.transferTaxEur, 0.01) // 0.5% IPSI
        assertEquals(500.0, ceutaNew.ajdTaxEur, 0.01) // 0.25% effective AJD

        val melillaNew = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.MELILLA,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = false,
        )
        assertEquals(8_000.0, melillaNew.transferTaxEur, 0.01) // 4% IPSI
        assertEquals(500.0, melillaNew.ajdTaxEur, 0.01) // 0.25% effective AJD

        val murciaResale = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.MURCIA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(15_500.0, murciaResale.transferTaxEur, 0.01) // 7.75%

        val galiciaResale = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.GALICIA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(16_000.0, galiciaResale.transferTaxEur, 0.01) // 8%

        val riojaResale = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.LA_RIOJA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(14_000.0, riojaResale.transferTaxEur, 0.01) // 7%
    }

    @Test
    fun spanishTaxes_reducedRateGatedByEligibilityAndMadridHasNoBlanketDiscount() {
        // Unconfirmed eligibility must NOT apply reduced rate in Cataluña
        val catUnconfirmed = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 250_000.0,
            region = SpanishRegion.CATALUNYA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = true,
            eligibilityConfirmed = false,
        )
        assertFalse(catUnconfirmed.appliedReducedRate)
        assertEquals(25_000.0, catUnconfirmed.transferTaxEur, 0.01) // 10%

        // Confirmed eligibility applies 5% reduced rate in Cataluña
        val catConfirmed = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 250_000.0,
            region = SpanishRegion.CATALUNYA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = true,
            eligibilityConfirmed = true,
        )
        assertTrue(catConfirmed.appliedReducedRate)
        assertEquals(12_500.0, catConfirmed.transferTaxEur, 0.01) // 5%

        // Madrid has NO blanket young-buyer reduced ITP even if confirmed
        val madridAttempt = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 250_000.0,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = true,
            eligibilityConfirmed = true,
        )
        assertFalse(madridAttempt.appliedReducedRate)
        assertEquals(15_000.0, madridAttempt.transferTaxEur, 0.01) // 6%
    }

    @Test
    fun spanishTaxes_unverifiedRegionsExplicitlyMarked() {
        val expectedUnverified = setOf(
            SpanishRegion.PAIS_VASCO,
            SpanishRegion.MELILLA,
        )
        expectedUnverified.forEach { region ->
            assertEquals(
                TaxVerificationStatus.REQUIRES_CONFIRMATION,
                SpanishTaxRules.ruleFor(region).verificationStatus,
            )
        }
        val verifiedInSprint2B = setOf(
            SpanishRegion.VALENCIA,
            SpanishRegion.CASTILLA_LA_MANCHA,
            SpanishRegion.NAVARRA,
            SpanishRegion.CANTABRIA,
        )
        verifiedInSprint2B.forEach { region ->
            assertEquals(
                TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE,
                SpanishTaxRules.ruleFor(region).verificationStatus,
            )
        }
    }

    // --- Task 4: Security (HTTPS validation) ---

    @Test
    fun backendUrl_requiresValidHttps() {
        assertTrue(BackendApiFactory.isValidHttpsBaseUrl("https://finantool-api.run.app"))
        assertTrue(BackendApiFactory.isValidHttpsBaseUrl("https://api.example.es/v1/"))
        assertFalse(BackendApiFactory.isValidHttpsBaseUrl("http://finantool-api.run.app"))
        assertFalse(BackendApiFactory.isValidHttpsBaseUrl(""))
        assertFalse(BackendApiFactory.isValidHttpsBaseUrl("https://"))
        assertFalse(BackendApiFactory.isValidHttpsBaseUrl("not-a-url"))
    }

    // --- Task 5: AI Usage Policy ---

    @Test
    fun aiUsagePolicy_enforcesLimitsAndCooldownPerTier() {
        assertEquals(5, AiUsagePolicy.dailyLimitFor(PlanTier.FREE))
        assertEquals(15, AiUsagePolicy.dailyLimitFor(PlanTier.HOMEBUYER_KIT))
        assertEquals(50, AiUsagePolicy.dailyLimitFor(PlanTier.PREMIUM))
        assertEquals(75, AiUsagePolicy.dailyLimitFor(PlanTier.BUNDLE))

        val now = 1_766_000_000_000L
        assertEquals(
            AiSendGateResult.Allowed,
            AiUsageEvaluator.evaluate(usedToday = 0, planTier = PlanTier.FREE, lastRequestAtMillis = 0L, nowMillis = now),
        )
        assertEquals(
            AiSendGateResult.LimitReached,
            AiUsageEvaluator.evaluate(usedToday = 5, planTier = PlanTier.FREE, lastRequestAtMillis = now - 60_000L, nowMillis = now),
        )
        assertEquals(
            AiSendGateResult.Allowed,
            AiUsageEvaluator.evaluate(usedToday = 5, planTier = PlanTier.PREMIUM, lastRequestAtMillis = now - 60_000L, nowMillis = now),
        )
        val cooldown = AiUsageEvaluator.evaluate(
            usedToday = 1,
            planTier = PlanTier.FREE,
            lastRequestAtMillis = now - 1_200L,
            nowMillis = now,
        )
        assertTrue(cooldown is AiSendGateResult.Cooldown)
        assertEquals(2, (cooldown as AiSendGateResult.Cooldown).secondsLeft)

        val dateKey = AiUsagePolicy.currentUtcDateKey(0L)
        assertEquals("1970-01-01", dateKey)
    }
}
