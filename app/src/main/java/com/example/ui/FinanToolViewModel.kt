package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiConsentStatus
import com.example.data.ai.AiConsentStore
import com.example.data.ai.AiUsageSnapshot
import com.example.data.billing.BillingBackendClient
import com.example.data.billing.PlayBillingGateway
import com.example.data.firebase.AiChatClient
import com.example.data.firebase.FinanToolRepository
import com.example.data.firebase.FirestoreErrorKind
import com.example.data.firebase.classifyFirestoreError
import com.example.data.firebase.userFriendlyFirestoreMessage
import com.example.data.model.AiChatMessage
import com.example.data.model.CategoryBudget
import com.example.data.model.FinancialTransaction
import com.example.data.model.GoalType
import com.example.data.model.MortgageRateType
import com.example.data.model.MortgageScenario
import com.example.data.model.PlanTier
import com.example.data.model.PropertyCondition
import com.example.data.model.SavingsGoal
import com.example.data.model.SpanishRegion
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.network.AssistantCategorySummaryDto
import com.example.data.network.AssistantFinancialContextDto
import com.example.data.network.AssistantGoalSummaryDto
import com.example.data.network.AssistantMortgageSummaryDto
import com.example.domain.calc.CurrencyFormatters
import com.example.domain.calc.EmergencyFundStatus
import com.example.domain.calc.IncomeCalculator
import com.example.domain.calc.LocalizedNumberParser
import com.example.domain.calc.MonthlyIncomeBreakdown
import com.example.domain.calc.MortgageCalculationResult
import com.example.domain.calc.NumericParseError
import com.example.domain.calc.ParsedNumberResult
import com.example.domain.calc.SavingsProjectionEngine
import com.example.domain.calc.SpanishMortgageEngine
import com.example.domain.calc.SpanishTaxRules
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.FinanToolStrings
import com.example.ui.i18n.localizedLabel
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "FinanToolVM"
private const val STOP_TIMEOUT_MS = 5_000L

data class MortgageCalculatorInput(
    val label: String = "My Spanish Home",
    val propertyPriceText: String = "260.000",
    val availableSavingsText: String = "80.000",
    val downPaymentText: String = "52.000",
    val interestRateText: String = "3,1",
    val durationYears: Int = 30,
    val maxLtvPct: Double = SpanishMortgageEngine.DEFAULT_MAX_LTV_PCT,
    val rateType: MortgageRateType = MortgageRateType.FIXED,
    val region: SpanishRegion = SpanishRegion.MADRID,
    val condition: PropertyCondition = PropertyCondition.RESALE,
    val monthlyIncomeText: String = "3.400",
    val existingDebtText: String = "0",
    val youngBuyerDiscount: Boolean = false,
    val eligibilityConfirmed: Boolean = false,
    val primaryResidenceAjdConfirmed: Boolean = false,
) {
    fun propertyPriceParsed(lang: AppLanguage): ParsedNumberResult =
        LocalizedNumberParser.parse(propertyPriceText, lang, maxAbsValue = 20_000_000.0)

    fun availableSavingsParsed(lang: AppLanguage): ParsedNumberResult =
        LocalizedNumberParser.parse(availableSavingsText, lang, maxAbsValue = 20_000_000.0)

    fun downPaymentParsed(lang: AppLanguage): ParsedNumberResult =
        LocalizedNumberParser.parse(downPaymentText, lang, maxAbsValue = 20_000_000.0)

    fun interestRateParsed(lang: AppLanguage): ParsedNumberResult =
        LocalizedNumberParser.parse(interestRateText, lang, maxAbsValue = 20.0)

    fun monthlyIncomeParsed(lang: AppLanguage): ParsedNumberResult =
        LocalizedNumberParser.parse(monthlyIncomeText, lang, maxAbsValue = 1_000_000.0)

    fun existingDebtParsed(lang: AppLanguage): ParsedNumberResult =
        LocalizedNumberParser.parse(existingDebtText, lang, maxAbsValue = 1_000_000.0)

    fun hasValidationErrors(lang: AppLanguage): Boolean = listOf(
        propertyPriceParsed(lang),
        availableSavingsParsed(lang),
        downPaymentParsed(lang),
        interestRateParsed(lang),
        monthlyIncomeParsed(lang),
        existingDebtParsed(lang),
    ).any { it is ParsedNumberResult.Invalid }

    fun firstError(lang: AppLanguage): NumericParseError? = listOf(
        propertyPriceParsed(lang),
        availableSavingsParsed(lang),
        downPaymentParsed(lang),
        interestRateParsed(lang),
        monthlyIncomeParsed(lang),
        existingDebtParsed(lang),
    ).filterIsInstance<ParsedNumberResult.Invalid>().firstOrNull()?.error

    fun compute(lang: AppLanguage = AppLanguage.ES): MortgageCalculationResult {
        val price = propertyPriceParsed(lang).validOrNull ?: 0.0
        val savings = availableSavingsParsed(lang).validOrNull ?: 0.0
        val down = downPaymentParsed(lang).validOrNull ?: 0.0
        val rate = interestRateParsed(lang).validOrNull ?: 0.0
        val income = monthlyIncomeParsed(lang).validOrNull ?: 0.0
        val debt = existingDebtParsed(lang).validOrNull ?: 0.0

        return SpanishMortgageEngine.calculate(
            propertyPriceEur = price.coerceIn(0.0, 20_000_000.0),
            downPaymentEur = down.coerceIn(0.0, price.coerceAtLeast(0.0)),
            annualInterestPct = rate.coerceIn(0.0, 20.0),
            durationYears = durationYears.coerceIn(1, 40),
            region = region,
            condition = condition,
            monthlyIncomeEur = income.coerceAtLeast(0.0),
            existingDebtEur = debt.coerceAtLeast(0.0),
            youngBuyerDiscount = youngBuyerDiscount,
            eligibilityConfirmed = eligibilityConfirmed,
            primaryResidenceAjdConfirmed = primaryResidenceAjdConfirmed,
            availableSavingsEur = savings.coerceAtLeast(0.0),
            maxLtvPct = maxLtvPct.coerceIn(0.0, 100.0),
        )
    }

    /** Formats numeric inputs when switching the active application language so editing stays unambiguous. */
    fun reformattedForLanguage(from: AppLanguage, to: AppLanguage): MortgageCalculatorInput {
        if (from == to) return this
        fun convert(raw: String, maxVal: Double): String {
            val parsed = LocalizedNumberParser.parse(raw, from, maxAbsValue = maxVal)
            return if (parsed is ParsedNumberResult.Valid) {
                LocalizedNumberParser.formatForInput(parsed.value, to)
            } else {
                raw
            }
        }
        return copy(
            propertyPriceText = convert(propertyPriceText, 20_000_000.0),
            availableSavingsText = convert(availableSavingsText, 20_000_000.0),
            downPaymentText = convert(downPaymentText, 20_000_000.0),
            interestRateText = convert(interestRateText, 20.0),
            monthlyIncomeText = convert(monthlyIncomeText, 1_000_000.0),
            existingDebtText = convert(existingDebtText, 1_000_000.0),
        )
    }
}

sealed interface AiErrorKind {
    data object BackendNotConfigured : AiErrorKind
    data object EmailNotVerified : AiErrorKind
    data object Unauthorized : AiErrorKind
    data object AppCheckFailed : AiErrorKind
    data object ConsentRequired : AiErrorKind
    data object Forbidden : AiErrorKind
    data object ConflictInFlight : AiErrorKind
    data class Cooldown(val secondsLeft: Int) : AiErrorKind
    data object ServiceDisabled : AiErrorKind
    data object BadRequest : AiErrorKind
    data object NetworkError : AiErrorKind
    data object EmptyResponse : AiErrorKind
    data object Timeout : AiErrorKind
    data class Generic(val detail: String?) : AiErrorKind
    data class LimitReached(val dailyLimit: Int) : AiErrorKind

    fun resolve(strings: FinanToolStrings): String = when (this) {
        BackendNotConfigured -> strings.aiBackendNotConfiguredBody
        EmailNotVerified -> strings.aiEmailNotVerifiedError
        Unauthorized -> strings.aiUnauthorizedError
        AppCheckFailed -> strings.aiAppCheckError
        ConsentRequired -> strings.aiConsentRequiredSnack
        Forbidden -> strings.aiForbiddenError
        ConflictInFlight -> strings.aiConflictInFlightError
        is Cooldown -> strings.aiCooldownMsg(secondsLeft)
        ServiceDisabled -> strings.aiServiceDisabledBody
        BadRequest -> strings.aiBadRequestError
        NetworkError -> strings.aiNetworkError
        EmptyResponse -> strings.aiEmptyResponse
        Timeout -> strings.aiTimeoutError
        is Generic -> detail?.takeIf { it.isNotBlank() } ?: strings.aiGenericError
        is LimitReached -> strings.aiLimitReachedBody(dailyLimit)
    }
}

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val partialText: String) : AiStreamState
    data class Error(val kind: AiErrorKind) : AiStreamState
}

sealed interface SnackbarEvent {
    data object ProfileUpdated : SnackbarEvent
    data class TransactionSaved(val type: TransactionType) : SnackbarEvent
    data object TransactionRemoved : SnackbarEvent
    data class BudgetUpdated(val category: TransactionCategory) : SnackbarEvent
    data object GoalAdded : SnackbarEvent
    data class GoalDeposit(val goalName: String) : SnackbarEvent
    data object GoalDeleted : SnackbarEvent
    data object ScenarioPriceMin : SnackbarEvent
    data object ScenarioDownPaymentMax : SnackbarEvent
    data object InvalidNumericFields : SnackbarEvent
    data class ScenarioSaved(val label: String) : SnackbarEvent
    data object ScenarioRemoved : SnackbarEvent
    data class ScenarioLoaded(val label: String) : SnackbarEvent
    data object AiCleared : SnackbarEvent
    data object AiSaveFailed : SnackbarEvent
    data object AiConsentRequired : SnackbarEvent
    data object AiConsentSyncFailed : SnackbarEvent
    data class AiCooldown(val secondsLeft: Int) : SnackbarEvent
    data class AiLimitReached(val dailyLimit: Int) : SnackbarEvent
    data class FirestoreError(val kind: FirestoreErrorKind, val validationDetail: String? = null) : SnackbarEvent

    fun resolve(strings: FinanToolStrings): String = when (this) {
        ProfileUpdated -> strings.snackProfileUpdated
        is TransactionSaved -> strings.snackTxSaved(type.localizedLabel(strings))
        TransactionRemoved -> strings.snackTxRemoved
        is BudgetUpdated -> strings.snackBudgetUpdated(category.localizedLabel(strings))
        GoalAdded -> strings.snackGoalAdded
        is GoalDeposit -> strings.snackGoalDeposit(goalName)
        GoalDeleted -> strings.snackGoalDeleted
        ScenarioPriceMin -> strings.snackScenarioPriceMin
        ScenarioDownPaymentMax -> strings.snackScenarioDownPaymentMax
        InvalidNumericFields -> strings.errFixInvalidFields
        is ScenarioSaved -> strings.snackScenarioSaved(label)
        ScenarioRemoved -> strings.snackScenarioRemoved
        is ScenarioLoaded -> strings.snackScenarioLoaded(label)
        AiCleared -> strings.snackAiCleared
        AiSaveFailed -> strings.snackAiSaveFailed
        AiConsentRequired -> strings.aiConsentRequiredSnack
        AiConsentSyncFailed -> strings.aiConsentSyncFailed
        is AiCooldown -> strings.aiCooldownMsg(secondsLeft)
        is AiLimitReached -> strings.aiLimitReachedBody(dailyLimit)
        is FirestoreError -> when (kind) {
            FirestoreErrorKind.QUOTA_EXCEEDED -> strings.errQuotaExceeded
            FirestoreErrorKind.PERMISSION_DENIED -> strings.errPermissionDenied
            FirestoreErrorKind.UNAVAILABLE -> strings.errCloudUnavailable
            FirestoreErrorKind.VALIDATION -> validationDetail?.takeIf { it.isNotBlank() } ?: strings.errInvalidInput
            FirestoreErrorKind.UNKNOWN -> strings.errCloudGeneric
        }
    }
}

data class MonthlySummary(
    val monthKey: String,
    val loggedIncomeEur: Double,
    val baselineIncomeEur: Double,
    val effectiveIncomeEur: Double,
    val incomeBreakdown: MonthlyIncomeBreakdown,
    val totalExpensesEur: Double,
    val availableSavingsEur: Double,
    val effectiveAnnualIncomeEur: Double,
    val annualExpensesEur: Double,
    val annualAvailableSavingsEur: Double,
    val savingsRatePct: Double,
    val expensesByCategory: Map<TransactionCategory, Double>,
    val emergencyFund: EmergencyFundStatus,
)

class FinanToolViewModel(
    private val repository: FinanToolRepository,
    aiRepository: AiChatClient,
    val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String,
    aiUsageTracker: AiConsentStore? = null,
    billingGateway: PlayBillingGateway? = null,
    billingBackend: BillingBackendClient? = null,
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(CurrencyFormatters.currentMonthKey())
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    private val _mortgageInput = MutableStateFlow(MortgageCalculatorInput())
    val mortgageInput: StateFlow<MortgageCalculatorInput> = _mortgageInput.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<SnackbarEvent> = _snackbarEvents.asSharedFlow()

    private val aiController = AiAssistantController(
        aiClient = aiRepository,
        persistence = repository,
        consentStore = aiUsageTracker,
        scope = viewModelScope,
        onEvent = { event -> _snackbarEvents.tryEmit(event) },
    )

    private val billingController: BillingController? =
        if (billingGateway != null && billingBackend != null) {
            BillingController(
                firebaseUid = currentUserId,
                billingGateway = billingGateway,
                billingBackend = billingBackend,
                scope = viewModelScope,
                onEntitlementUpdated = { aiController.refreshUsage() },
            )
        } else {
            null
        }

    val billingState: StateFlow<BillingUiState> =
        billingController?.uiState ?: MutableStateFlow(
            BillingUiState(isBackendConfigured = billingBackend?.isConfigured == true)
        ).asStateFlow()

    val isAiBackendConfigured: Boolean
        get() = aiController.isBackendConfigured

    val aiStreamState: StateFlow<AiStreamState> = aiController.streamState
    val aiConsentState: StateFlow<AiConsentStatus> = aiController.consentState
    val aiUsageState: StateFlow<AiUsageSnapshot> = aiController.usageState
    val canRetryLastAiFailed: StateFlow<Boolean> = aiController.canRetryLastFailed

    private var hasSyncedIncomeToMortgage = false
    private var currentLanguage: AppLanguage = AppLanguage.ES

    // Two-tier error-unwrapped real-time Firestore flows
    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId)
            .toUiStateFlow("Failed to load profile")

    val transactionsState: StateFlow<UiState<List<FinancialTransaction>>> =
        repository.observeTransactions(currentUserId)
            .toUiStateFlow("Failed to load transactions")

    val budgetsState: StateFlow<UiState<List<CategoryBudget>>> =
        repository.observeBudgets(currentUserId)
            .toUiStateFlow("Failed to load budgets")

    val savingsGoalsState: StateFlow<UiState<List<SavingsGoal>>> =
        repository.observeSavingsGoals(currentUserId)
            .toUiStateFlow("Failed to load savings goals")

    val mortgageScenariosState: StateFlow<UiState<List<MortgageScenario>>> =
        repository.observeMortgageScenarios(currentUserId)
            .toUiStateFlow("Failed to load mortgage scenarios")

    val aiMessagesState: StateFlow<UiState<List<AiChatMessage>>> =
        repository.observeAiMessages(currentUserId)
            .toUiStateFlow("Failed to load AI conversation")

    val monthlySummary: StateFlow<MonthlySummary> = combine(
        _selectedMonth,
        profileState,
        transactionsState,
        savingsGoalsState,
    ) { month, profState, txState, goalsState ->
        val profile = (profState as? UiState.Success)?.data
        val allTx = (txState as? UiState.Success)?.data.orEmpty()
        val goals = (goalsState as? UiState.Success)?.data.orEmpty()
        val monthTx = allTx.filter { it.monthKey == month }

        val baselineIncome = profile?.monthlyIncomeEur ?: 0.0
        val incomeBreakdown = IncomeCalculator.calculateMonthlyIncome(
            baselineMonthlyIncomeEur = baselineIncome,
            monthTransactions = monthTx,
        )
        val effectiveIncome = incomeBreakdown.effectiveMonthlyIncomeEur
        val totalExpenses = monthTx
            .filter { it.typeEnum() == TransactionType.EXPENSE }
            .sumOf { it.amountEur }
        val availableSavings = effectiveIncome - totalExpenses
        val savingsRate = if (effectiveIncome > 0.0) {
            ((availableSavings / effectiveIncome) * 100.0).coerceIn(-100.0, 100.0)
        } else {
            0.0
        }
        val byCategory = monthTx
            .filter { it.typeEnum() == TransactionType.EXPENSE }
            .groupBy { it.categoryEnum() }
            .mapValues { (_, list) -> list.sumOf { it.amountEur } }
            .toList()
            .sortedByDescending { it.second }
            .toMap()

        val emergencySaved = goals
            .filter { it.goalTypeEnum() == GoalType.EMERGENCY_FUND }
            .sumOf { it.currentEur }
        val emergencyTargetMonths = (profile?.emergencyFundMonths ?: 6L).toInt()
        val emergencyExpenseBase = if (totalExpenses > 0.0) totalExpenses else effectiveIncome * 0.65

        if (!hasSyncedIncomeToMortgage && profile != null && profile.monthlyIncomeEur > 0.0) {
            hasSyncedIncomeToMortgage = true
            _mortgageInput.update {
                it.copy(
                    monthlyIncomeText = LocalizedNumberParser.formatForInput(profile.monthlyIncomeEur, currentLanguage),
                    region = profile.regionEnum(),
                    eligibilityConfirmed = false,
                )
            }
        }

        MonthlySummary(
            monthKey = month,
            loggedIncomeEur = incomeBreakdown.totalLoggedIncomeEur,
            baselineIncomeEur = incomeBreakdown.baselineMonthlyIncomeEur,
            effectiveIncomeEur = effectiveIncome,
            incomeBreakdown = incomeBreakdown,
            totalExpensesEur = totalExpenses,
            availableSavingsEur = availableSavings,
            effectiveAnnualIncomeEur = incomeBreakdown.effectiveAnnualIncomeEur,
            annualExpensesEur = totalExpenses * 12.0,
            annualAvailableSavingsEur = availableSavings * 12.0,
            savingsRatePct = savingsRate,
            expensesByCategory = byCategory,
            emergencyFund = SavingsProjectionEngine.calculateEmergencyFund(
                monthlyExpensesEur = emergencyExpenseBase,
                targetMonths = emergencyTargetMonths,
                currentSavedEur = emergencySaved,
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = MonthlySummary(
            monthKey = CurrencyFormatters.currentMonthKey(),
            loggedIncomeEur = 0.0,
            baselineIncomeEur = 0.0,
            effectiveIncomeEur = 0.0,
            incomeBreakdown = IncomeCalculator.calculateMonthlyIncome(0.0, emptyList()),
            totalExpensesEur = 0.0,
            availableSavingsEur = 0.0,
            effectiveAnnualIncomeEur = 0.0,
            annualExpensesEur = 0.0,
            annualAvailableSavingsEur = 0.0,
            savingsRatePct = 0.0,
            expensesByCategory = emptyMap(),
            emergencyFund = SavingsProjectionEngine.calculateEmergencyFund(0.0, 6, 0.0),
        ),
    )

    init {
        viewModelScope.launch {
            val result = repository.ensureProfileInitialized(initialDisplayName, initialEmail)
            result.onFailure { emitFirestoreError(it) }
        }
    }

    fun syncLanguage(language: AppLanguage) {
        if (currentLanguage != language) {
            val previous = currentLanguage
            currentLanguage = language
            _mortgageInput.update { it.reformattedForLanguage(previous, language) }
        }
    }

    // --- Month Selection ---

    fun shiftMonth(delta: Int) {
        _selectedMonth.update { CurrencyFormatters.shiftMonthKey(it, delta) }
    }

    // --- Profile ---

    fun updateProfile(
        displayName: String,
        monthlyIncomeEur: Double,
        region: SpanishRegion,
        emergencyFundMonths: Int,
    ) {
        viewModelScope.launch {
            repository.updateProfile(displayName, monthlyIncomeEur, region, emergencyFundMonths)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent.ProfileUpdated) }
                .onFailure { emitFirestoreError(it) }
        }
    }

    // --- Transactions & Budgets ---

    fun addTransaction(
        title: String,
        amountEur: Double,
        type: TransactionType,
        category: TransactionCategory,
        note: String,
        monthKey: String = _selectedMonth.value,
    ) {
        viewModelScope.launch {
            val tx = FinancialTransaction(
                title = title,
                amountEur = amountEur,
                type = type.name,
                category = category.name,
                monthKey = monthKey,
                note = note,
            )
            repository.addTransaction(tx)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent.TransactionSaved(type)) }
                .onFailure { emitFirestoreError(it) }
        }
    }

    fun deleteTransaction(txId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(txId)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent.TransactionRemoved) }
                .onFailure { emitFirestoreError(it) }
        }
    }

    fun setBudget(category: TransactionCategory, limitEur: Double) {
        viewModelScope.launch {
            val budget = CategoryBudget(
                category = category.name,
                monthKey = _selectedMonth.value,
                limitEur = limitEur,
            )
            repository.upsertBudget(budget)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent.BudgetUpdated(category)) }
                .onFailure { emitFirestoreError(it) }
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
                .onFailure { emitFirestoreError(it) }
        }
    }

    // --- Savings Goals ---

    fun addSavingsGoal(
        name: String,
        goalType: GoalType,
        targetEur: Double,
        currentEur: Double,
        monthlyContributionEur: Double,
        expectedAnnualReturnPct: Double,
        targetMonths: Int,
    ) {
        viewModelScope.launch {
            val goal = SavingsGoal(
                name = name,
                goalType = goalType.name,
                targetEur = targetEur,
                currentEur = currentEur,
                monthlyContributionEur = monthlyContributionEur,
                expectedAnnualReturnPct = expectedAnnualReturnPct,
                targetMonths = targetMonths.toLong(),
            )
            repository.addSavingsGoal(goal)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent.GoalAdded) }
                .onFailure { emitFirestoreError(it) }
        }
    }

    fun addContributionToGoal(goal: SavingsGoal, addedEur: Double) {
        if (addedEur <= 0.0 || !addedEur.isFinite()) return
        viewModelScope.launch {
            val updated = goal.copy(currentEur = (goal.currentEur + addedEur).coerceAtMost(10_000_000.0))
            repository.updateSavingsGoal(updated)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent.GoalDeposit(goal.name)) }
                .onFailure { emitFirestoreError(it) }
        }
    }

    fun deleteSavingsGoal(goalId: String) {
        viewModelScope.launch {
            repository.deleteSavingsGoal(goalId)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent.GoalDeleted) }
                .onFailure { emitFirestoreError(it) }
        }
    }

    // --- Mortgage Calculator ---

    fun updateMortgageInput(transform: (MortgageCalculatorInput) -> MortgageCalculatorInput) {
        _mortgageInput.update { current ->
            val next = transform(current)
            val regionChanged = next.region != current.region
            val discountDisabled = !next.youngBuyerDiscount
            val noReducedAvailable = SpanishTaxRules.ruleFor(next.region).reducedResaleRule == null
            val clearedReduced = if (regionChanged || discountDisabled || noReducedAvailable) {
                next.copy(eligibilityConfirmed = false)
            } else {
                next
            }
            val noPrimaryAjd = SpanishTaxRules.ruleFor(clearedReduced.region).primaryResidenceAjdRule == null
            if (regionChanged || noPrimaryAjd) {
                clearedReduced.copy(primaryResidenceAjdConfirmed = false)
            } else {
                clearedReduced
            }
        }
    }

    fun saveCurrentMortgageScenario(customLabel: String? = null) {
        val input = _mortgageInput.value
        val lang = currentLanguage
        if (input.hasValidationErrors(lang)) {
            _snackbarEvents.tryEmit(SnackbarEvent.InvalidNumericFields)
            return
        }
        val propertyPrice = input.propertyPriceParsed(lang).validOrNull ?: 0.0
        val downPayment = input.downPaymentParsed(lang).validOrNull ?: 0.0
        val interestRate = input.interestRateParsed(lang).validOrNull ?: 0.0
        val monthlyIncome = input.monthlyIncomeParsed(lang).validOrNull ?: 0.0
        val existingDebt = input.existingDebtParsed(lang).validOrNull ?: 0.0

        val label = customLabel?.trim().takeIf { !it.isNullOrBlank() }
            ?: input.label.trim().ifBlank { "${input.region.displayName} ${input.interestRateText}%" }
        if (propertyPrice < 10_000.0) {
            _snackbarEvents.tryEmit(SnackbarEvent.ScenarioPriceMin)
            return
        }
        if (downPayment > propertyPrice) {
            _snackbarEvents.tryEmit(SnackbarEvent.ScenarioDownPaymentMax)
            return
        }
        val canApplyReduced = input.condition == PropertyCondition.RESALE &&
            input.youngBuyerDiscount &&
            input.eligibilityConfirmed &&
            SpanishTaxRules.ruleFor(input.region).reducedResaleRule != null

        viewModelScope.launch {
            val scenario = MortgageScenario(
                label = label,
                propertyPriceEur = propertyPrice,
                downPaymentEur = downPayment,
                annualInterestPct = interestRate.coerceIn(0.0, 20.0),
                durationYears = input.durationYears.toLong(),
                rateType = input.rateType.name,
                region = input.region.name,
                propertyCondition = input.condition.name,
                monthlyIncomeEur = monthlyIncome.coerceAtLeast(0.0),
                existingDebtEur = existingDebt.coerceAtLeast(0.0),
                youngBuyerDiscount = canApplyReduced,
            )
            repository.saveMortgageScenario(scenario)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent.ScenarioSaved(label)) }
                .onFailure { emitFirestoreError(it) }
        }
    }

    fun deleteMortgageScenario(scenarioId: String) {
        viewModelScope.launch {
            repository.deleteMortgageScenario(scenarioId)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent.ScenarioRemoved) }
                .onFailure { emitFirestoreError(it) }
        }
    }

    fun loadScenarioIntoCalculator(scenario: MortgageScenario) {
        val lang = currentLanguage
        val impliedCosts = SpanishMortgageEngine.estimatePurchaseCosts(
            propertyPriceEur = scenario.propertyPriceEur,
            region = scenario.regionEnum(),
            condition = scenario.conditionEnum(),
            youngBuyerDiscount = scenario.youngBuyerDiscount,
            eligibilityConfirmed = scenario.youngBuyerDiscount,
        )
        val impliedSavings = scenario.downPaymentEur + impliedCosts.totalExpensesEur
        _mortgageInput.value = MortgageCalculatorInput(
            label = scenario.label,
            propertyPriceText = LocalizedNumberParser.formatForInput(scenario.propertyPriceEur, lang),
            availableSavingsText = LocalizedNumberParser.formatForInput(impliedSavings, lang),
            downPaymentText = LocalizedNumberParser.formatForInput(scenario.downPaymentEur, lang),
            interestRateText = LocalizedNumberParser.formatForInput(scenario.annualInterestPct, lang),
            durationYears = scenario.durationYears.toInt(),
            rateType = scenario.rateTypeEnum(),
            region = scenario.regionEnum(),
            condition = scenario.conditionEnum(),
            monthlyIncomeText = LocalizedNumberParser.formatForInput(scenario.monthlyIncomeEur, lang),
            existingDebtText = LocalizedNumberParser.formatForInput(scenario.existingDebtEur, lang),
            youngBuyerDiscount = scenario.youngBuyerDiscount,
            eligibilityConfirmed = scenario.youngBuyerDiscount,
        )
        _snackbarEvents.tryEmit(SnackbarEvent.ScenarioLoaded(scenario.label))
    }

    // --- AI Consent (RGPD) & Backend Financial Assistant ---

    fun refreshAiUsage() {
        aiController.refreshUsage()
    }

    fun setAiConsent(accepted: Boolean) {
        aiController.setConsent(accepted)
    }

    fun sendAiMessage(
        prompt: String,
        contextTag: String = "GENERAL",
        languageCode: String = "es",
    ) {
        val currentHistory = (aiMessagesState.value as? UiState.Success)?.data.orEmpty()
        aiController.sendMessage(
            prompt = prompt,
            contextTag = contextTag,
            languageCode = languageCode,
            historyMessages = currentHistory,
            financialContext = buildFinancialContextPayload(),
        )
    }

    fun retryLastFailedAiMessage() {
        val currentHistory = (aiMessagesState.value as? UiState.Success)?.data.orEmpty()
        aiController.retryLastFailed(
            historyMessages = currentHistory,
            financialContext = buildFinancialContextPayload(),
        )
    }

    fun dismissAiError() {
        aiController.dismissError()
    }

    fun clearAiConversation() {
        val ids = (aiMessagesState.value as? UiState.Success)?.data?.map { it.id }.orEmpty()
        aiController.clearConversation(ids)
    }

    private fun emitFirestoreError(error: Throwable) {
        val kind = classifyFirestoreError(error)
        val detail = if (kind == FirestoreErrorKind.VALIDATION) error.localizedMessage else null
        _snackbarEvents.tryEmit(SnackbarEvent.FirestoreError(kind, detail))
    }

    /**
     * Strictly minimized financial context payload sent to the backend.
     * Deliberately excludes email, displayName, userId, merchant titles, personal notes, and custom labels.
     */
    private fun buildFinancialContextPayload(): AssistantFinancialContextDto {
        val profile = (profileState.value as? UiState.Success)?.data
        val summary = monthlySummary.value
        val goals = (savingsGoalsState.value as? UiState.Success)?.data.orEmpty()
        val scenarios = (mortgageScenariosState.value as? UiState.Success)?.data.orEmpty()
        return AssistantFinancialContextDto(
            monthKey = summary.monthKey,
            region = (profile?.regionEnum() ?: _mortgageInput.value.region).name,
            monthlyNetIncomeEur = summary.effectiveIncomeEur,
            baselineIncomeEur = summary.incomeBreakdown.effectiveSalaryEur,
            additionalIncomeEur = summary.incomeBreakdown.additionalIncomeEur,
            monthlyExpensesEur = summary.totalExpensesEur,
            availableSavingsEur = summary.availableSavingsEur,
            savingsRatePct = summary.savingsRatePct,
            topCategories = summary.expensesByCategory.entries.take(4).map { (cat, amt) ->
                AssistantCategorySummaryDto(categoryCode = cat.name, amountEur = amt)
            },
            goalsSummary = goals.take(4).map { goal ->
                AssistantGoalSummaryDto(
                    goalType = goal.goalTypeEnum().name,
                    savedEur = goal.currentEur,
                    targetEur = goal.targetEur,
                    monthlyContributionEur = goal.monthlyContributionEur,
                )
            },
            mortgageScenariosSummary = scenarios.take(4).map { scenario ->
                val calc = SpanishMortgageEngine.calculate(scenario)
                AssistantMortgageSummaryDto(
                    region = scenario.regionEnum().name,
                    propertyPriceEur = scenario.propertyPriceEur,
                    annualInterestPct = scenario.annualInterestPct,
                    durationYears = scenario.durationYears.toInt(),
                    rateType = scenario.rateTypeEnum().name,
                    monthlyPaymentEur = calc.monthlyPaymentEur,
                    debtToIncomePct = calc.debtToIncomePct,
                )
            },
        )
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackMessage: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "$fallbackMessage: ${rootError.javaClass.simpleName}")
                emit(UiState.Error(userFriendlyFirestoreMessage(rootError)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    // --- Google Play Billing (Sprint 4B-2) ---

    fun refreshBilling() {
        billingController?.refreshAll()
    }

    fun selectBillingBasePlan(basePlanId: String) {
        billingController?.selectBasePlan(basePlanId)
    }

    fun launchPremiumPurchase(activity: android.app.Activity) {
        billingController?.launchSelectedPurchase(activity)
    }

    fun restorePurchases() {
        billingController?.restorePurchases()
    }

    fun retryPendingBillingVerification() {
        billingController?.retryPendingVerification()
    }

    fun dismissBillingFeedback() {
        billingController?.dismissFeedback()
    }

    override fun onCleared() {
        super.onCleared()
        billingController?.release()
    }
}
