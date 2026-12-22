package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.AiAssistantRepository
import com.example.data.firebase.FinanToolRepository
import com.example.data.firebase.userFriendlyFirestoreMessage
import com.example.data.model.AiChatMessage
import com.example.data.model.CategoryBudget
import com.example.data.model.FinancialTransaction
import com.example.data.model.GoalType
import com.example.data.model.MortgageRateType
import com.example.data.model.MortgageScenario
import com.example.data.model.PropertyCondition
import com.example.data.model.SavingsGoal
import com.example.data.model.SpanishRegion
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.domain.calc.CurrencyFormatters
import com.example.domain.calc.EmergencyFundStatus
import com.example.domain.calc.MortgageCalculationResult
import com.example.domain.calc.SavingsProjectionEngine
import com.example.domain.calc.SpanishMortgageEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "FinanToolVM"
private const val STOP_TIMEOUT_MS = 5_000L

data class MortgageCalculatorInput(
    val label: String = "My Spanish Home",
    val propertyPriceText: String = "260000",
    val downPaymentText: String = "52000",
    val interestRateText: String = "3.1",
    val durationYears: Int = 30,
    val rateType: MortgageRateType = MortgageRateType.FIXED,
    val region: SpanishRegion = SpanishRegion.MADRID,
    val condition: PropertyCondition = PropertyCondition.RESALE,
    val monthlyIncomeText: String = "3400",
    val existingDebtText: String = "0",
    val youngBuyerDiscount: Boolean = false,
) {
    val propertyPrice: Double get() = propertyPriceText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val downPayment: Double get() = downPaymentText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val interestRate: Double get() = interestRateText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val monthlyIncome: Double get() = monthlyIncomeText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val existingDebt: Double get() = existingDebtText.replace(",", ".").toDoubleOrNull() ?: 0.0

    fun compute(): MortgageCalculationResult = SpanishMortgageEngine.calculate(
        propertyPriceEur = propertyPrice.coerceIn(0.0, 20_000_000.0),
        downPaymentEur = downPayment.coerceIn(0.0, propertyPrice.coerceAtLeast(0.0)),
        annualInterestPct = interestRate.coerceIn(0.0, 20.0),
        durationYears = durationYears.coerceIn(1, 40),
        region = region,
        condition = condition,
        monthlyIncomeEur = monthlyIncome.coerceAtLeast(0.0),
        existingDebtEur = existingDebt.coerceAtLeast(0.0),
        youngBuyerDiscount = youngBuyerDiscount,
    )
}

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val partialText: String) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

data class MonthlySummary(
    val monthKey: String,
    val loggedIncomeEur: Double,
    val baselineIncomeEur: Double,
    val effectiveIncomeEur: Double,
    val totalExpensesEur: Double,
    val availableSavingsEur: Double,
    val savingsRatePct: Double,
    val expensesByCategory: Map<TransactionCategory, Double>,
    val emergencyFund: EmergencyFundStatus,
)

class FinanToolViewModel(
    private val repository: FinanToolRepository,
    private val aiRepository: AiAssistantRepository,
    val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String,
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(CurrencyFormatters.currentMonthKey())
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    private val _mortgageInput = MutableStateFlow(MortgageCalculatorInput())
    val mortgageInput: StateFlow<MortgageCalculatorInput> = _mortgageInput.asStateFlow()

    private val _aiStreamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val aiStreamState: StateFlow<AiStreamState> = _aiStreamState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private var hasSyncedIncomeToMortgage = false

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

        val loggedIncome = monthTx
            .filter { it.typeEnum() == TransactionType.INCOME }
            .sumOf { it.amountEur }
        val baselineIncome = profile?.monthlyIncomeEur ?: 0.0
        val effectiveIncome = if (loggedIncome > 0.0) loggedIncome else baselineIncome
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
                    monthlyIncomeText = profile.monthlyIncomeEur.toInt().toString(),
                    region = profile.regionEnum(),
                )
            }
        }

        MonthlySummary(
            monthKey = month,
            loggedIncomeEur = loggedIncome,
            baselineIncomeEur = baselineIncome,
            effectiveIncomeEur = effectiveIncome,
            totalExpensesEur = totalExpenses,
            availableSavingsEur = availableSavings,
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
            totalExpensesEur = 0.0,
            availableSavingsEur = 0.0,
            savingsRatePct = 0.0,
            expensesByCategory = emptyMap(),
            emergencyFund = SavingsProjectionEngine.calculateEmergencyFund(0.0, 6, 0.0),
        ),
    )

    init {
        viewModelScope.launch {
            val result = repository.ensureProfileInitialized(initialDisplayName, initialEmail)
            result.onFailure {
                _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it))
            }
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
                .onSuccess { _snackbarMessages.tryEmit("Profile updated.") }
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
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
                .onSuccess { _snackbarMessages.tryEmit("${type.label} saved.") }
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
        }
    }

    fun deleteTransaction(txId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(txId)
                .onSuccess { _snackbarMessages.tryEmit("Transaction removed.") }
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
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
                .onSuccess { _snackbarMessages.tryEmit("Budget updated for ${category.label}.") }
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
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
                .onSuccess { _snackbarMessages.tryEmit("Savings goal added.") }
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
        }
    }

    fun addContributionToGoal(goal: SavingsGoal, addedEur: Double) {
        if (addedEur <= 0.0) return
        viewModelScope.launch {
            val updated = goal.copy(currentEur = (goal.currentEur + addedEur).coerceAtMost(10_000_000.0))
            repository.updateSavingsGoal(updated)
                .onSuccess { _snackbarMessages.tryEmit("Contribution added to ${goal.name}.") }
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
        }
    }

    fun deleteSavingsGoal(goalId: String) {
        viewModelScope.launch {
            repository.deleteSavingsGoal(goalId)
                .onSuccess { _snackbarMessages.tryEmit("Goal deleted.") }
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
        }
    }

    // --- Mortgage Calculator ---

    fun updateMortgageInput(transform: (MortgageCalculatorInput) -> MortgageCalculatorInput) {
        _mortgageInput.update(transform)
    }

    fun saveCurrentMortgageScenario(customLabel: String? = null) {
        val input = _mortgageInput.value
        val label = customLabel?.trim().takeIf { !it.isNullOrBlank() }
            ?: input.label.trim().ifBlank { "${input.region.displayName} ${input.interestRateText}%" }
        if (input.propertyPrice < 10_000.0) {
            _snackbarMessages.tryEmit("Property price must be at least €10,000.")
            return
        }
        if (input.downPayment > input.propertyPrice) {
            _snackbarMessages.tryEmit("Down payment cannot exceed property price.")
            return
        }
        viewModelScope.launch {
            val scenario = MortgageScenario(
                label = label,
                propertyPriceEur = input.propertyPrice,
                downPaymentEur = input.downPayment,
                annualInterestPct = input.interestRate.coerceIn(0.0, 20.0),
                durationYears = input.durationYears.toLong(),
                rateType = input.rateType.name,
                region = input.region.name,
                propertyCondition = input.condition.name,
                monthlyIncomeEur = input.monthlyIncome.coerceAtLeast(0.0),
                existingDebtEur = input.existingDebt.coerceAtLeast(0.0),
                youngBuyerDiscount = input.youngBuyerDiscount,
            )
            repository.saveMortgageScenario(scenario)
                .onSuccess { _snackbarMessages.tryEmit("Scenario \"$label\" saved.") }
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
        }
    }

    fun deleteMortgageScenario(scenarioId: String) {
        viewModelScope.launch {
            repository.deleteMortgageScenario(scenarioId)
                .onSuccess { _snackbarMessages.tryEmit("Scenario removed.") }
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
        }
    }

    fun loadScenarioIntoCalculator(scenario: MortgageScenario) {
        _mortgageInput.value = MortgageCalculatorInput(
            label = scenario.label,
            propertyPriceText = scenario.propertyPriceEur.toInt().toString(),
            downPaymentText = scenario.downPaymentEur.toInt().toString(),
            interestRateText = scenario.annualInterestPct.toString(),
            durationYears = scenario.durationYears.toInt(),
            rateType = scenario.rateTypeEnum(),
            region = scenario.regionEnum(),
            condition = scenario.conditionEnum(),
            monthlyIncomeText = scenario.monthlyIncomeEur.toInt().toString(),
            existingDebtText = scenario.existingDebtEur.toInt().toString(),
            youngBuyerDiscount = scenario.youngBuyerDiscount,
        )
        _snackbarMessages.tryEmit("Loaded \"${scenario.label}\".")
    }

    // --- AI Financial Assistant ---

    fun sendAiMessage(
        prompt: String,
        contextTag: String = "GENERAL",
        languageCode: String = "es",
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return
        if (_aiStreamState.value is AiStreamState.Loading || _aiStreamState.value is AiStreamState.Streaming) {
            return
        }

        val currentHistory = (aiMessagesState.value as? UiState.Success)?.data.orEmpty()
        val snapshotContext = buildFinancialContextSummary()

        viewModelScope.launch {
            _aiStreamState.value = AiStreamState.Loading
            repository.addAiMessage("USER", cleanPrompt, contextTag)
                .onFailure { Log.w(TAG, "Failed to persist user AI message", it) }

            try {
                val reply = aiRepository.sendChatMessageStream(
                    userPrompt = cleanPrompt,
                    financialContextSummary = snapshotContext,
                    historyMessages = currentHistory,
                    preferredLanguageCode = languageCode,
                    onChunk = { accumulated ->
                        _aiStreamState.value = AiStreamState.Streaming(accumulated)
                    },
                )
                if (reply.isNotBlank()) {
                    repository.addAiMessage("MODEL", reply, contextTag)
                        .onFailure { Log.w(TAG, "Failed to persist model AI message", it) }
                    _aiStreamState.value = AiStreamState.Idle
                } else {
                    _aiStreamState.value = AiStreamState.Error("Assistant returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI assistant timed out after fallback", e)
                _aiStreamState.value = AiStreamState.Error(
                    "The assistant timed out. Please try again in a moment."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI assistant call failed", e)
                _aiStreamState.value = AiStreamState.Error(
                    e.localizedMessage ?: "Unable to reach the AI assistant right now."
                )
            }
        }
    }

    fun dismissAiError() {
        _aiStreamState.value = AiStreamState.Idle
    }

    fun clearAiConversation() {
        val ids = (aiMessagesState.value as? UiState.Success)?.data?.map { it.id }.orEmpty()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.clearAiHistory(ids)
                .onSuccess { _snackbarMessages.tryEmit("Conversation cleared.") }
                .onFailure { _snackbarMessages.tryEmit(userFriendlyFirestoreMessage(it)) }
        }
    }

    private fun buildFinancialContextSummary(): String {
        val profile = (profileState.value as? UiState.Success)?.data
        val summary = monthlySummary.value
        val goals = (savingsGoalsState.value as? UiState.Success)?.data.orEmpty()
        val scenarios = (mortgageScenariosState.value as? UiState.Success)?.data.orEmpty()
        val topCats = summary.expensesByCategory.entries.take(4)
            .joinToString(", ") { "${it.key.label}: ${CurrencyFormatters.formatEurWhole(it.value)}" }
        val goalsText = goals.take(4).joinToString("; ") {
            "${it.name} (${CurrencyFormatters.formatEurWhole(it.currentEur)}/${CurrencyFormatters.formatEurWhole(it.targetEur)}, +${CurrencyFormatters.formatEurWhole(it.monthlyContributionEur)}/mo)"
        }
        val scenariosText = scenarios.take(4).joinToString("; ") {
            val r = SpanishMortgageEngine.calculate(it)
            "${it.label} (${it.regionEnum().displayName}, ${CurrencyFormatters.formatEurWhole(it.propertyPriceEur)}, ${it.annualInterestPct}% ${it.rateTypeEnum().label} ${it.durationYears}y -> ${CurrencyFormatters.formatEurWhole(r.monthlyPaymentEur)}/mo, DTI ${r.debtToIncomePct}%)"
        }
        return buildString {
            appendLine("Month: ${summary.monthKey}")
            appendLine("Region: ${profile?.regionEnum()?.displayName ?: _mortgageInput.value.region.displayName}")
            appendLine("Monthly Net Income: ${CurrencyFormatters.formatEurWhole(summary.effectiveIncomeEur)}")
            appendLine("Monthly Expenses: ${CurrencyFormatters.formatEurWhole(summary.totalExpensesEur)}")
            appendLine("Available Savings: ${CurrencyFormatters.formatEurWhole(summary.availableSavingsEur)} (${CurrencyFormatters.formatPercent(summary.savingsRatePct)})")
            if (topCats.isNotBlank()) appendLine("Top Expense Categories: $topCats")
            if (goalsText.isNotBlank()) appendLine("Savings Goals: $goalsText")
            if (scenariosText.isNotBlank()) appendLine("Saved Mortgage Scenarios: $scenariosText")
        }.trim()
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackMessage: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackMessage, rootError)
                emit(UiState.Error(userFriendlyFirestoreMessage(rootError)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )
}
