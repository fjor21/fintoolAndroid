package com.example.ui.i18n

object EnglishStrings : FinanToolStrings {
    override val ok = "OK"
    override val cancel = "Cancel"
    override val save = "Save"
    override val add = "Add"
    override val create = "Create"
    override val delete = "Delete"
    override val deposit = "Deposit"
    override val perMonthShort = "/mo"
    override val monthsShort = "mo"
    override val yearsShort = "y"
    override val spain = "Spain"
    override val languageLabel = "Language"

    override val navHome = "Home"
    override val navMortgage = "Mortgage"
    override val navSavings = "Savings"
    override val navExpenses = "Expenses"
    override val navAi = "AI"

    override val authHeadline = "Master your money & Spanish mortgage."
    override val authSubtitle = "Track monthly cashflow, plan savings goals, estimate ITP/IVA closing costs across all 17 regions, and get instant AI guidance."
    override val authFeat1Title = "17-Region Mortgage Calculator"
    override val authFeat1Sub = "ITP, IVA, IGIC, AJD, notary fees & 35% DTI affordability."
    override val authFeat2Title = "Savings & Budget Planner"
    override val authFeat2Sub = "Emergency fund runway, compounding goals & category limits."
    override val authFeat3Title = "Gemini AI Financial Assistant"
    override val authFeat3Sub = "Personalized Spanish mortgage comparisons & budgeting tips."
    override val authContinueGoogle = "Continue with Google"
    override val authCheckingSession = "Checking session…"
    override val authSigningIn = "Signing in…"
    override val authFooterSecurity = "Private cloud sync secured per account via Firebase"

    override val homeGreetingPrefix = "Good day"
    override val homeFallbackName = "there"
    override val homePlanSuffix = "plan"
    override val homePlansChip = "Plans"
    override val homeAvailableSavings = "Available savings"
    override val homeSavedBadgeSuffix = "saved"
    override val homeIncomeHint = "Tap Profile or Expenses to set your monthly income."
    override val homeMonthlyIncome = "Monthly income"
    override val homeMonthlyExpenses = "Monthly expenses"
    override val quickLog = "Log"
    override val quickMortgage = "Mortgage"
    override val quickGoals = "Goals"
    override val quickAskAi = "Ask AI"
    override val quickAiPrompt = "Analyze my current month cashflow and suggest one concrete improvement."
    override val homeEfTitle = "Emergency Fund"
    override val homeEfTargetPrefix = "Target:"
    override val homeEfTargetSuffix = "months of expenses"
    override val homeEfSavedSuffix = "saved"
    override val homeEfGoalPrefix = "Goal"
    override val homeEfAddExpenses = "Add expenses to calculate"
    override val homeSpotlightBadge = "SPAIN MORTGAGE"
    override val homeSpotlightTitle = "Calculate true buying cost"
    override val homeSpotlightSub = "Compare ITP, IVA, AJD, notary fees & Banco de España 35% DTI."
    override val homeGoalsTitle = "Savings Goals"
    override val homeManage = "Manage"
    override val homeNoGoalsTitle = "No savings goals yet"
    override val homeNoGoalsSub = "Set a home deposit or emergency fund target to track monthly projections."
    override val homeCreateGoal = "Create goal"
    override val homeRecentTitle = "Recent Activity"
    override val homeSeeAll = "See all"
    override val homeNoEntriesTitle = "No entries this month"
    override val homeNoEntriesSub = "Log your income or daily expenses to unlock spending analytics and budgets."
    override val homeAddTransaction = "Add transaction"
    override val homeOf = "of"

    override val mortTitle = "Spanish Mortgage"
    override val mortSubtitle = "French amortization · ITP/IVA/IGIC/AJD · Banco de España 35% DTI"
    override val mortEstMonthly = "Estimated monthly payment"
    override val mortLoan = "Loan"
    override val mortLtv = "LTV"
    override val mortCashNeeded = "Cash needed"
    override val mortDti = "DTI"
    override val mortLtvWarning = "LTV above 80%: most Spanish banks require ≥20% down payment unless you qualify for a public guarantee."
    override val mortParamsTitle = "Loan Parameters"
    override val mortPropertyPrice = "Property price (€)"
    override val mortDownPayment = "Down payment (€)"
    override val mortInterestTin = "Interest TIN (%)"
    override val mortDurationPrefix = "Duration:"
    override val mortRateType = "Rate type"
    override val mortCondition = "Property condition"
    override val mortRegionLabel = "Autonomous Community"
    override val mortYoungBuyerTitle = "Young buyer reduced ITP (est.)"
    override val mortYoungBuyerSub: (Double) -> String = { rate -> "Applies indicative reduced rate ($rate%) subject to regional age/income caps." }
    override val mortAffordTitle = "Affordability Inputs"
    override val mortNetIncome = "Net income (€/mo)"
    override val mortExistingDebt = "Existing debts (€/mo)"
    override val mortCostsTitle: (String) -> String = { region -> "Spanish Purchase Costs ($region)" }
    override val mortNotary = "Notary fees (Notaría est.)"
    override val mortRegistry = "Property Registry (Registro est.)"
    override val mortGestoria = "Administrative agency (Gestoría)"
    override val mortValuation = "Valuation (Tasación est.)"
    override val mortTotalTaxesFees = "Total taxes & expenses"
    override val mortTotalCash = "Total upfront cash required"
    override val mortTotalInterest: (Int) -> String = { yrs -> "Total interest over ${yrs}y" }
    override val mortMaxAffordable = "Max affordable price (35% DTI)"
    override val mortEstimateNote = "Indicative estimate only. Exact ITP/AJD brackets, exemptions, notary fees, and binding mortgage terms depend on your Autonomous Community and bank FEIN."
    override val mortAmortTitle = "Cumulative Amortization"
    override val mortPrincipal = "Principal"
    override val mortInterest = "Interest"
    override val mortSaveScenario = "Save scenario"
    override val mortAiCompare = "AI compare"
    override val mortSavedTitle: (Int) -> String = { count -> "Saved Scenarios ($count)" }
    override val mortNoScenariosTitle = "Compare offers side-by-side"
    override val mortNoScenariosSub = "Save two or more scenarios (e.g., Fixed 3.0% vs Mixed 2.6% or Madrid vs Andalucía) to compare total cost."
    override val mortSaveDialogTitle = "Save Mortgage Scenario"
    override val mortScenarioLabel = "Scenario label"
    override val mortScenarioHint = "e.g., Fixed 3.1% Madrid"
    override val mortMonthlyCol = "Monthly"
    override val mortDefaultLabel = "My Spanish Home"

    override val savTitle = "Savings Planner"
    override val savSubtitle = "Goals, emergency fund & compound projections"
    override val savNewGoal = "New goal"
    override val savTotalSaved = "Total saved across goals"
    override val savMonthlyPace = "Monthly pace"
    override val savActiveGoals = "Active goals"
    override val savEfTitle = "Emergency Fund Cushion"
    override val savEfShortfall: (String) -> String = { amt -> "Add a goal with type \"Emergency Fund\". Shortfall: $amt." }
    override val savEfFullyFunded: (String) -> String = { amt -> "Fully funded target of $amt!" }
    override val savEfNeedExpenses: (Int) -> String = { mo -> "Log your monthly expenses so we can size your $mo-month cushion." }
    override val savProjectionsTitle = "Goal Projections"
    override val savNoGoalsTitle = "Start building your first goal"
    override val savNoGoalsSub = "Track a house deposit for Spain, emergency cushion, or long-term investing with compound interest projections."
    override val savAddFirstGoal = "Add first goal"
    override val savOnTrack = "On track"
    override val savNeedsMore: (String) -> String = { extra -> "Needs +$extra/mo" }
    override val savOver50Yrs = ">50 yrs at pace"
    override val savGoalReached = "Goal reached!"
    override val savMonthsToTarget: (Int) -> String = { mo -> "$mo mo to target" }
    override val savProjected: (String) -> String = { amt -> "Projected ($amt)" }
    override val savInterestEarned: (String) -> String = { amt -> "Interest (+$amt)" }
    override val savNewGoalDialogTitle = "New Savings Goal"
    override val savGoalName = "Goal name"
    override val savGoalNameHint = "e.g., Madrid apartment deposit"
    override val savTarget = "Target (€)"
    override val savSaved = "Saved (€)"
    override val savMonthly = "Monthly (€)"
    override val savApy = "APY (%)"
    override val savHorizonMonths = "Horizon (months)"
    override val savDepositTitle: (String) -> String = { name -> "Add to $name" }
    override val savDepositAmount = "Deposit amount (€)"
    override val savApyHorizonLine: (String, Double, Long) -> String = { type, apy, months -> "$type · $apy% APY · $months mo horizon" }

    override val expTitle = "Expenses & Budgets"
    override val expSubtitle = "Track income, spending analytics & limits"
    override val expSpent = "Spent"
    override val expIncome = "Income"
    override val expExpenses = "Expenses"
    override val expNet = "Net"
    override val expTopPrefix = "Top:"
    override val expBudgetsTitle = "Monthly Budgets"
    override val expSetLimit = "Set limit"
    override val expNoBudgetsTitle: (String) -> String = { month -> "No category limits for $month" }
    override val expNoBudgetsSub = "Tap to set caps for Groceries, Dining, Housing or Leisure."
    override val expTransactionsTitle = "Transactions"
    override val expFilterAll = "All"
    override val expFilterIncome = "Income"
    override val expFilterExpense = "Expenses"
    override val expNoEntriesTitle = "No matching entries"
    override val expNoEntriesSub: (String) -> String = { month -> "Add your salary, rent, Mercadona groceries, or subscriptions for $month." }
    override val expAddEntry = "Add Entry"
    override val expDescription = "Description"
    override val expAmount = "Amount (€)"
    override val expNoteOptional = "Note (optional)"
    override val expCategory = "Category"
    override val expBudgetDialogTitle = "Set Monthly Budget"
    override val expMonthlyLimit = "Monthly limit (€)"

    override val aiSubtitle = "Context-aware Spanish finance & mortgage assistant"
    override val aiClear = "Clear conversation"
    override val aiEmptyTitle = "Ask anything about your finances"
    override val aiEmptySub = "I can analyze your current month cashflow, savings goals, and saved Spanish mortgage scenarios."
    override val aiAnalyzing = "Analyzing your numbers…"
    override val aiInputHint = "Ask about budgets, taxes or mortgages…"
    override val aiSuggestedPrompts = listOf(
        "Compare fixed vs variable mortgage in Spain right now",
        "Review my monthly budget and find €200 in savings",
        "Explain ITP vs IVA + AJD when buying in Madrid vs Cataluña",
        "How fast can I build a 6-month emergency fund?",
    )

    override val plansTitle = "FinanTool Premium"
    override val plansSubtitle = "One subscription (monthly or annual) with the exact same Premium features and server-side verification."
    override val plansBillingNotice = "Prices shown come directly from Google Play when the store and backend are available."
    override val plansCurrent = "Current Plan"
    override val plansPendingBtn = "Unavailable in this environment"
    override val planFreeName = "Free"
    override val planFreePeriod = "Forever"
    override val planFreeFeatures = listOf(
        "Dashboard, income, expenses & budgets",
        "Spanish mortgage & tax calculator",
        "Savings goals & emergency fund",
        "5 daily AI Assistant queries",
    )
    override val planPremiumName = "FinanTool Premium"
    override val planPremiumPeriod = "per month"
    override val planPremiumBadge = "RECOMMENDED"
    override val planPremiumFeatures = listOf(
        "50 daily AI Assistant queries",
        "All calculators, budgets & savings goals",
        "Secure sync across Android devices",
        "Identical access on monthly and annual plans",
    )
    override val planKitName = "Homebuyer Kit (legacy)"
    override val planKitPeriod = "legacy access"
    override val planKitBadge = "LEGACY"
    override val planKitFeatures = listOf(
        "Your legacy data and access remain preserved",
    )
    override val planBundleName = "Premium + Kit (legacy)"
    override val billingMonthlyLabel = "Monthly"
    override val billingAnnualLabel = "Annual"
    override val billingSaveBadge: (Int) -> String = { pct -> "Save $pct%" }
    override val billingPriceUnavailable = "Price loaded from Google Play"
    override val billingSubscribeCta = "Subscribe with Google Play"
    override val billingProcessingCta = "Processing…"
    override val billingCurrentPlanCta = "Active plan"
    override val billingRestoreCta = "Restore purchases"
    override val billingManageCta = "Manage subscription in Google Play"
    override val billingRefreshCta = "Refresh status"
    override val billingBackendUnconfigured = "Backend not configured yet (FINANTOOL_API_BASE_URL is empty). Purchases and subscription verification stay disabled until staging is connected."
    override val billingAutoRenewDisclosure = "Subscriptions renew automatically unless canceled in Google Play at least 24 hours before the end of the current period. FinanTool never charges outside Google Play or cancels subscriptions directly in-app."
    override val billingSameFeaturesNote = "Monthly and annual plans unlock the exact same Premium features."
    override val billingAiQuotaLine: (Int) -> String = { limit -> "AI quota: $limit queries/day" }
    override val billingLegacyNote = "Your legacy plan remains preserved and no data is deleted."
    override val billingStatusActive = "Active"
    override val billingStatusGrace = "Grace period"
    override val billingStatusCanceled = "Canceled (active)"
    override val billingStatusPending = "Payment pending"
    override val billingStatusIncomplete = "Payment incomplete"
    override val billingStatusOnHold = "Account on hold"
    override val billingStatusPaused = "Paused"
    override val billingStatusExpired = "Expired"
    override val billingStatusRevoked = "Revoked"
    override val billingStatusFree = "Free plan"
    override val billingExpiryLabel: (String) -> String = { date -> "Valid until: $date" }
    override val billingCancelAtPeriodEndNote = "Auto-renewal is off. You will keep Premium access until the end of the current period."
    override val billingRetryVerifyCta = "Retry verification"
    override val billingFbSuccess = "Subscription verified by server. Premium access is active."
    override val billingFbPending = "Payment is pending confirmation on Google Play. Premium activates automatically once verified by the server."
    override val billingFbCanceled = "Purchase canceled. No charge was made."
    override val billingFbRestoreSuccess = "Subscription restored and verified successfully."
    override val billingFbRestoreEmpty = "No active subscriptions found for this account."
    override val billingFbPlayUnavailable = "Google Play Billing is unavailable on this device or session."
    override val billingFbProductUnavailable = "The finantool_premium product is not yet available on Google Play."
    override val billingFbAlreadyOwned = "You already own this subscription. Tap \"Restore purchases\" to sync."
    override val billingFbInvalidPurchase = "Invalid purchase payload. Refresh status or try again."
    override val billingFbAccountMismatch = "This purchase does not match the currently signed-in account."
    override val billingFbTokenOtherAccount = "This purchase is already linked to another FinanTool account."
    override val billingFbUnauthorized = "Your session expired. Please sign in again."
    override val billingFbAppCheck = "App integrity verification (App Check) failed."
    override val billingFbEmailUnverified = "Please verify your email before activating a subscription."
    override val billingFbGooglePlayApiError = "Could not confirm the purchase with Google Play right now. Tap \"Retry verification\" in a moment."
    override val billingFbTimeout = "Verification request timed out. No local access was granted."
    override val billingFbNetwork = "Network error while verifying subscription. No local access was granted."
    override val billingFbServiceUnavailable = "Subscription verification service is temporarily unavailable."
    override val billingFbAccountRegistrationRequired = "Sync your account status with the server before starting a purchase."
    override val billingFbRejected = "The server could not validate this purchase. If you were charged, tap \"Restore purchases\"."
    override val billingOpenPlayError = "Could not open Google Play Store on this device."

    override val profTitle = "Profile & Settings"
    override val profDisplayName = "Display name"
    override val profBaselineIncome = "Baseline income (€/mo)"
    override val profEfTarget = "EF Target (mo)"
    override val profSave = "Save profile"
    override val profBackendTitle = "Existing Express / Cloud Run Backend"
    override val profBackendSub = "Optional: paste your verified fjor21/finantool Cloud Run URL to test connectivity via Retrofit. Leaves Firestore & Gemini running natively."
    override val profBackendUrlLabel = "Base URL (https://…)"
    override val profTestHealth = "Test /health"
    override val profNotConnected = "Not connected"
    override val profChecking = "Checking…"
    override val profConnected: (String) -> String = { s -> "Connected ($s)" }
    override val profInvalidUrl = "Enter a valid https:// URL."
    override val profSignOut = "Sign out"

    override val txTypeIncome = "Income"
    override val txTypeExpense = "Expense"
    override val catSalary = "Salary"
    override val catFreelance = "Freelance"
    override val catRental = "Rental"
    override val catInvestments = "Investments"
    override val catOtherIncome = "Other income"
    override val catHousing = "Housing"
    override val catGroceries = "Groceries"
    override val catTransport = "Transport"
    override val catDining = "Dining"
    override val catUtilities = "Utilities"
    override val catHealth = "Health"
    override val catEntertainment = "Leisure"
    override val catShopping = "Shopping"
    override val catSubscriptions = "Subscriptions"
    override val catEducation = "Education"
    override val catSavingsTransfer = "Savings"
    override val catOtherExpense = "Other"
    override val goalEmergency = "Emergency Fund"
    override val goalHomeDeposit = "Home Deposit"
    override val goalTravel = "Travel"
    override val goalRetirement = "Retirement"
    override val goalEducation = "Education"
    override val goalCustom = "Custom"
    override val rateFixed = "Fixed"
    override val rateVariable = "Variable"
    override val rateMixed = "Mixed"
    override val condResale = "Resale (ITP)"
    override val condNewBuild = "New Build (IVA/IGIC)"
    override val affordComfortable = "Comfortable (≤30%)"
    override val affordCaution = "Manageable (30–35%)"
    override val affordStretched = "Stretched (>35%)"
    override val affordUnknown = "Add income"

    override val errorLabel = "Error"
    override val sendLabel = "Send"
    override val errQuotaExceeded = "Daily cloud database quota exceeded. Please try again tomorrow."
    override val errPermissionDenied = "Permission denied. Please sign in again or check your entry values."
    override val errCloudUnavailable = "Cloud sync is temporarily unavailable. Check your connection."
    override val errInvalidInput = "Please check the entered values."
    override val errCloudGeneric = "Cloud operation failed."
    override val authErrMissingActivity = "Unable to launch Google Sign-In without an Activity context."
    override val authErrMissingConfig = "Google Sign-In configuration missing (default_web_client_id)."
    override val authErrNoCredentials = "No Google account found on this device. Add one in Settings and try again."
    override val authErrUnexpectedCredential = "Unexpected credential type returned."
    override val authErrSignInFailed = "Google Sign-In failed. Please try again."
    override val snackProfileUpdated = "Profile updated."
    override val snackTxSaved: (String) -> String = { type -> "$type saved." }
    override val snackTxRemoved = "Transaction removed."
    override val snackBudgetUpdated: (String) -> String = { cat -> "Budget updated for $cat." }
    override val snackGoalAdded = "Savings goal added."
    override val snackGoalDeposit: (String) -> String = { name -> "Contribution added to $name." }
    override val snackGoalDeleted = "Goal deleted."
    override val snackScenarioPriceMin = "Property price must be at least €10,000."
    override val snackScenarioDownPaymentMax = "Down payment cannot exceed property price."
    override val snackScenarioSaved: (String) -> String = { label -> "Scenario \"$label\" saved." }
    override val snackScenarioRemoved = "Scenario removed."
    override val snackScenarioLoaded: (String) -> String = { label -> "Loaded \"$label\"." }
    override val snackAiCleared = "Conversation cleared."
    override val snackAiSaveFailed = "Could not save message to the cloud."

    override val homeBaselinePlusExtra: (String, String) -> String = { base, extra -> "Baseline $base + extra $extra" }
    override val mortCatastroWarning = "Tax notice: ITP may legally be calculated on the Catastro reference value (valor de referencia) if it exceeds the purchase price."
    override val mortEligibilityCheckbox = "I confirm I meet my region's legal age, income, and primary-residence eligibility requirements."
    override val mortNoReducedRate = "This region has no blanket young-buyer reduced ITP; the general rate is applied."
    override val mortTaxConfirmBadge = "Confirm official source"
    override val mortTaxVerifiedBadge: (String, String) -> String = { src, period -> "Source: $src ($period)" }
    override val mortTaxSourceLine: (String, String) -> String = { src, period -> "Reference: $src · $period" }
    override val mortAffordSavingsNote: (String, String) -> String = { expenses, down -> "After deducting taxes & fees ($expenses), $down remains for down payment." }

    override val aiRemainingBadge: (Int, Int) -> String = { left, total -> "$left/$total today" }
    override val aiLimitReachedTitle = "Daily AI limit reached"
    override val aiLimitReachedBody: (Int) -> String = { limit -> "You have used all $limit daily messages for your current plan. Resets at 00:00 UTC (local UX guard; production enforces server-side)." }
    override val aiCooldownMsg: (Int) -> String = { sec -> "Please wait ${sec}s before sending another message." }
    override val aiEmptyResponse = "Assistant returned an empty response."
    override val aiTimeoutError = "The assistant timed out. Please try again in a moment."
    override val aiGenericError = "Unable to reach the AI assistant right now."
    override val aiLocalLimitNote = "Local preview counter only (does not replace server-side cost enforcement)"
    override val aiViewPlans = "View plans"

    override val mortAvailableSavings = "Total available savings (€)"
    override val mortDesiredDownPayment = "Desired down payment (€)"
    override val mortMaxLtvTitle: (Int) -> String = { pct -> "Prudential LTV cap: $pct%" }
    override val mortMaxLtvAssumptionNote = "Configurable prudential assumption (does not guarantee bank approval)."
    override val mortRemainingSavings = "Remaining savings after purchase"
    override val mortSavingsShortfall = "Savings shortfall for purchase"
    override val mortLtvComparisonTitle = "Savings needed by financing tier"
    override val mortLtvPresetLabel: (Int) -> String = { pct -> "$pct% LTV mortgage" }
    override val mortCashPresetLabel = "Cash purchase (0% LTV)"
    override val mortOwnCashNeeded = "Own cash needed"
    override val mortFinancedAmount = "Loan"
    override val mortCoveredBySavings = "Covered"
    override val mortExtraSavingsNeeded: (String) -> String = { amt -> "Short by $amt" }
    override val mortBankApprovalDisclaimer = "Meeting these limits does not guarantee mortgage approval; final terms depend on valuation, underwriting, and FEIN."
    override val mortPrimaryAjdToggle: (Double) -> String = { pct -> "Apply reduced primary-home AJD (${pct}%)" }
    override val mortPrimaryAjdSub = "First primary residence within your region's statutory limits."
    override val mortTotalBaseJumpWarning = "Heads-up: in this region, crossing the threshold applies the higher rate to the FULL base (cliff jump, not marginal)."
    override val mortLtvExceededBanner: (String, Int) -> String = { actual, max -> "Financing at $actual% exceeds the $max% prudential cap. More savings or a public guarantee may be required." }
    override val mortConstraintSavings = "Available savings"
    override val mortConstraintIncome = "Monthly effort (35% DTI)"
    override val mortConstraintLtv = "Prudential LTV cap"
    override val mortMaxPriceConstraintLine: (String, String) -> String = { constraint, ltv -> "Binding limit: $constraint · Resulting LTV: $ltv" }
    override val errFixInvalidFields = "Please fix the highlighted fields before saving."
    override val errTitleRequired = "Please enter a valid title."
    override val errAmountPositive = "Amount must be greater than €0."
    override val errInvalidMonths = "Enter a valid number of months."
    override val aiConsentTitle = "Privacy consent (GDPR)"
    override val aiConsentBody = "Before using the AI assistant, confirm that you allow sending a minimized financial summary to FinanTool's secure backend and Gemini solely to generate personalized explanations and comparisons."
    override val aiConsentDataItems = listOf(
        "Monthly numeric summary: income, expenses, and available savings",
        "Top spending category totals (no merchant names or notes)",
        "Savings goal and mortgage scenario summaries (no custom labels)",
        "Your current question and recent chat messages",
        "Your email, name, phone number, and personal IDs are NOT sent",
    )
    override val aiConsentAccept = "Accept & use AI"
    override val aiConsentDecline = "Decline"
    override val aiConsentDeclinedTitle = "AI assistant paused"
    override val aiConsentDeclinedBody = "No financial data is sent to Gemini without your explicit consent. You can enable it anytime."
    override val aiConsentEnableAgain = "Review consent"
    override val aiConsentRevoke = "Revoke AI consent"
    override val aiConsentRequiredSnack = "Please accept the privacy notice before using the AI assistant."
    override val aiLocalQuotaDisclaimer = "Quotas and consent are enforced authoritatively by the server."

    override val aiBackendNotConfiguredTitle = "AI backend not configured"
    override val aiBackendNotConfiguredBody = "This build has no HTTPS staging/production URL configured yet (FINANTOOL_API_BASE_URL). Direct Android-to-Gemini calls are disabled for security."
    override val aiBackendNotConnectedBadge = "No backend"
    override val aiServerPausedBadge = "AI paused"
    override val aiPlanQuotaLine: (String, Int, Int, Int) -> String = { plan, used, limit, remaining -> "Plan $plan · $used/$limit used · $remaining left" }
    override val aiQuotaLoading = "Checking quota…"
    override val aiEmailNotVerifiedError = "Please verify your email address before using the AI assistant."
    override val aiUnauthorizedError = "Your session has expired. Please sign in again."
    override val aiAppCheckError = "Could not verify app integrity (App Check)."
    override val aiForbiddenError = "You do not have permission to run this request."
    override val aiConflictInFlightError = "A request with this idempotency key is already in progress. Please wait or retry."
    override val aiServiceDisabledTitle = "AI assistant temporarily disabled"
    override val aiServiceDisabledBody = "The server has temporarily paused the AI service. Your financial data remains safe and available."
    override val aiNetworkError = "Network error. Check your connection and try again."
    override val aiBadRequestError = "Your message exceeds allowed size or format limits."
    override val aiRetryAction = "Retry"
    override val aiConsentSyncFailed = "Could not sync your consent choice with the server."
    override val aiConsentBackendNote = "Your choice is recorded on the FinanTool backend before any prompt is sent."
}
