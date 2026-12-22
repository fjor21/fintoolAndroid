package com.example

import com.example.data.model.PropertyCondition
import com.example.data.model.SpanishRegion
import com.example.domain.calc.AffordabilityStatus
import com.example.domain.calc.SavingsProjectionEngine
import com.example.domain.calc.SpanishMortgageEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanToolCalculationsTest {

    @Test
    fun frenchAmortization_matchesStandardSpanishFormula() {
        // €200,000 at 3.0% annual over 30 years -> €843.21/mo
        val payment = SpanishMortgageEngine.calculateMonthlyPayment(
            principalEur = 200_000.0,
            annualInterestPct = 3.0,
            durationYears = 30,
        )
        assertEquals(843.21, payment, 0.05)
    }

    @Test
    fun zeroInterestLoan_dividesEvenlyAcrossMonths() {
        val payment = SpanishMortgageEngine.calculateMonthlyPayment(
            principalEur = 120_000.0,
            annualInterestPct = 0.0,
            durationYears = 10,
        )
        assertEquals(1_000.0, payment, 0.001)
    }

    @Test
    fun regionalTaxes_applyResaleItpAndCanariasIgicProperly() {
        val madridResale = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 300_000.0,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(18_000.0, madridResale.transferTaxEur, 0.01) // 6% ITP
        assertEquals(0.0, madridResale.ajdTaxEur, 0.01)

        val catalunyaResale = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 300_000.0,
            region = SpanishRegion.CATALUNYA,
            condition = PropertyCondition.RESALE,
            youngBuyerDiscount = false,
        )
        assertEquals(30_000.0, catalunyaResale.transferTaxEur, 0.01) // 10% ITP

        val canariasNewBuild = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = 200_000.0,
            region = SpanishRegion.CANARIAS,
            condition = PropertyCondition.NEW_BUILD,
            youngBuyerDiscount = false,
        )
        assertEquals(14_000.0, canariasNewBuild.transferTaxEur, 0.01) // 7% IGIC
        assertEquals(2_000.0, canariasNewBuild.ajdTaxEur, 0.01) // 1% AJD
    }

    @Test
    fun affordability_flagsLtvOver80AndStretchedDti() {
        val result = SpanishMortgageEngine.calculate(
            propertyPriceEur = 300_000.0,
            downPaymentEur = 30_000.0, // 90% LTV -> exceeds 80%
            annualInterestPct = 3.5,
            durationYears = 25,
            region = SpanishRegion.MADRID,
            condition = PropertyCondition.RESALE,
            monthlyIncomeEur = 3_000.0,
            existingDebtEur = 200.0,
        )
        assertTrue(result.exceedsStandardLtv)
        assertEquals(AffordabilityStatus.STRETCHED, result.affordabilityStatus)
        assertTrue(result.totalCashNeededEur > 30_000.0)
        assertEquals(25, result.yearlySchedule.size)
        assertEquals(0.0, result.yearlySchedule.last().remainingBalanceEur, 1.0)
    }

    @Test
    fun maxAffordablePrice_respects35PercentDtiRule() {
        val income = 4_000.0
        val res = SpanishMortgageEngine.calculate(
            propertyPriceEur = 250_000.0,
            downPaymentEur = 50_000.0,
            annualInterestPct = 3.0,
            durationYears = 30,
            region = SpanishRegion.ANDALUCIA,
            condition = PropertyCondition.RESALE,
            monthlyIncomeEur = income,
            existingDebtEur = 0.0,
            availableSavingsEur = 120_000.0,
        )
        assertFalse(res.exceedsStandardLtv)
        assertEquals(AffordabilityStatus.COMFORTABLE, res.affordabilityStatus)
        assertTrue(res.maxAffordablePriceEur > 350_000.0)
        assertTrue(res.affordabilityBreakdown.ltvAtMaxPricePct <= 80.05)
    }

    @Test
    fun savingsProjection_compoundingAndRequiredMonthlyMatch() {
        val proj = SavingsProjectionEngine.calculateProjection(
            currentEur = 10_000.0,
            targetEur = 50_000.0,
            monthlyContributionEur = 600.0,
            annualReturnPct = 3.6,
            horizonMonths = 60,
        )
        assertEquals(20.0, proj.currentProgressPct, 0.01)
        assertTrue(proj.projectedInterestEarnedEur > 0.0)
        assertNotNull(proj.monthsToTarget)
        assertTrue(proj.projectedFinalBalanceEur >= 50_000.0)
        assertTrue(proj.onTrack)

        val required = SavingsProjectionEngine.calculateRequiredMonthlyContribution(
            currentEur = 0.0,
            targetEur = 12_000.0,
            annualReturnPct = 0.0,
            horizonMonths = 12,
        )
        assertEquals(1_000.0, required, 0.01)
    }

    @Test
    fun emergencyFund_computesCoverageAndShortfall() {
        val ef = SavingsProjectionEngine.calculateEmergencyFund(
            monthlyExpensesEur = 2_000.0,
            targetMonths = 6,
            currentSavedEur = 5_000.0,
        )
        assertEquals(12_000.0, ef.targetEur, 0.01)
        assertEquals(2.5, ef.monthsCovered, 0.01)
        assertEquals(7_000.0, ef.shortfallEur, 0.01)
    }
}
