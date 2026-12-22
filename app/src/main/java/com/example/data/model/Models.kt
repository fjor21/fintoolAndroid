package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// --- Enums ---

enum class PlanTier(val displayName: String, val priceLabel: String) {
    FREE("Free", "€0"),
    PREMIUM("Premium", "€7.99/mo"),
    HOMEBUYER_KIT("Homebuyer Kit", "€29.99 once"),
    BUNDLE("Premium + Kit", "Active"),
}

enum class TransactionType(val label: String) {
    INCOME("Income"),
    EXPENSE("Expense"),
}

enum class TransactionCategory(
    val label: String,
    val type: TransactionType,
    val colorHex: Long,
) {
    // Income
    SALARY("Salary", TransactionType.INCOME, 0xFF059669),
    FREELANCE("Freelance", TransactionType.INCOME, 0xFF10B981),
    RENTAL_INCOME("Rental", TransactionType.INCOME, 0xFF0284C7),
    INVESTMENTS("Investments", TransactionType.INCOME, 0xFF4F46E5),
    OTHER_INCOME("Other income", TransactionType.INCOME, 0xFF0D9488),

    // Expense
    HOUSING("Housing", TransactionType.EXPENSE, 0xFF0B1528),
    GROCERIES("Groceries", TransactionType.EXPENSE, 0xFF059669),
    TRANSPORT("Transport", TransactionType.EXPENSE, 0xFF0284C7),
    DINING("Dining", TransactionType.EXPENSE, 0xFFD97706),
    UTILITIES("Utilities", TransactionType.EXPENSE, 0xFF475569),
    HEALTH("Health", TransactionType.EXPENSE, 0xFFDC2626),
    ENTERTAINMENT("Leisure", TransactionType.EXPENSE, 0xFF7C3AED),
    SHOPPING("Shopping", TransactionType.EXPENSE, 0xFFDB2777),
    SUBSCRIPTIONS("Subscriptions", TransactionType.EXPENSE, 0xFF4F46E5),
    EDUCATION("Education", TransactionType.EXPENSE, 0xFF0891B2),
    SAVINGS_TRANSFER("Savings", TransactionType.EXPENSE, 0xFF10B981),
    OTHER_EXPENSE("Other", TransactionType.EXPENSE, 0xFF64748B);

    companion object {
        fun fromRaw(raw: String?): TransactionCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER_EXPENSE

        val incomeCategories: List<TransactionCategory>
            get() = entries.filter { it.type == TransactionType.INCOME }

        val expenseCategories: List<TransactionCategory>
            get() = entries.filter { it.type == TransactionType.EXPENSE }
    }
}

enum class GoalType(val label: String) {
    EMERGENCY_FUND("Emergency Fund"),
    HOME_DEPOSIT("Home Deposit"),
    TRAVEL("Travel"),
    RETIREMENT("Retirement"),
    EDUCATION("Education"),
    CUSTOM("Custom");

    companion object {
        fun fromRaw(raw: String?): GoalType =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class MortgageRateType(val label: String) {
    FIXED("Fixed"),
    VARIABLE("Variable"),
    MIXED("Mixed");

    companion object {
        fun fromRaw(raw: String?): MortgageRateType =
            entries.firstOrNull { it.name == raw } ?: FIXED
    }
}

enum class PropertyCondition(val label: String) {
    RESALE("Resale (ITP)"),
    NEW_BUILD("New Build (IVA/IGIC)");

    companion object {
        fun fromRaw(raw: String?): PropertyCondition =
            entries.firstOrNull { it.name == raw } ?: RESALE
    }
}

enum class SpanishRegion(
    val displayName: String,
    val itpStandardPct: Double,
    val itpYoungReducedPct: Double,
    val ajdPct: Double,
    val newBuildVatPct: Double = 10.0, // 7.0% IGIC in Canarias
) {
    MADRID("Madrid", itpStandardPct = 6.0, itpYoungReducedPct = 6.0, ajdPct = 0.75),
    CATALUNYA("Cataluña", itpStandardPct = 10.0, itpYoungReducedPct = 5.0, ajdPct = 1.5),
    ANDALUCIA("Andalucía", itpStandardPct = 7.0, itpYoungReducedPct = 3.5, ajdPct = 1.2),
    VALENCIA("Com. Valenciana", itpStandardPct = 10.0, itpYoungReducedPct = 8.0, ajdPct = 1.5),
    PAIS_VASCO("País Vasco", itpStandardPct = 4.0, itpYoungReducedPct = 2.5, ajdPct = 0.5),
    GALICIA("Galicia", itpStandardPct = 8.0, itpYoungReducedPct = 3.0, ajdPct = 1.5),
    CASTILLA_LEON("Castilla y León", itpStandardPct = 8.0, itpYoungReducedPct = 4.0, ajdPct = 1.5),
    CASTILLA_LA_MANCHA("Castilla-La Mancha", itpStandardPct = 9.0, itpYoungReducedPct = 5.0, ajdPct = 1.5),
    CANARIAS("Canarias", itpStandardPct = 6.5, itpYoungReducedPct = 4.0, ajdPct = 1.0, newBuildVatPct = 7.0),
    BALEARES("Illes Balears", itpStandardPct = 8.0, itpYoungReducedPct = 4.0, ajdPct = 1.5),
    ARAGON("Aragón", itpStandardPct = 8.0, itpYoungReducedPct = 5.0, ajdPct = 1.5),
    ASTURIAS("Asturias", itpStandardPct = 8.0, itpYoungReducedPct = 4.0, ajdPct = 1.2),
    MURCIA("Murcia", itpStandardPct = 7.75, itpYoungReducedPct = 3.0, ajdPct = 1.5),
    NAVARRA("Navarra", itpStandardPct = 6.0, itpYoungReducedPct = 5.0, ajdPct = 0.5),
    CANTABRIA("Cantabria", itpStandardPct = 9.0, itpYoungReducedPct = 4.0, ajdPct = 1.5),
    EXTREMADURA("Extremadura", itpStandardPct = 8.0, itpYoungReducedPct = 7.0, ajdPct = 1.5),
    LA_RIOJA("La Rioja", itpStandardPct = 7.0, itpYoungReducedPct = 5.0, ajdPct = 1.0),
    CEUTA("Ceuta", itpStandardPct = 3.0, itpYoungReducedPct = 3.0, ajdPct = 0.25, newBuildVatPct = 0.5),
    MELILLA("Melilla", itpStandardPct = 3.0, itpYoungReducedPct = 3.0, ajdPct = 0.25, newBuildVatPct = 4.0);

    companion object {
        fun fromRaw(raw: String?): SpanishRegion =
            entries.firstOrNull { it.name == raw } ?: MADRID
    }
}

// --- Firestore Models (@Keep + @IgnoreExtraProperties + @DocumentId + defaults) ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val monthlyIncomeEur: Double = 0.0,
    val preferredRegion: String = SpanishRegion.MADRID.name,
    val planTier: String = PlanTier.FREE.name,
    val emergencyFundMonths: Long = 6L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun regionEnum(): SpanishRegion = SpanishRegion.fromRaw(preferredRegion)
    fun planTierEnum(): PlanTier = PlanTier.entries.firstOrNull { it.name == planTier } ?: PlanTier.FREE

    fun toCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
        put("userId", uid)
        put("displayName", displayName.trim().take(100).ifBlank { "FinanTool User" })
        if (email.isNotBlank()) put("email", email.trim().take(200))
        put("monthlyIncomeEur", monthlyIncomeEur.coerceIn(0.0, 1_000_000.0))
        put("preferredRegion", regionEnum().name)
        put("planTier", PlanTier.FREE.name) // Server-verified upgrades only
        put("emergencyFundMonths", emergencyFundMonths.coerceIn(1L, 24L))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class FinancialTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amountEur: Double = 0.0,
    val type: String = TransactionType.EXPENSE.name,
    val category: String = TransactionCategory.OTHER_EXPENSE.name,
    val monthKey: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun typeEnum(): TransactionType =
        TransactionType.entries.firstOrNull { it.name == type } ?: TransactionType.EXPENSE

    fun categoryEnum(): TransactionCategory = TransactionCategory.fromRaw(category)

    fun toCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
        put("userId", uid)
        put("title", title.trim().take(120))
        put("amountEur", amountEur)
        put("type", typeEnum().name)
        put("category", categoryEnum().name)
        put("monthKey", monthKey)
        if (note.isNotBlank()) put("note", note.trim().take(300))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class CategoryBudget(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = TransactionCategory.GROCERIES.name,
    val monthKey: String = "",
    val limitEur: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun categoryEnum(): TransactionCategory = TransactionCategory.fromRaw(category)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "category" to categoryEnum().name,
        "monthKey" to monthKey,
        "limitEur" to limitEur,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class SavingsGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val goalType: String = GoalType.CUSTOM.name,
    val targetEur: Double = 0.0,
    val currentEur: Double = 0.0,
    val monthlyContributionEur: Double = 0.0,
    val expectedAnnualReturnPct: Double = 0.0,
    val targetMonths: Long = 12L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun goalTypeEnum(): GoalType = GoalType.fromRaw(goalType)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to name.trim().take(80),
        "goalType" to goalTypeEnum().name,
        "targetEur" to targetEur,
        "currentEur" to currentEur,
        "monthlyContributionEur" to monthlyContributionEur,
        "expectedAnnualReturnPct" to expectedAnnualReturnPct,
        "targetMonths" to targetMonths.coerceIn(1L, 600L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class MortgageScenario(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val propertyPriceEur: Double = 250000.0,
    val downPaymentEur: Double = 50000.0,
    val annualInterestPct: Double = 3.1,
    val durationYears: Long = 30L,
    val rateType: String = MortgageRateType.FIXED.name,
    val region: String = SpanishRegion.MADRID.name,
    val propertyCondition: String = PropertyCondition.RESALE.name,
    val monthlyIncomeEur: Double = 3200.0,
    val existingDebtEur: Double = 0.0,
    val youngBuyerDiscount: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun rateTypeEnum(): MortgageRateType = MortgageRateType.fromRaw(rateType)
    fun regionEnum(): SpanishRegion = SpanishRegion.fromRaw(region)
    fun conditionEnum(): PropertyCondition = PropertyCondition.fromRaw(propertyCondition)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "label" to label.trim().take(80),
        "propertyPriceEur" to propertyPriceEur,
        "downPaymentEur" to downPaymentEur,
        "annualInterestPct" to annualInterestPct,
        "durationYears" to durationYears.coerceIn(1L, 40L),
        "rateType" to rateTypeEnum().name,
        "region" to regionEnum().name,
        "propertyCondition" to conditionEnum().name,
        "monthlyIncomeEur" to monthlyIncomeEur,
        "existingDebtEur" to existingDebtEur,
        "youngBuyerDiscount" to youngBuyerDiscount,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class AiChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val content: String = "",
    val contextTag: String = "GENERAL",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
        put("userId", uid)
        put("role", if (role == "MODEL") "MODEL" else "USER")
        put("content", content.trim().take(12_000))
        if (contextTag.isNotBlank()) put("contextTag", contextTag.trim().take(40))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
