package com.example.domain.calc

import com.example.ui.i18n.AppLanguage
import kotlin.math.abs

enum class NumericParseError {
    INVALID_FORMAT,
    AMBIGUOUS_SEPARATORS,
    NEGATIVE_NOT_ALLOWED,
    OUT_OF_RANGE,
    NOT_FINITE,
}

sealed interface ParsedNumberResult {
    data object Empty : ParsedNumberResult
    data class Valid(val value: Double) : ParsedNumberResult
    data class Invalid(val error: NumericParseError) : ParsedNumberResult

    val validOrNull: Double?
        get() = (this as? Valid)?.value

    val isError: Boolean
        get() = this is Invalid

    fun isValidOrEmpty(): Boolean = this !is Invalid
}

/**
 * Strict, locale-aware numeric parser for Spanish (`es-ES`) and English (`en`) fintech inputs.
 *
 * Supported Spanish (`ES`) examples:
 * - `260.000` -> `260000.0`
 * - `260.000,50` -> `260000.5`
 * - `2.500` -> `2500.0`
 * - `2.500,75` -> `2500.75`
 * - `2500` -> `2500.0`
 * - `2500,75` -> `2500.75`
 *
 * Supported English (`EN`) examples:
 * - `260,000` -> `260000.0`
 * - `260,000.50` -> `260000.5`
 * - `2500.75` -> `2500.75`
 *
 * Malformed or ambiguous inputs (e.g. `260.00` in ES when treated as thousands, `1,2,3`, `12..3`,
 * `260,000,50`, `1.2345` with mixed separators, `NaN`, `Infinity`, overflow) return
 * [ParsedNumberResult.Invalid] instead of silently becoming `0.0`.
 */
object LocalizedNumberParser {

    private const val MAX_INPUT_LENGTH = 24
    private const val MAX_SAFE_ABS_VALUE = 1e12

    fun parse(
        raw: String,
        language: AppLanguage,
        allowNegative: Boolean = false,
        maxAbsValue: Double = MAX_SAFE_ABS_VALUE,
    ): ParsedNumberResult {
        val cleaned = raw
            .replace("\u00A0", "")
            .replace("\u202F", "")
            .replace("€", "")
            .replace("%", "")
            .replace(" ", "")
            .trim()

        if (cleaned.isEmpty()) return ParsedNumberResult.Empty
        if (cleaned.length > MAX_INPUT_LENGTH) {
            return ParsedNumberResult.Invalid(NumericParseError.OUT_OF_RANGE)
        }

        // Reject scientific notation / NaN / Infinity / unexpected characters up front
        val isNegative = cleaned.startsWith('-')
        val unsigned = when {
            cleaned.startsWith('-') || cleaned.startsWith('+') -> cleaned.substring(1)
            else -> cleaned
        }
        if (unsigned.isEmpty()) {
            return ParsedNumberResult.Invalid(NumericParseError.INVALID_FORMAT)
        }
        if (isNegative && !allowNegative) {
            return ParsedNumberResult.Invalid(NumericParseError.NEGATIVE_NOT_ALLOWED)
        }
        if (!unsigned.all { it.isDigit() || it == '.' || it == ',' }) {
            return ParsedNumberResult.Invalid(NumericParseError.INVALID_FORMAT)
        }

        val groupingSep = if (language == AppLanguage.ES) '.' else ','
        val decimalSep = if (language == AppLanguage.ES) ',' else '.'

        val groupingCount = unsigned.count { it == groupingSep }
        val decimalCount = unsigned.count { it == decimalSep }

        // More than one decimal separator is always invalid in the active locale.
        if (decimalCount > 1) {
            return ParsedNumberResult.Invalid(NumericParseError.INVALID_FORMAT)
        }

        val normalized = when {
            // Case 1: Both grouping and decimal separators present
            groupingCount > 0 && decimalCount == 1 -> {
                val decimalIdx = unsigned.lastIndexOf(decimalSep)
                val lastGroupIdx = unsigned.lastIndexOf(groupingSep)
                if (lastGroupIdx > decimalIdx) {
                    return ParsedNumberResult.Invalid(NumericParseError.AMBIGUOUS_SEPARATORS)
                }
                val intPart = unsigned.substring(0, decimalIdx)
                val fracPart = unsigned.substring(decimalIdx + 1)
                if (fracPart.isEmpty() || !isValidGroupedInteger(intPart, groupingSep)) {
                    return ParsedNumberResult.Invalid(NumericParseError.INVALID_FORMAT)
                }
                "${intPart.replace(groupingSep.toString(), "")}.$fracPart"
            }
            // Case 2: Only decimal separator present (e.g. "2500,75" in ES or "2500.75" in EN)
            groupingCount == 0 && decimalCount == 1 -> {
                val decimalIdx = unsigned.indexOf(decimalSep)
                val intPart = unsigned.substring(0, decimalIdx)
                val fracPart = unsigned.substring(decimalIdx + 1)
                if (intPart.isEmpty() || fracPart.isEmpty()) {
                    return ParsedNumberResult.Invalid(NumericParseError.INVALID_FORMAT)
                }
                "$intPart.$fracPart"
            }
            // Case 3: Only grouping separator present (e.g. "260.000" in ES or "260,000" in EN)
            groupingCount > 0 && decimalCount == 0 -> {
                if (!isValidGroupedInteger(unsigned, groupingSep)) {
                    return ParsedNumberResult.Invalid(NumericParseError.AMBIGUOUS_SEPARATORS)
                }
                unsigned.replace(groupingSep.toString(), "")
            }
            // Case 4: Pure digits
            else -> unsigned
        }

        val parsedUnsigned = normalized.toDoubleOrNull()
            ?: return ParsedNumberResult.Invalid(NumericParseError.INVALID_FORMAT)
        val signedValue = if (isNegative) -parsedUnsigned else parsedUnsigned

        if (!signedValue.isFinite()) {
            return ParsedNumberResult.Invalid(NumericParseError.NOT_FINITE)
        }
        if (abs(signedValue) > maxAbsValue) {
            return ParsedNumberResult.Invalid(NumericParseError.OUT_OF_RANGE)
        }
        // Avoid returning -0.0
        val cleanZero = if (signedValue == 0.0) 0.0 else signedValue
        return ParsedNumberResult.Valid(cleanZero)
    }

    /**
     * Parses a strict positive integer count (e.g. emergency fund months, target months).
     */
    fun parseInt(
        raw: String,
        minValue: Int,
        maxValue: Int,
    ): ParsedNumberResult {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return ParsedNumberResult.Empty
        if (!cleaned.all { it.isDigit() }) {
            return ParsedNumberResult.Invalid(NumericParseError.INVALID_FORMAT)
        }
        val parsed = cleaned.toIntOrNull()
            ?: return ParsedNumberResult.Invalid(NumericParseError.OUT_OF_RANGE)
        if (parsed !in minValue..maxValue) {
            return ParsedNumberResult.Invalid(NumericParseError.OUT_OF_RANGE)
        }
        return ParsedNumberResult.Valid(parsed.toDouble())
    }

    /**
     * Formats an existing numeric value cleanly for editing in the active locale.
     */
    fun formatForInput(value: Double, language: AppLanguage, decimals: Int = 2): String {
        if (!value.isFinite() || value == 0.0) return "0"
        val isWhole = abs(value - value.toLong().toDouble()) < 0.0001
        val decSep = if (language == AppLanguage.ES) ',' else '.'
        val grpSep = if (language == AppLanguage.ES) '.' else ','
        val raw = if (isWhole) {
            value.toLong().toString()
        } else {
            val factor = Math.pow(10.0, decimals.toDouble())
            val rounded = Math.round(value * factor) / factor
            val str = String.format(java.util.Locale.ROOT, "%.${decimals}f", rounded)
                .trimEnd('0')
                .trimEnd('.')
            str
        }
        val parts = raw.split('.')
        val intPart = parts[0]
        val negative = intPart.startsWith('-')
        val digits = if (negative) intPart.substring(1) else intPart
        val grouped = buildString {
            if (negative) append('-')
            val len = digits.length
            digits.forEachIndexed { idx, ch ->
                append(ch)
                val remaining = len - idx - 1
                if (remaining > 0 && remaining % 3 == 0 && len >= 4) {
                    append(grpSep)
                }
            }
        }
        return if (parts.size == 2) "$grouped$decSep${parts[1]}" else grouped
    }

    /**
     * Validates strict thousands grouping: first group has 1–3 digits, all subsequent groups
     * have exactly 3 digits (e.g. `2.500`, `260.000`, `1.250.000`).
     */
    private fun isValidGroupedInteger(intPart: String, sep: Char): Boolean {
        val groups = intPart.split(sep)
        if (groups.size < 2) return false
        val first = groups.first()
        if (first.isEmpty() || first.length > 3 || !first.all { it.isDigit() }) return false
        if (groups.drop(1).any { it.length != 3 || !it.all { ch -> ch.isDigit() } }) return false
        return true
    }

    fun errorMessage(error: NumericParseError, language: AppLanguage): String = when (language) {
        AppLanguage.ES -> when (error) {
            NumericParseError.INVALID_FORMAT -> "Formato numérico no válido (ej.: 260.000,50)"
            NumericParseError.AMBIGUOUS_SEPARATORS -> "Separadores ambiguos. Usa '.' para miles y ',' para decimales (ej.: 260.000,50)"
            NumericParseError.NEGATIVE_NOT_ALLOWED -> "El valor no puede ser negativo"
            NumericParseError.OUT_OF_RANGE -> "Valor fuera del rango permitido"
            NumericParseError.NOT_FINITE -> "El valor introducido no es válido"
        }
        AppLanguage.EN -> when (error) {
            NumericParseError.INVALID_FORMAT -> "Invalid number format (e.g. 260,000.50)"
            NumericParseError.AMBIGUOUS_SEPARATORS -> "Ambiguous separators. Use ',' for thousands and '.' for decimals (e.g. 260,000.50)"
            NumericParseError.NEGATIVE_NOT_ALLOWED -> "Value cannot be negative"
            NumericParseError.OUT_OF_RANGE -> "Value is outside the allowed range"
            NumericParseError.NOT_FINITE -> "Entered value is not valid"
        }
    }
}
