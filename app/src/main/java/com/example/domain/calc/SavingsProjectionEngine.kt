package com.example.domain.calc

import com.example.data.model.SavingsGoal
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong

data class ProjectionPoint(
    val month: Int,
    val balanceEur: Double,
    val contributedEur: Double,
)

data class GoalProjectionResult(
    val currentProgressPct: Double,
    val remainingEur: Double,
    val projectedFinalBalanceEur: Double,
    val totalContributedEur: Double,
    val projectedInterestEarnedEur: Double,
    val monthsToTarget: Int?, // null if unreachable within 600 months
    val requiredMonthlyContributionEur: Double,
    val onTrack: Boolean,
    val timeline: List<ProjectionPoint>,
)

data class EmergencyFundStatus(
    val monthlyExpensesEur: Double,
    val targetMonths: Int,
    val targetEur: Double,
    val currentSavedEur: Double,
    val monthsCovered: Double,
    val fundedPct: Double,
    val shortfallEur: Double,
)

/**
 * Pure Kotlin savings planner calculation engine for goal compounding,
 * required monthly contributions, and emergency fund coverage.
 */
object SavingsProjectionEngine {

    private const val MAX_SIMULATION_MONTHS = 600 // 50 years

    fun calculateProjection(
        currentEur: Double,
        targetEur: Double,
        monthlyContributionEur: Double,
        annualReturnPct: Double,
        horizonMonths: Int,
    ): GoalProjectionResult {
        val safeCurrent = max(0.0, currentEur)
        val safeTarget = max(0.01, targetEur)
        val safeContribution = max(0.0, monthlyContributionEur)
        val safeAnnualPct = annualReturnPct.coerceIn(0.0, 30.0)
        val safeMonths = horizonMonths.coerceIn(1, MAX_SIMULATION_MONTHS)
        val monthlyRate = (safeAnnualPct / 100.0) / 12.0

        val timeline = mutableListOf(
            ProjectionPoint(month = 0, balanceEur = round2(safeCurrent), contributedEur = round2(safeCurrent))
        )

        var balance = safeCurrent
        var contributed = safeCurrent
        for (m in 1..safeMonths) {
            balance = balance * (1.0 + monthlyRate) + safeContribution
            contributed += safeContribution
            // Sample smoothly for charting (always include start and end)
            if (safeMonths <= 24 || m % max(1, safeMonths / 24) == 0 || m == safeMonths) {
                timeline.add(
                    ProjectionPoint(
                        month = m,
                        balanceEur = round2(balance),
                        contributedEur = round2(contributed),
                    )
                )
            }
        }

        val monthsToTarget = calculateMonthsToTarget(
            currentEur = safeCurrent,
            targetEur = safeTarget,
            monthlyContributionEur = safeContribution,
            annualReturnPct = safeAnnualPct,
        )

        val requiredMonthly = calculateRequiredMonthlyContribution(
            currentEur = safeCurrent,
            targetEur = safeTarget,
            annualReturnPct = safeAnnualPct,
            horizonMonths = safeMonths,
        )

        val progressPct = ((safeCurrent / safeTarget) * 100.0).coerceIn(0.0, 100.0)
        val interestEarned = max(0.0, balance - contributed)

        return GoalProjectionResult(
            currentProgressPct = round2(progressPct),
            remainingEur = round2(max(0.0, safeTarget - safeCurrent)),
            projectedFinalBalanceEur = round2(balance),
            totalContributedEur = round2(contributed),
            projectedInterestEarnedEur = round2(interestEarned),
            monthsToTarget = monthsToTarget,
            requiredMonthlyContributionEur = round2(requiredMonthly),
            onTrack = balance >= safeTarget,
            timeline = timeline,
        )
    }

    fun calculateProjection(goal: SavingsGoal): GoalProjectionResult = calculateProjection(
        currentEur = goal.currentEur,
        targetEur = goal.targetEur,
        monthlyContributionEur = goal.monthlyContributionEur,
        annualReturnPct = goal.expectedAnnualReturnPct,
        horizonMonths = goal.targetMonths.toInt(),
    )

    fun calculateMonthsToTarget(
        currentEur: Double,
        targetEur: Double,
        monthlyContributionEur: Double,
        annualReturnPct: Double,
    ): Int? {
        if (currentEur >= targetEur) return 0
        if (monthlyContributionEur <= 0.0 && annualReturnPct <= 0.0) return null
        val monthlyRate = (annualReturnPct.coerceIn(0.0, 30.0) / 100.0) / 12.0
        var balance = max(0.0, currentEur)
        for (m in 1..MAX_SIMULATION_MONTHS) {
            balance = balance * (1.0 + monthlyRate) + max(0.0, monthlyContributionEur)
            if (balance >= targetEur) return m
        }
        return null
    }

    fun calculateRequiredMonthlyContribution(
        currentEur: Double,
        targetEur: Double,
        annualReturnPct: Double,
        horizonMonths: Int,
    ): Double {
        val safeCurrent = max(0.0, currentEur)
        val safeTarget = max(0.0, targetEur)
        val safeMonths = max(1, horizonMonths)
        if (safeCurrent >= safeTarget) return 0.0

        val monthlyRate = (annualReturnPct.coerceIn(0.0, 30.0) / 100.0) / 12.0
        if (monthlyRate <= 0.0) {
            return (safeTarget - safeCurrent) / safeMonths
        }
        val growthFactor = (1.0 + monthlyRate).pow(safeMonths)
        val futureCurrent = safeCurrent * growthFactor
        if (futureCurrent >= safeTarget) return 0.0
        val annuityFactor = (growthFactor - 1.0) / monthlyRate
        return (safeTarget - futureCurrent) / annuityFactor
    }

    fun calculateEmergencyFund(
        monthlyExpensesEur: Double,
        targetMonths: Int,
        currentSavedEur: Double,
    ): EmergencyFundStatus {
        val safeExpenses = max(0.0, monthlyExpensesEur)
        val safeMonths = targetMonths.coerceIn(1, 24)
        val safeSaved = max(0.0, currentSavedEur)
        val target = safeExpenses * safeMonths
        val monthsCovered = if (safeExpenses > 0.0) safeSaved / safeExpenses else 0.0
        val fundedPct = if (target > 0.0) ((safeSaved / target) * 100.0).coerceIn(0.0, 100.0) else 0.0
        return EmergencyFundStatus(
            monthlyExpensesEur = round2(safeExpenses),
            targetMonths = safeMonths,
            targetEur = round2(target),
            currentSavedEur = round2(safeSaved),
            monthsCovered = round2(monthsCovered),
            fundedPct = round2(fundedPct),
            shortfallEur = round2(max(0.0, target - safeSaved)),
        )
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
