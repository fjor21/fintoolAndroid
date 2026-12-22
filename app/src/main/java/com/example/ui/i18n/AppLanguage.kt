package com.example.ui.i18n

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.GoalType
import com.example.data.model.MortgageRateType
import com.example.data.model.PlanTier
import com.example.data.model.PropertyCondition
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.domain.calc.AffordabilityStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.finanToolDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "finantool_prefs"
)

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val shortCode: String,
) {
    ES(code = "es", nativeName = "Español", shortCode = "ES"),
    EN(code = "en", nativeName = "English", shortCode = "EN");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ES
    }
}

class LanguagePreferences(private val context: Context) {
    private val keyLanguage = stringPreferencesKey("app_language")

    val languageFlow: Flow<AppLanguage> = context.finanToolDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[keyLanguage])
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.finanToolDataStore.edit { prefs ->
            prefs[keyLanguage] = language.code
        }
    }
}

val LocalAppLanguage = compositionLocalOf { AppLanguage.ES }
val LocalStrings = compositionLocalOf<FinanToolStrings> { SpanishStrings }

fun stringsFor(language: AppLanguage): FinanToolStrings = when (language) {
    AppLanguage.ES -> SpanishStrings
    AppLanguage.EN -> EnglishStrings
}

fun formatMonthLabel(monthKey: String, language: AppLanguage): String {
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return monthKey
    val month = parts.getOrNull(1)?.toIntOrNull() ?: return monthKey
    val names = if (language == AppLanguage.ES) {
        listOf("Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic")
    } else {
        listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    }
    return "${names.getOrElse(month - 1) { "?" }} $year"
}

fun PlanTier.localizedName(s: FinanToolStrings): String = when (this) {
    PlanTier.FREE -> s.planFreeName
    PlanTier.PREMIUM -> s.planPremiumName
    PlanTier.HOMEBUYER_KIT -> s.planKitName
    PlanTier.BUNDLE -> s.planBundleName
}

fun TransactionType.localizedLabel(s: FinanToolStrings): String = when (this) {
    TransactionType.INCOME -> s.txTypeIncome
    TransactionType.EXPENSE -> s.txTypeExpense
}

fun TransactionCategory.localizedLabel(s: FinanToolStrings): String = when (this) {
    TransactionCategory.SALARY -> s.catSalary
    TransactionCategory.FREELANCE -> s.catFreelance
    TransactionCategory.RENTAL_INCOME -> s.catRental
    TransactionCategory.INVESTMENTS -> s.catInvestments
    TransactionCategory.OTHER_INCOME -> s.catOtherIncome
    TransactionCategory.HOUSING -> s.catHousing
    TransactionCategory.GROCERIES -> s.catGroceries
    TransactionCategory.TRANSPORT -> s.catTransport
    TransactionCategory.DINING -> s.catDining
    TransactionCategory.UTILITIES -> s.catUtilities
    TransactionCategory.HEALTH -> s.catHealth
    TransactionCategory.ENTERTAINMENT -> s.catEntertainment
    TransactionCategory.SHOPPING -> s.catShopping
    TransactionCategory.SUBSCRIPTIONS -> s.catSubscriptions
    TransactionCategory.EDUCATION -> s.catEducation
    TransactionCategory.SAVINGS_TRANSFER -> s.catSavingsTransfer
    TransactionCategory.OTHER_EXPENSE -> s.catOtherExpense
}

fun GoalType.localizedLabel(s: FinanToolStrings): String = when (this) {
    GoalType.EMERGENCY_FUND -> s.goalEmergency
    GoalType.HOME_DEPOSIT -> s.goalHomeDeposit
    GoalType.TRAVEL -> s.goalTravel
    GoalType.RETIREMENT -> s.goalRetirement
    GoalType.EDUCATION -> s.goalEducation
    GoalType.CUSTOM -> s.goalCustom
}

fun MortgageRateType.localizedLabel(s: FinanToolStrings): String = when (this) {
    MortgageRateType.FIXED -> s.rateFixed
    MortgageRateType.VARIABLE -> s.rateVariable
    MortgageRateType.MIXED -> s.rateMixed
}

fun PropertyCondition.localizedLabel(s: FinanToolStrings): String = when (this) {
    PropertyCondition.RESALE -> s.condResale
    PropertyCondition.NEW_BUILD -> s.condNewBuild
}

fun AffordabilityStatus.localizedLabel(s: FinanToolStrings): String = when (this) {
    AffordabilityStatus.COMFORTABLE -> s.affordComfortable
    AffordabilityStatus.CAUTION -> s.affordCaution
    AffordabilityStatus.STRETCHED -> s.affordStretched
    AffordabilityStatus.UNKNOWN -> s.affordUnknown
}
