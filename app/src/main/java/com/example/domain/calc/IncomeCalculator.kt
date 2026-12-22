package com.example.domain.calc

import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import kotlin.math.max
import kotlin.math.roundToLong

data class MonthlyIncomeBreakdown(
    val baselineMonthlyIncomeEur: Double,
    val loggedSalaryEur: Double,
    val additionalIncomeEur: Double,
    val effectiveSalaryEur: Double,
    val effectiveMonthlyIncomeEur: Double,
    val effectiveAnnualIncomeEur: Double,
    val usedBaselineSalary: Boolean,
    val loggedIncomeCount: Int,
) {
    /** Total raw INCOME transactions recorded in the month (salary + additional). */
    val totalLoggedIncomeEur: Double get() = loggedSalaryEur + additionalIncomeEur
}

/**
 * Pure Kotlin income aggregation engine.
 *
 * Rules to prevent baseline overwrite AND double-counting:
 * - Baseline monthly income represents the user's recurring net salary.
 * - Additional income transactions (freelance, rental, investments, other) are ALWAYS added
 *   on top of the effective salary.
 * - If one or more SALARY transactions are explicitly logged for the month, those logged salary
 *   entries replace the baseline salary for that month (preventing double-counting).
 * - If no SALARY transaction is logged for the month, the baseline salary is preserved and
 *   additional income is added on top.
 * - Annual figures are strictly 12x the corresponding monthly figures.
 */
object IncomeCalculator {

    fun calculateMonthlyIncome(
        baselineMonthlyIncomeEur: Double,
        monthTransactions: List<FinancialTransaction>,
    ): MonthlyIncomeBreakdown {
        val safeBaseline = max(0.0, baselineMonthlyIncomeEur)
        val incomeTxs = monthTransactions.filter { it.typeEnum() == TransactionType.INCOME }

        val loggedSalary = incomeTxs
            .filter { it.categoryEnum() == TransactionCategory.SALARY }
            .sumOf { max(0.0, it.amountEur) }

        val additionalIncome = incomeTxs
            .filter { it.categoryEnum() != TransactionCategory.SALARY }
            .sumOf { max(0.0, it.amountEur) }

        val usedBaselineSalary = loggedSalary == 0.0 && safeBaseline > 0.0
        val effectiveSalary = if (loggedSalary > 0.0) loggedSalary else safeBaseline
        val effectiveMonthly = effectiveSalary + additionalIncome
        val effectiveAnnual = effectiveMonthly * 12.0

        return MonthlyIncomeBreakdown(
            baselineMonthlyIncomeEur = round2(safeBaseline),
            loggedSalaryEur = round2(loggedSalary),
            additionalIncomeEur = round2(additionalIncome),
            effectiveSalaryEur = round2(effectiveSalary),
            effectiveMonthlyIncomeEur = round2(effectiveMonthly),
            effectiveAnnualIncomeEur = round2(effectiveAnnual),
            usedBaselineSalary = usedBaselineSalary,
            loggedIncomeCount = incomeTxs.size,
        )
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
