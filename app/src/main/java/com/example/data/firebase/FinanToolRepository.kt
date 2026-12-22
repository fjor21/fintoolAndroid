package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AiChatMessage
import com.example.data.model.CategoryBudget
import com.example.data.model.FinancialTransaction
import com.example.data.model.MortgageScenario
import com.example.data.model.PlanTier
import com.example.data.model.SavingsGoal
import com.example.data.model.SpanishRegion
import com.example.data.model.UserProfile
import com.example.ui.AiHistoryPersistence
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private val MONTH_KEY_REGEX = Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")
private const val FIRESTORE_DELETE_BATCH_SIZE = 400

/**
 * Firestore repository scoped strictly to `users/{uid}` subcollections.
 *
 * RGPD / Account Deletion Architecture Note (DO NOT implement client-side cascade in prod):
 * Deleting `/users/{uid}` from the Android client does NOT delete nested subcollections.
 * Before production launch, implement a backend Cloud Function / Cloud Run endpoint using the
 * Firebase Admin SDK (`firestore.recursiveDelete(userDocRef)`) authenticated via ID Token +
 * recent re-authentication to atomically purge:
 * - `users/{uid}/transactions`
 * - `users/{uid}/budgets`
 * - `users/{uid}/savingsGoals`
 * - `users/{uid}/mortgageScenarios`
 * - `users/{uid}/aiMessages`
 * - `serverUsage/{uid}/daily`
 * - `users/{uid}`
 * - Firebase Auth user record (`admin.auth().deleteUser(uid)`)
 */

class FinanToolRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) : AiHistoryPersistence {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    // --- Profile ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            userDoc(userId).snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun ensureProfileInitialized(
        displayName: String,
        email: String,
    ): Result<Unit> = runFirestoreWrite(OperationType.CREATE, "users") { uid ->
        val ref = userDoc(uid)
        val snap = ref.get().await()
        if (!snap.exists()) {
            val profile = UserProfile(
                userId = uid,
                displayName = displayName.ifBlank { "FinanTool User" },
                email = email,
                monthlyIncomeEur = 0.0,
                preferredRegion = SpanishRegion.MADRID.name,
                planTier = PlanTier.FREE.name,
                emergencyFundMonths = 6L,
            )
            ref.set(profile.toCreateMap(uid)).await()
        }
    }

    suspend fun updateProfile(
        displayName: String,
        monthlyIncomeEur: Double,
        preferredRegion: SpanishRegion,
        emergencyFundMonths: Int,
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "users") { uid ->
        val cleanName = displayName.trim()
        require(cleanName.length in 1..100) { "Display name must be between 1 and 100 characters." }
        require(monthlyIncomeEur.isFinite() && monthlyIncomeEur in 0.0..1_000_000.0) { "Income must be between €0 and €1,000,000." }
        val months = emergencyFundMonths.coerceIn(1, 24)
        userDoc(uid).update(
            mapOf(
                "displayName" to cleanName,
                "monthlyIncomeEur" to monthlyIncomeEur,
                "preferredRegion" to preferredRegion.name,
                "emergencyFundMonths" to months,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    // --- Transactions ---

    fun observeTransactions(userId: String): Flow<List<FinancialTransaction>> = flow {
        val path = "users/$userId/transactions"
        emitAll(
            userDoc(userId).collection("transactions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FinancialTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<FinancialTransaction> { it.createdAt?.seconds ?: 0L }
                            .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
                            .thenBy { it.id }
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addTransaction(tx: FinancialTransaction): Result<Unit> =
        runFirestoreWrite(OperationType.CREATE, "transactions") { uid ->
            require(tx.title.trim().length in 1..120) { "Title must be 1–120 characters." }
            require(tx.amountEur.isFinite() && tx.amountEur > 0.0 && tx.amountEur <= 10_000_000.0) { "Amount must be greater than €0." }
            require(MONTH_KEY_REGEX.matches(tx.monthKey)) { "Month must use YYYY-MM (01–12) format." }
            val ref = userDoc(uid).collection("transactions").document()
            ref.set(tx.toCreateMap(uid)).await()
        }

    suspend fun updateTransaction(tx: FinancialTransaction): Result<Unit> =
        runFirestoreWrite(OperationType.UPDATE, "transactions/${tx.id}") { uid ->
            require(tx.id.isNotBlank()) { "Transaction ID is required." }
            require(tx.title.trim().length in 1..120) { "Title must be 1–120 characters." }
            require(tx.amountEur.isFinite() && tx.amountEur > 0.0 && tx.amountEur <= 10_000_000.0) { "Amount must be greater than €0." }
            require(MONTH_KEY_REGEX.matches(tx.monthKey)) { "Month must use YYYY-MM (01–12) format." }
            val updates = mapOf<String, Any>(
                "title" to tx.title.trim().take(120),
                "amountEur" to tx.amountEur,
                "type" to tx.typeEnum().name,
                "category" to tx.categoryEnum().name,
                "monthKey" to tx.monthKey,
                "note" to if (tx.note.isNotBlank()) tx.note.trim().take(300) else FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            userDoc(uid).collection("transactions").document(tx.id).update(updates).await()
        }

    suspend fun deleteTransaction(txId: String): Result<Unit> =
        runFirestoreWrite(OperationType.DELETE, "transactions/$txId") { uid ->
            require(txId.isNotBlank()) { "Transaction ID is required." }
            userDoc(uid).collection("transactions").document(txId).delete().await()
        }

    // --- Budgets ---

    fun observeBudgets(userId: String): Flow<List<CategoryBudget>> = flow {
        val path = "users/$userId/budgets"
        emitAll(
            userDoc(userId).collection("budgets")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CategoryBudget::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun upsertBudget(budget: CategoryBudget): Result<Unit> =
        runFirestoreWrite(OperationType.WRITE, "budgets") { uid ->
            require(budget.limitEur.isFinite() && budget.limitEur > 0.0 && budget.limitEur <= 1_000_000.0) {
                "Budget limit must be between €0 and €1,000,000."
            }
            require(MONTH_KEY_REGEX.matches(budget.monthKey)) { "Month must use YYYY-MM (01–12) format." }
            val docId = "${budget.monthKey}_${budget.categoryEnum().name}"
            val ref = userDoc(uid).collection("budgets").document(docId)
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "limitEur" to budget.limitEur,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                ref.set(budget.toCreateMap(uid)).await()
            }
        }

    suspend fun deleteBudget(budgetId: String): Result<Unit> =
        runFirestoreWrite(OperationType.DELETE, "budgets/$budgetId") { uid ->
            require(budgetId.isNotBlank())
            userDoc(uid).collection("budgets").document(budgetId).delete().await()
        }

    // --- Savings Goals ---

    fun observeSavingsGoals(userId: String): Flow<List<SavingsGoal>> = flow {
        val path = "users/$userId/savingsGoals"
        emitAll(
            userDoc(userId).collection("savingsGoals")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavingsGoal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<SavingsGoal> { it.createdAt?.seconds ?: 0L }
                            .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
                            .thenBy { it.id }
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addSavingsGoal(goal: SavingsGoal): Result<Unit> =
        runFirestoreWrite(OperationType.CREATE, "savingsGoals") { uid ->
            validateGoal(goal)
            userDoc(uid).collection("savingsGoals").document()
                .set(goal.toCreateMap(uid)).await()
        }

    suspend fun updateSavingsGoal(goal: SavingsGoal): Result<Unit> =
        runFirestoreWrite(OperationType.UPDATE, "savingsGoals/${goal.id}") { uid ->
            require(goal.id.isNotBlank())
            validateGoal(goal)
            userDoc(uid).collection("savingsGoals").document(goal.id).update(
                mapOf(
                    "name" to goal.name.trim().take(80),
                    "goalType" to goal.goalTypeEnum().name,
                    "targetEur" to goal.targetEur,
                    "currentEur" to goal.currentEur,
                    "monthlyContributionEur" to goal.monthlyContributionEur,
                    "expectedAnnualReturnPct" to goal.expectedAnnualReturnPct,
                    "targetMonths" to goal.targetMonths.coerceIn(1L, 600L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    suspend fun deleteSavingsGoal(goalId: String): Result<Unit> =
        runFirestoreWrite(OperationType.DELETE, "savingsGoals/$goalId") { uid ->
            require(goalId.isNotBlank())
            userDoc(uid).collection("savingsGoals").document(goalId).delete().await()
        }

    private fun validateGoal(goal: SavingsGoal) {
        require(goal.name.trim().length in 1..80) { "Goal name must be 1–80 characters." }
        require(goal.targetEur.isFinite() && goal.targetEur > 0.0 && goal.targetEur <= 10_000_000.0) { "Target must be greater than €0." }
        require(goal.currentEur.isFinite() && goal.currentEur in 0.0..10_000_000.0) { "Saved amount must be €0 or more." }
        require(goal.monthlyContributionEur.isFinite() && goal.monthlyContributionEur in 0.0..1_000_000.0) { "Contribution must be €0 or more." }
        require(goal.expectedAnnualReturnPct.isFinite() && goal.expectedAnnualReturnPct in 0.0..30.0) { "Annual return must be 0–30%." }
        require(goal.targetMonths in 1L..600L) { "Horizon must be 1–600 months." }
    }

    // --- Mortgage Scenarios ---

    fun observeMortgageScenarios(userId: String): Flow<List<MortgageScenario>> = flow {
        val path = "users/$userId/mortgageScenarios"
        emitAll(
            userDoc(userId).collection("mortgageScenarios")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MortgageScenario::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<MortgageScenario> { it.createdAt?.seconds ?: 0L }
                            .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
                            .thenBy { it.id }
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveMortgageScenario(scenario: MortgageScenario): Result<Unit> =
        runFirestoreWrite(OperationType.CREATE, "mortgageScenarios") { uid ->
            require(scenario.label.trim().length in 1..80) { "Scenario label must be 1–80 characters." }
            require(scenario.propertyPriceEur.isFinite() && scenario.propertyPriceEur in 10_000.0..20_000_000.0) {
                "Property price must be between €10,000 and €20,000,000."
            }
            require(scenario.downPaymentEur.isFinite() && scenario.downPaymentEur in 0.0..scenario.propertyPriceEur) {
                "Down payment cannot exceed property price."
            }
            require(scenario.annualInterestPct.isFinite() && scenario.annualInterestPct in 0.0..20.0) { "Interest rate must be 0–20%." }
            require(scenario.durationYears in 1L..40L) { "Duration must be 1–40 years." }
            userDoc(uid).collection("mortgageScenarios").document()
                .set(scenario.toCreateMap(uid)).await()
        }

    suspend fun deleteMortgageScenario(scenarioId: String): Result<Unit> =
        runFirestoreWrite(OperationType.DELETE, "mortgageScenarios/$scenarioId") { uid ->
            require(scenarioId.isNotBlank())
            userDoc(uid).collection("mortgageScenarios").document(scenarioId).delete().await()
        }

    // --- AI Messages ---

    fun observeAiMessages(userId: String): Flow<List<AiChatMessage>> = flow {
        val path = "users/$userId/aiMessages"
        emitAll(
            userDoc(userId).collection("aiMessages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AiChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<AiChatMessage> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                            .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                            .thenBy { it.id }
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addAiMessage(
        role: String,
        content: String,
        contextTag: String = "GENERAL",
    ): Result<Unit> = runFirestoreWrite(OperationType.CREATE, "aiMessages") { uid ->
        require(content.isNotBlank())
        val msg = AiChatMessage(
            userId = uid,
            role = if (role == "MODEL") "MODEL" else "USER",
            content = content.trim().take(12_000),
            contextTag = contextTag,
        )
        userDoc(uid).collection("aiMessages").document()
            .set(msg.toCreateMap(uid)).await()
    }

    suspend fun clearAiHistory(messageIds: List<String>): Result<Unit> =
        runFirestoreWrite(OperationType.DELETE, "aiMessages") { uid ->
            val col = userDoc(uid).collection("aiMessages")
            val validIds = messageIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (validIds.isEmpty()) return@runFirestoreWrite
            validIds.chunked(FIRESTORE_DELETE_BATCH_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id -> batch.delete(col.document(id)) }
                batch.commit().await()
            }
        }

    override suspend fun saveAiMessage(role: String, content: String, contextTag: String): Result<Unit> =
        addAiMessage(role = role, content = content, contextTag = contextTag)

    override suspend fun clearAiMessages(messageIds: List<String>): Result<Unit> =
        clearAiHistory(messageIds)

    // --- Helpers ---

    private suspend fun runFirestoreWrite(
        operationType: OperationType,
        relativePath: String,
        block: suspend (String) -> Unit,
    ): Result<Unit> {
        var fullPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/$relativePath"
        return try {
            val uid = requireUserId()
            fullPath = "users/$uid/$relativePath"
            block(uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, operationType, fullPath)
            Result.failure(e)
        }
    }

    private fun logStreamError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, operationType, path)
        }
    }
}
