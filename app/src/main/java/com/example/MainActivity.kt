package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.AiUsageTracker
import com.example.data.billing.BillingRepository
import com.example.data.billing.PlayBillingManager
import com.example.data.firebase.AiAssistantRepository
import com.example.data.firebase.FinanToolRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.findActivity
import com.example.data.firebase.signOutUser
import com.example.data.model.PlanTier
import com.example.data.model.UiState
import com.example.ui.FinanToolViewModel
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.FinanToolStrings
import com.example.ui.i18n.LanguagePreferences
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ExpenseTrackerScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.MortgageCalculatorScreen
import com.example.ui.screens.PlansBottomSheet
import com.example.ui.screens.ProfileSettingsBottomSheet
import com.example.ui.screens.SavingsPlannerScreen
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald700
import com.example.ui.theme.FinanToolTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

enum class FinanToolTab(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME("home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    MORTGAGE("mortgage", Icons.Filled.HomeWork, Icons.Outlined.HomeWork, "nav_mortgage"),
    SAVINGS("savings", Icons.Filled.Savings, Icons.Outlined.Savings, "nav_savings"),
    EXPENSES("expenses", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_expenses"),
    ASSISTANT("assistant", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_assistant");

    fun localizedLabel(s: FinanToolStrings): String = when (this) {
        HOME -> s.navHome
        MORTGAGE -> s.navMortgage
        SAVINGS -> s.navSavings
        EXPENSES -> s.navExpenses
        ASSISTANT -> s.navAi
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            FinanToolTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    FinanToolAppRoot()
                }
            }
        }
    }
}

@Composable
private fun FinanToolAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val languagePrefs = remember(context) { LanguagePreferences(context.applicationContext) }
    val activeLanguage by languagePrefs.languageFlow.collectAsStateWithLifecycle(initialValue = AppLanguage.ES)
    val activeStrings = remember(activeLanguage) { stringsFor(activeLanguage) }

    val onSelectLanguage: (AppLanguage) -> Unit = { lang ->
        scope.launch { languagePrefs.setLanguage(lang) }
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    CompositionLocalProvider(
        LocalAppLanguage provides activeLanguage,
        LocalStrings provides activeStrings,
    ) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                onSelectLanguage = onSelectLanguage,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            )
        } else {
            key(user.uid) {
                FinanToolMainShell(
                    currentUserId = user.uid,
                    userDisplayName = user.displayName.orEmpty(),
                    userEmail = user.email.orEmpty(),
                    onSelectLanguage = onSelectLanguage,
                )
            }
        }
    }
}

@Composable
private fun FinanToolMainShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    onSelectLanguage: (AppLanguage) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val strings = LocalStrings.current
    val activeLanguage = LocalAppLanguage.current

    val viewModel: FinanToolViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                FinanToolViewModel(
                    repository = FinanToolRepository(db),
                    aiRepository = AiAssistantRepository(),
                    currentUserId = currentUserId,
                    initialDisplayName = userDisplayName,
                    initialEmail = userEmail,
                    aiUsageTracker = AiUsageTracker(app, currentUserId),
                    billingGateway = PlayBillingManager(app),
                    billingBackend = BillingRepository(),
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val budgetsState by viewModel.budgetsState.collectAsStateWithLifecycle()
    val goalsState by viewModel.savingsGoalsState.collectAsStateWithLifecycle()
    val scenariosState by viewModel.mortgageScenariosState.collectAsStateWithLifecycle()
    val aiMessagesState by viewModel.aiMessagesState.collectAsStateWithLifecycle()
    val aiStreamState by viewModel.aiStreamState.collectAsStateWithLifecycle()
    val aiUsageState by viewModel.aiUsageState.collectAsStateWithLifecycle()
    val aiConsentState by viewModel.aiConsentState.collectAsStateWithLifecycle()
    val canRetryLastAiFailed by viewModel.canRetryLastAiFailed.collectAsStateWithLifecycle()
    val billingState by viewModel.billingState.collectAsStateWithLifecycle()
    val mortgageInput by viewModel.mortgageInput.collectAsStateWithLifecycle()
    val summary by viewModel.monthlySummary.collectAsStateWithLifecycle()

    LaunchedEffect(activeLanguage) {
        viewModel.syncLanguage(activeLanguage)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val latestStrings by rememberUpdatedState(strings)
    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { event ->
            snackbarHostState.showSnackbar(event.resolve(latestStrings))
        }
    }

    var currentTab by remember { mutableStateOf(FinanToolTab.HOME) }
    var aiPrefillPrompt by remember { mutableStateOf<String?>(null) }
    var showPlansSheet by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }

    LaunchedEffect(currentTab) {
        if (currentTab == FinanToolTab.ASSISTANT) {
            viewModel.refreshAiUsage()
        }
    }

    LaunchedEffect(showPlansSheet) {
        if (showPlansSheet) {
            viewModel.refreshBilling()
        }
    }

    if (currentTab != FinanToolTab.HOME) {
        BackHandler { currentTab = FinanToolTab.HOME }
    }

    val openAssistantWithPrompt: (String?) -> Unit = { prompt ->
        if (!prompt.isNullOrBlank()) {
            aiPrefillPrompt = prompt
        }
        currentTab = FinanToolTab.ASSISTANT
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        FinanToolTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val label = tab.localizedLabel(strings)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Emerald700,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = Emerald100,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        FinanToolTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val label = tab.localizedLabel(strings)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Emerald700,
                                    selectedTextColor = Emerald600,
                                    indicatorColor = Emerald100,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Crossfade(targetState = currentTab, label = "tab_crossfade") { tab ->
                        when (tab) {
                            FinanToolTab.HOME -> HomeDashboardScreen(
                                profileState = profileState,
                                summary = summary,
                                goalsState = goalsState,
                                transactionsState = transactionsState,
                                onPrevMonth = { viewModel.shiftMonth(-1) },
                                onNextMonth = { viewModel.shiftMonth(1) },
                                onNavigateToMortgage = { currentTab = FinanToolTab.MORTGAGE },
                                onNavigateToSavings = { currentTab = FinanToolTab.SAVINGS },
                                onNavigateToExpenses = { currentTab = FinanToolTab.EXPENSES },
                                onNavigateToAssistant = openAssistantWithPrompt,
                                onOpenPlans = { showPlansSheet = true },
                                onOpenProfile = { showProfileSheet = true },
                                onSelectLanguage = onSelectLanguage,
                            )
                            FinanToolTab.MORTGAGE -> MortgageCalculatorScreen(
                                input = mortgageInput,
                                scenariosState = scenariosState,
                                onUpdateInput = viewModel::updateMortgageInput,
                                onSaveScenario = viewModel::saveCurrentMortgageScenario,
                                onDeleteScenario = viewModel::deleteMortgageScenario,
                                onLoadScenario = viewModel::loadScenarioIntoCalculator,
                                onAskAiCompare = openAssistantWithPrompt,
                            )
                            FinanToolTab.SAVINGS -> SavingsPlannerScreen(
                                goalsState = goalsState,
                                emergencyFund = summary.emergencyFund,
                                onAddGoal = viewModel::addSavingsGoal,
                                onAddContribution = viewModel::addContributionToGoal,
                                onDeleteGoal = viewModel::deleteSavingsGoal,
                            )
                            FinanToolTab.EXPENSES -> ExpenseTrackerScreen(
                                summary = summary,
                                transactionsState = transactionsState,
                                budgetsState = budgetsState,
                                onPrevMonth = { viewModel.shiftMonth(-1) },
                                onNextMonth = { viewModel.shiftMonth(1) },
                                onAddTransaction = { title, amt, type, cat, note ->
                                    viewModel.addTransaction(title, amt, type, cat, note)
                                },
                                onDeleteTransaction = viewModel::deleteTransaction,
                                onSetBudget = viewModel::setBudget,
                                onDeleteBudget = viewModel::deleteBudget,
                            )
                            FinanToolTab.ASSISTANT -> AiAssistantScreen(
                                messagesState = aiMessagesState,
                                streamState = aiStreamState,
                                usageSnapshot = aiUsageState,
                                consentStatus = aiConsentState,
                                isBackendConfigured = viewModel.isAiBackendConfigured,
                                canRetry = canRetryLastAiFailed,
                                onGrantConsent = { viewModel.setAiConsent(true) },
                                onDeclineConsent = { viewModel.setAiConsent(false) },
                                prefillPrompt = aiPrefillPrompt,
                                onPrefillConsumed = { aiPrefillPrompt = null },
                                onSendMessage = { prompt, tag ->
                                    viewModel.sendAiMessage(prompt, tag, activeLanguage.code)
                                },
                                onRetryLastMessage = viewModel::retryLastFailedAiMessage,
                                onClearConversation = viewModel::clearAiConversation,
                                onDismissError = viewModel::dismissAiError,
                                onOpenPlans = { showPlansSheet = true },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPlansSheet) {
        val activeTier = (profileState as? UiState.Success)?.data?.planTierEnum() ?: PlanTier.FREE
        val activity = context.findActivity()
        PlansBottomSheet(
            profileTier = activeTier,
            billingState = billingState,
            onSelectBasePlan = viewModel::selectBillingBasePlan,
            onSubscribeClicked = {
                if (activity != null) {
                    viewModel.launchPremiumPurchase(activity)
                }
            },
            onRestorePurchases = viewModel::restorePurchases,
            onRetryPendingVerification = viewModel::retryPendingBillingVerification,
            onRefreshBilling = viewModel::refreshBilling,
            onDismissFeedback = viewModel::dismissBillingFeedback,
            onDismiss = { showPlansSheet = false },
        )
    }

    if (showProfileSheet) {
        val profile = (profileState as? UiState.Success)?.data
        ProfileSettingsBottomSheet(
            profile = profile,
            userEmail = userEmail,
            onSelectLanguage = onSelectLanguage,
            onSaveProfile = viewModel::updateProfile,
            onSignOut = {
                showProfileSheet = false
                signOutUser(credentialManager, scope)
            },
            onDismiss = { showProfileSheet = false },
        )
    }
}
