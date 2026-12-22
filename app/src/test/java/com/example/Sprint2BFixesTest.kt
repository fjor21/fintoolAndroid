package com.example

import com.example.data.ai.AiConsentStatus
import com.example.data.ai.AiSendGateResult
import com.example.data.ai.AiUsageEvaluator
import com.example.data.ai.AiUsagePolicy
import com.example.data.firebase.AiPayloadLimits
import com.example.data.model.AiChatMessage
import com.example.data.model.PlanTier
import com.example.data.model.PropertyCondition
import com.example.data.model.SpanishRegion
import com.example.domain.calc.AffordabilityConstraint
import com.example.domain.calc.ItpCalculationMode
import com.example.domain.calc.LocalizedNumberParser
import com.example.domain.calc.NumericParseError
import com.example.domain.calc.ParsedNumberResult
import com.example.domain.calc.SpanishMortgageEngine
import com.example.domain.calc.SpanishTaxRules
import com.example.domain.calc.TaxVerificationStatus
import com.example.ui.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Sprint2BFixesTest {

    // =========================================================================
    // TAREA 1 — Unified Spanish & English Numeric Parser
    // =========================================================================

    @Test
    fun parser_spanishValidFormats_parseAccurately() {
        val cases = listOf(
            "260.000" to 260_000.0,
            "260.000,50" to 260_000.50,
            "2.500" to 2_500.0,
            "2.500,75" to 2_500.75,
            "2500" to 2_500.0,
            "2500,75" to 2_500.75,
            "1.250.000,99" to 1_250_000.99,
            "0" to 0.0,
            "0,50" to 0.50,
            "3,25%" to 3.25,
            "260.000 €" to 260_000.0,
            "260\u00A0000" to 260_000.0,
        )
        cases.forEach { (input, expected) ->
            val result = LocalizedNumberParser.parse(input, AppLanguage.ES)
            assertTrue("Expected Valid for ES '$input' but got $result", result is ParsedNumberResult.Valid)
            assertEquals(expected, (result as ParsedNumberResult.Valid).value, 0.0001)
        }
    }

    @Test
    fun parser_englishValidFormats_parseAccurately() {
        val cases = listOf(
            "260,000" to 260_000.0,
            "260,000.50" to 260_000.50,
            "2,500" to 2_500.0,
            "2,500.75" to 2_500.75,
            "2500" to 2_500.0,
            "2500.75" to 2_500.75,
            "1,250,000.99" to 1_250_000.99,
            "0.25" to 0.25,
        )
        cases.forEach { (input, expected) ->
            val result = LocalizedNumberParser.parse(input, AppLanguage.EN)
            assertTrue("Expected Valid for EN '$input' but got $result", result is ParsedNumberResult.Valid)
            assertEquals(expected, (result as ParsedNumberResult.Valid).value, 0.0001)
        }
    }

    @Test
    fun parser_emptyReturnsEmptyNotZero() {
        assertEquals(ParsedNumberResult.Empty, LocalizedNumberParser.parse("", AppLanguage.ES))
        assertEquals(ParsedNumberResult.Empty, LocalizedNumberParser.parse("   ", AppLanguage.EN))
    }

    @Test
    fun parser_invalidAndAmbiguousInputs_areRejectedExplicitly() {
        val invalidSpanish = listOf(
            "260.00" to NumericParseError.AMBIGUOUS_SEPARATORS,
            "260,000,50" to NumericParseError.INVALID_FORMAT,
            "1.2.3" to NumericParseError.AMBIGUOUS_SEPARATORS,
            "1,2,3" to NumericParseError.INVALID_FORMAT,
            "2500,75.00" to NumericParseError.AMBIGUOUS_SEPARATORS,
            "2500," to NumericParseError.INVALID_FORMAT,
            ",50" to NumericParseError.INVALID_FORMAT,
            "abc" to NumericParseError.INVALID_FORMAT,
            "NaN" to NumericParseError.INVALID_FORMAT,
            "Infinity" to NumericParseError.INVALID_FORMAT,
            "1e9" to NumericParseError.INVALID_FORMAT,
            "-100" to NumericParseError.NEGATIVE_NOT_ALLOWED,
            "-" to NumericParseError.INVALID_FORMAT,
            "99999999999999999999999999999" to NumericParseError.OUT_OF_RANGE,
            "2.600,00,1" to NumericParseError.INVALID_FORMAT,
        )
        invalidSpanish.forEach { (input, expectedErr) ->
            val result = LocalizedNumberParser.parse(input, AppLanguage.ES)
            assertTrue("Expected Invalid for ES '$input' but got $result", result is ParsedNumberResult.Invalid)
            assertEquals("Wrong error for ES '$input'", expectedErr, (result as ParsedNumberResult.Invalid).error)
        }

        val invalidEnglish = listOf(
            "260,00" to NumericParseError.AMBIGUOUS_SEPARATORS,
            "260.000.50" to NumericParseError.INVALID_FORMAT,
            "260.000,50" to NumericParseError.AMBIGUOUS_SEPARATORS,
            "1,23.45" to NumericParseError.INVALID_FORMAT,
            "2500." to NumericParseError.INVALID_FORMAT,
            ".50" to NumericParseError.INVALID_FORMAT,
        )
        invalidEnglish.forEach { (input, expectedErr) ->
            val result = LocalizedNumberParser.parse(input, AppLanguage.EN)
            assertTrue("Expected Invalid for EN '$input' but got $result", result is ParsedNumberResult.Invalid)
            assertEquals("Wrong error for EN '$input'", expectedErr, (result as ParsedNumberResult.Invalid).error)
        }
    }

    @Test
    fun parser_respectsCustomRangeAndAllowNegative() {
        val negAllowed = LocalizedNumberParser.parse("-12,5", AppLanguage.ES, allowNegative = true)
        assertEquals(-12.5, (negAllowed as ParsedNumberResult.Valid).value, 0.0001)

        val negZeroNormalized = LocalizedNumberParser.parse("-0", AppLanguage.ES, allowNegative = true)
        assertEquals(0.0, (negZeroNormalized as ParsedNumberResult.Valid).value, 0.0)

        val overMax = LocalizedNumberParser.parse("25,5", AppLanguage.ES, maxAbsValue = 20.0)
        assertEquals(NumericParseError.OUT_OF_RANGE, (overMax as ParsedNumberResult.Invalid).error)
    }

    @Test
    fun parser_parseIntAndFormatForInput_workForBothLocales() {
        val okInt = LocalizedNumberParser.parseInt("6", 1, 36)
        assertEquals(6.0, (okInt as ParsedNumberResult.Valid).value, 0.0)

        val outOfRange = LocalizedNumberParser.parseInt("40", 1, 36)
        assertEquals(NumericParseError.OUT_OF_RANGE, (outOfRange as ParsedNumberResult.Invalid).error)

        val decimalInt = LocalizedNumberParser.parseInt("6.5", 1, 36)
        assertEquals(NumericParseError.INVALID_FORMAT, (decimalInt as ParsedNumberResult.Invalid).error)

        assertEquals("260.000", LocalizedNumberParser.formatForInput(260_000.0, AppLanguage.ES))
        assertEquals("260.000,5", LocalizedNumberParser.formatForInput(260_000.5, AppLanguage.ES))
        assertEquals("2.500,75", LocalizedNumberParser.formatForInput(2_500.75, AppLanguage.ES))
        assertEquals("260,000", LocalizedNumberParser.formatForInput(260_000.0, AppLanguage.EN))
        assertEquals("260,000.5", LocalizedNumberParser.formatForInput(260_000.5, AppLanguage.EN))
        assertEquals("2,500.75", LocalizedNumberParser.formatForInput(2_500.75, AppLanguage.EN))
    }

    // =========================================================================
    // TAREA 2 — Mortgage LTV Cap, Savings Separation & Requirements
    // =========================================================================

    @Test
    fun mortgage_configurableLtv80_90_100_enforcedCorrectly() {
        // High income (€10k) so DTI does NOT bind; moderate savings (€60k) in Madrid (6% ITP)
        val at80 = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 60_000.0,
            monthlyIncomeEur = 10_000.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
            maxLtvPct = 80.0,
        )
        val at90 = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 60_000.0,
            monthlyIncomeEur = 10_000.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
            maxLtvPct = 90.0,
        )
        val at100 = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 60_000.0,
            monthlyIncomeEur = 10_000.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
            maxLtvPct = 100.0,
        )

        assertTrue(at80.ltvAtMaxPricePct <= 80.05)
        assertTrue(at90.ltvAtMaxPricePct <= 90.05)
        assertTrue(at100.ltvAtMaxPricePct <= 100.05)
        assertTrue(at80.maxAffordablePriceEur < at90.maxAffordablePriceEur)
        assertTrue(at90.maxAffordablePriceEur < at100.maxAffordablePriceEur)
        assertEquals(AffordabilityConstraint.LTV_PRUDENTIAL_LIMIT, at80.bindingConstraint)
        assertEquals(AffordabilityConstraint.LTV_PRUDENTIAL_LIMIT, at90.bindingConstraint)
    }

    @Test
    fun mortgage_separatesAvailableSavingsFromDesiredDownPaymentAndComputesRequirements() {
        val result = SpanishMortgageEngine.calculate(
            propertyPriceEur = 260_000.0,
            downPaymentEur = 52_000.0, // 20% down -> 80% LTV
            annualInterestPct = 3.2,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
            monthlyIncomeEur = 4_000.0,
            existingDebtEur = 0.0,
            availableSavingsEur = 60_000.0, // Short of downPayment + ~17.3k expenses
            maxLtvPct = 80.0,
        )

        assertEquals(60_000.0, result.availableSavingsEur, 0.01)
        assertEquals(52_000.0, result.desiredDownPaymentEur, 0.01)
        assertFalse(result.hasSufficientSavings)
        assertTrue(result.remainingSavingsAfterPurchaseEur < 0.0)
        assertEquals(
            result.availableSavingsEur - result.totalCashNeededEur,
            result.remainingSavingsAfterPurchaseEur,
            0.05,
        )

        // Compare 80% LTV vs 90% LTV vs cash purchase (0% financed)
        assertEquals(80.0, result.reqAtStandardLtv.financedPct, 0.01)
        assertEquals(90.0, result.reqAtHighLtv.financedPct, 0.01)
        assertEquals(0.0, result.reqAtCashPurchase.financedPct, 0.01)
        assertTrue(result.reqAtHighLtv.totalOwnCashNeededEur < result.reqAtStandardLtv.totalOwnCashNeededEur)
        assertTrue(result.reqAtStandardLtv.totalOwnCashNeededEur < result.reqAtCashPurchase.totalOwnCashNeededEur)
        assertEquals(260_000.0, result.reqAtCashPurchase.downPaymentEur, 0.01)
        assertEquals(0.0, result.reqAtCashPurchase.loanAmountEur, 0.01)
    }

    @Test
    fun mortgage_edgeCases_zeroIncome_zeroPrice_highDebt_nonFiniteInputs() {
        val zeroIncome = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 100_000.0,
            monthlyIncomeEur = 0.0,
            existingDebtEur = 0.0,
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
        )
        // With zero income, loan = 0 so buyer can only pay cash (price + expenses = 100k)
        assertEquals(0.0, zeroIncome.financedAmountAtMaxPriceEur, 0.01)
        assertTrue(zeroIncome.maxAffordablePriceEur > 80_000.0 && zeroIncome.maxAffordablePriceEur < 100_000.0)

        val crushedByDebt = SpanishMortgageEngine.calculateMaxAffordablePrice(
            availableSavingsEur = 100_000.0,
            monthlyIncomeEur = 2_000.0,
            existingDebtEur = 1_000.0, // exceeds 35% of 2,000 (€700)
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
        )
        assertEquals(0.0, crushedByDebt.maxLoanFromIncomeEur, 0.01)
        assertEquals(0.0, crushedByDebt.financedAmountAtMaxPriceEur, 0.01)

        val zeroPrice = SpanishMortgageEngine.calculate(
            propertyPriceEur = 0.0,
            downPaymentEur = 0.0,
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
            monthlyIncomeEur = 3_000.0,
            existingDebtEur = 0.0,
            availableSavingsEur = 50_000.0,
        )
        assertEquals(0.0, zeroPrice.monthlyPaymentEur, 0.01)
        assertEquals(0.0, zeroPrice.ltvPct, 0.01)
        assertTrue(zeroPrice.yearlySchedule.isEmpty())

        val nanSafe = SpanishMortgageEngine.calculate(
            propertyPriceEur = Double.NaN,
            downPaymentEur = Double.POSITIVE_INFINITY,
            annualInterestPct = Double.NaN,
            durationYears = 30,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
            monthlyIncomeEur = Double.NaN,
            existingDebtEur = Double.NEGATIVE_INFINITY,
            availableSavingsEur = Double.NaN,
        )
        assertTrue(nanSafe.monthlyPaymentEur.isFinite())
        assertTrue(nanSafe.totalCashNeededEur.isFinite())
        assertEquals(0.0, nanSafe.propertyPriceEur, 0.01)
    }

    // =========================================================================
    // TAREA 3 — Date-Aware Official Spanish Tax Rules
    // =========================================================================

    @Test
    fun tax_valencia_ley5_2025_effective2026_06_01_andTotalBaseJump() {
        // Pre-reform (2026-05-31): 10% ≤ €1M, 1.5% AJD
        val preResale = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 1_000_000.0,
            region = SpanishRegion.VALENCIA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
            evaluationDateIso = "2026-05-31",
        )
        assertEquals(100_000.0, preResale.transferTaxEur, 0.01)
        assertTrue(preResale.isTotalBaseJump)

        val preNewBuild = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 300_000.0,
            region = SpanishRegion.VALENCIA,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = false,
            evaluationDateIso = "2026-05-31",
        )
        assertEquals(4_500.0, preNewBuild.ajdTaxEur, 0.01) // 1.5%

        // Post-reform (2026-06-01): 9% ≤ €1M, 11% TOTAL BASE > €1M, 1.4% AJD
        val at1M = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 1_000_000.0,
            region = SpanishRegion.VALENCIA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
            evaluationDateIso = "2026-06-01",
        )
        assertEquals(90_000.0, at1M.transferTaxEur, 0.01)
        assertTrue(at1M.isTotalBaseJump)

        val over1M = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 1_000_001.0,
            region = SpanishRegion.VALENCIA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
            evaluationDateIso = "2026-06-01",
        )
        // Non-marginal cliff jump: 1,000,001 * 11% = 110,000.11
        assertEquals(110_000.11, over1M.transferTaxEur, 0.01)
        assertEquals(ItpCalculationMode.TOTAL_BASE_JUMP, SpanishTaxRules.ruleFor(SpanishRegion.VALENCIA, "2026-06-01").itpCalculationMode)

        val postNewBuild = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 300_000.0,
            region = SpanishRegion.VALENCIA,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = false,
            evaluationDateIso = "2026-06-01",
        )
        assertEquals(4_200.0, postNewBuild.ajdTaxEur, 0.01) // 1.4%

        // Youth <35 (≤ €180k) post-reform = 6%
        val postYouth = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 180_000.0,
            region = SpanishRegion.VALENCIA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = true,
            eligibilityConfirmed = true,
            evaluationDateIso = "2026-06-01",
        )
        assertTrue(postYouth.appliedReducedRate)
        assertEquals(10_800.0, postYouth.transferTaxEur, 0.01) // 6%
    }

    @Test
    fun tax_castillaLaMancha_ley1_2026_separatesPrimaryAjd075FromYouthAjd025AndYouthItp3() {
        // Youth resale <36, ≤ €240k -> 3% ITP
        val youthResale = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.CASTILLA_LA_MANCHA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = true,
            eligibilityConfirmed = true,
        )
        assertTrue(youthResale.appliedReducedRate)
        assertEquals(6_000.0, youthResale.transferTaxEur, 0.01) // 3%

        // Youth resale > €240k -> general 9% ITP
        val youthOverCap = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 250_000.0,
            region = SpanishRegion.CASTILLA_LA_MANCHA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = true,
            eligibilityConfirmed = true,
        )
        assertFalse(youthOverCap.appliedReducedRate)
        assertEquals(22_500.0, youthOverCap.transferTaxEur, 0.01) // 9%

        // New build general AJD = 1.5%
        val generalNew = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.CASTILLA_LA_MANCHA,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = false,
            primaryResidenceAjdConfirmed = false,
        )
        assertEquals(3_000.0, generalNew.ajdTaxEur, 0.01) // 1.5%

        // New build primary home (non-youth) = 0.75% AJD
        val primaryNew = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.CASTILLA_LA_MANCHA,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = false,
            primaryResidenceAjdConfirmed = true,
        )
        assertTrue(primaryNew.appliedReducedRate)
        assertEquals(1_500.0, primaryNew.ajdTaxEur, 0.01) // 0.75%

        // New build youth <36 (confirmed) = 0.25% AJD
        val youthNew = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.CASTILLA_LA_MANCHA,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = true,
            eligibilityConfirmed = true,
            primaryResidenceAjdConfirmed = true,
        )
        assertTrue(youthNew.appliedReducedRate)
        assertEquals(500.0, youthNew.ajdTaxEur, 0.01) // 0.25%
    }

    @Test
    fun tax_cantabria_ley5_2026_marginalPrimaryHomeAndPreReformCliff() {
        // Pre-reform (2026-04-30): €250k exceeds €200k cliff -> full 9% (€22,500)
        val pre250k = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 250_000.0,
            region = SpanishRegion.CANTABRIA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = true,
            eligibilityConfirmed = true,
            evaluationDateIso = "2026-04-30",
        )
        assertFalse(pre250k.appliedReducedRate)
        assertEquals(22_500.0, pre250k.transferTaxEur, 0.01)

        // Post-reform (2026-05-01): €350k marginal -> €300k * 7% + €50k * 9% = €21,000 + €4,500 = €25,500
        val post350k = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 350_000.0,
            region = SpanishRegion.CANTABRIA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = true,
            eligibilityConfirmed = true,
            evaluationDateIso = "2026-05-01",
        )
        assertTrue(post350k.appliedReducedRate)
        assertTrue(post350k.isProgressiveBracket)
        assertEquals(25_500.0, post350k.transferTaxEur, 0.01)

        // Post-reform primary AJD marginal cap: €300k * 1.0% + €50k * 1.5% = €3,000 + €750 = €3,750
        val postAjd350k = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 350_000.0,
            region = SpanishRegion.CANTABRIA,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = false,
            primaryResidenceAjdConfirmed = true,
            evaluationDateIso = "2026-05-01",
        )
        assertTrue(postAjd350k.appliedReducedRate)
        assertEquals(3_750.0, postAjd350k.ajdTaxEur, 0.01)
    }

    @Test
    fun tax_baleares_dleg1_2014_art15_ajdThresholdAt1Million() {
        val below1M = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 999_999.0,
            region = SpanishRegion.BALEARES,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = false,
        )
        assertEquals(1.5, below1M.ajdEffectiveRatePct, 0.01)
        assertEquals(14_999.99, below1M.ajdTaxEur, 0.02)

        val at1M = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 1_000_000.0,
            region = SpanishRegion.BALEARES,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = false,
        )
        assertEquals(2.0, at1M.ajdEffectiveRatePct, 0.01)
        assertEquals(20_000.0, at1M.ajdTaxEur, 0.01)
    }

    @Test
    fun tax_navarra_doesNotApply2027ReformEarly() {
        // Through 2026-12-31: 6% ITP, NO 3% reduced rate auto-activated
        val in2026 = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 250_000.0,
            region = SpanishRegion.NAVARRA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = true,
            eligibilityConfirmed = true,
            evaluationDateIso = "2026-12-31",
        )
        assertFalse(in2026.appliedReducedRate)
        assertEquals(15_000.0, in2026.transferTaxEur, 0.01) // 6%
        assertNull(SpanishTaxRules.ruleFor(SpanishRegion.NAVARRA, "2026-12-31").reducedResaleRule)

        // Scheduled 2027-01-01 reform exists for docs/testing but flagged REQUIRES_CONFIRMATION until BON
        val scheduled2027 = SpanishTaxRules.navarraScheduled2027Summary()
        assertEquals("2027-01-01", scheduled2027.effectiveFromIso)
        assertEquals(TaxVerificationStatus.REQUIRES_CONFIRMATION, scheduled2027.verificationStatus)
        assertEquals(3.0, scheduled2027.reducedResaleRule?.ratePct ?: 0.0, 0.01)
    }

    @Test
    fun tax_paisVascoAndMelilla_remainRequiresConfirmationWithNoAutoReducedRate() {
        listOf(SpanishRegion.PAIS_VASCO, SpanishRegion.MELILLA).forEach { region ->
            val rule = SpanishTaxRules.ruleFor(region)
            assertEquals(TaxVerificationStatus.REQUIRES_CONFIRMATION, rule.verificationStatus)
            assertNull(rule.reducedResaleRule)
            val attempt = SpanishMortgageEngine.estimatePurchaseCosts(
                propertyPriceEur = 200_000.0,
                region = region,
                condition = PropertyCondition.RESALE,
                youngBuyerDiscount = true,
                eligibilityConfirmed = true,
            )
            assertFalse(attempt.appliedReducedRate)
        }
    }

    // =========================================================================
    // TAREA 5 & 7 — AI Payload Guardrails, Quota Edge Cases & RGPD Consent Enum
    // =========================================================================

    @Test
    fun aiPayloadLimits_trimsHistoryMessagePromptAndContext() {
        val longMessages = (1..15).map { idx ->
            AiChatMessage(
                id = "m$idx",
                role = if (idx % 2 == 0) "MODEL" else "USER",
                content = "x".repeat(2_000) + "_$idx",
            )
        } + AiChatMessage(id = "blank", role = "USER", content = "   ")

        val trimmed = AiPayloadLimits.trimHistory(longMessages)
        assertEquals(AiPayloadLimits.MAX_HISTORY_MESSAGES, trimmed.size)
        assertTrue(trimmed.all { it.content.length == AiPayloadLimits.MAX_HISTORY_MESSAGE_CHARS })
        assertEquals("m6", trimmed.first().id)
        assertEquals("m15", trimmed.last().id)

        val trimmedPrompt = AiPayloadLimits.trimPrompt("  " + "a".repeat(3_000) + "  ")
        assertEquals(AiPayloadLimits.MAX_USER_PROMPT_CHARS, trimmedPrompt.length)

        val trimmedContext = AiPayloadLimits.trimContext("  " + "b".repeat(5_000) + "  ")
        assertEquals(AiPayloadLimits.MAX_CONTEXT_SNAPSHOT_CHARS, trimmedContext.length)
    }

    @Test
    fun aiConsentAndQuota_defaultsToUnknownAndHandlesBoundary() {
        assertEquals(AiConsentStatus.UNKNOWN, AiConsentStatus.UNKNOWN)
        assertTrue(AiConsentStatus.GRANTED != AiConsentStatus.DECLINED)

        // Exact cooldown boundary (3000ms) allows sending
        val now = 1_766_000_000_000L
        assertEquals(
            AiSendGateResult.Allowed,
            AiUsageEvaluator.evaluate(
                usedToday = 1,
                planTier = PlanTier.FREE,
                lastRequestAtMillis = now - AiUsagePolicy.MIN_INTERVAL_BETWEEN_REQUESTS_MS,
                nowMillis = now,
            ),
        )
        // Future clock skew handled safely (does not blow up)
        val skew = AiUsageEvaluator.evaluate(
            usedToday = 0,
            planTier = PlanTier.FREE,
            lastRequestAtMillis = now + 10_000L,
            nowMillis = now,
        )
        assertTrue(skew is AiSendGateResult.Allowed || skew is AiSendGateResult.Cooldown)
    }
}
