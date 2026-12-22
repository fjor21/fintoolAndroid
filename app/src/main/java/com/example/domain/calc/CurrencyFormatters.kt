package com.example.domain.calc

import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

object CurrencyFormatters {
    private val esLocale = Locale("es", "ES")

    fun formatEur(amount: Double, decimals: Int = 2): String {
        val formatter = NumberFormat.getCurrencyInstance(esLocale).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        return formatter.format(amount)
    }

    fun formatEurWhole(amount: Double): String = formatEur(amount, decimals = 0)

    fun formatCompactEur(amount: Double): String {
        val absVal = abs(amount)
        val sign = if (amount < 0) "-" else ""
        return when {
            absVal >= 1_000_000 -> String.format(esLocale, "%s%.1fM €", sign, absVal / 1_000_000.0)
            absVal >= 1_000 -> String.format(esLocale, "%s%.0fk €", sign, absVal / 1_000.0)
            else -> formatEurWhole(amount)
        }
    }

    fun formatPercent(pct: Double, decimals: Int = 1): String =
        String.format(esLocale, "%.${decimals}f%%", pct)

    fun currentMonthKey(): String {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "%04d-%02d", year, month)
    }

    fun shiftMonthKey(monthKey: String, deltaMonths: Int): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return currentMonthKey()
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun formatMonthLabel(monthKey: String): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return monthKey
        val month = parts.getOrNull(1)?.toIntOrNull() ?: return monthKey
        val monthNames = listOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
        return "${monthNames.getOrElse(month - 1) { "?" }} $year"
    }
}
