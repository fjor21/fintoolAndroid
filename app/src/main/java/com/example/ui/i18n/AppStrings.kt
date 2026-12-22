package com.example.ui.i18n

import androidx.compose.runtime.Immutable

/**
 * Application string table interface.
 *
 * Implemented as singleton objects ([SpanishStrings], [EnglishStrings]) instead of a `data class`
 * so the bytecode never exceeds the JVM/ART 255-parameter method signature limit.
 */
@Immutable
interface FinanToolStrings {
    // Common
    val ok: String
    val cancel: String
    val save: String
    val add: String
    val create: String
    val delete: String
    val deposit: String
    val perMonthShort: String
    val monthsShort: String
    val yearsShort: String
    val spain: String
    val languageLabel: String

    // Navigation Tabs
    val navHome: String
    val navMortgage: String
    val navSavings: String
    val navExpenses: String
    val navAi: String

    // Auth Screen
    val authHeadline: String
    val authSubtitle: String
    val authFeat1Title: String
    val authFeat1Sub: String
    val authFeat2Title: String
    val authFeat2Sub: String
    val authFeat3Title: String
    val authFeat3Sub: String
    val authContinueGoogle: String
    val authCheckingSession: String
    val authSigningIn: String
    val authFooterSecurity: String

    // Home Dashboard
    val homeGreetingPrefix: String
    val homeFallbackName: String
    val homePlanSuffix: String
    val homePlansChip: String
    val homeAvailableSavings: String
    val homeSavedBadgeSuffix: String
    val homeIncomeHint: String
    val homeMonthlyIncome: String
    val homeMonthlyExpenses: String
    val quickLog: String
    val quickMortgage: String
    val quickGoals: String
    val quickAskAi: String
    val quickAiPrompt: String
    val homeEfTitle: String
    val homeEfTargetPrefix: String
    val homeEfTargetSuffix: String
    val homeEfSavedSuffix: String
    val homeEfGoalPrefix: String
    val homeEfAddExpenses: String
    val homeSpotlightBadge: String
    val homeSpotlightTitle: String
    val homeSpotlightSub: String
    val homeGoalsTitle: String
    val homeManage: String
    val homeNoGoalsTitle: String
    val homeNoGoalsSub: String
    val homeCreateGoal: String
    val homeRecentTitle: String
    val homeSeeAll: String
    val homeNoEntriesTitle: String
    val homeNoEntriesSub: String
    val homeAddTransaction: String
    val homeOf: String

    // Mortgage Calculator
    val mortTitle: String
    val mortSubtitle: String
    val mortEstMonthly: String
    val mortLoan: String
    val mortLtv: String
    val mortCashNeeded: String
    val mortDti: String
    val mortLtvWarning: String
    val mortParamsTitle: String
    val mortPropertyPrice: String
    val mortDownPayment: String
    val mortInterestTin: String
    val mortDurationPrefix: String
    val mortRateType: String
    val mortCondition: String
    val mortRegionLabel: String
    val mortYoungBuyerTitle: String
    val mortYoungBuyerSub: (Double) -> String
    val mortAffordTitle: String
    val mortNetIncome: String
    val mortExistingDebt: String
    val mortCostsTitle: (String) -> String
    val mortNotary: String
    val mortRegistry: String
    val mortGestoria: String
    val mortValuation: String
    val mortTotalTaxesFees: String
    val mortTotalCash: String
    val mortTotalInterest: (Int) -> String
    val mortMaxAffordable: String
    val mortEstimateNote: String
    val mortAmortTitle: String
    val mortPrincipal: String
    val mortInterest: String
    val mortSaveScenario: String
    val mortAiCompare: String
    val mortSavedTitle: (Int) -> String
    val mortNoScenariosTitle: String
    val mortNoScenariosSub: String
    val mortSaveDialogTitle: String
    val mortScenarioLabel: String
    val mortScenarioHint: String
    val mortMonthlyCol: String
    val mortDefaultLabel: String

    // Savings Planner
    val savTitle: String
    val savSubtitle: String
    val savNewGoal: String
    val savTotalSaved: String
    val savMonthlyPace: String
    val savActiveGoals: String
    val savEfTitle: String
    val savEfShortfall: (String) -> String
    val savEfFullyFunded: (String) -> String
    val savEfNeedExpenses: (Int) -> String
    val savProjectionsTitle: String
    val savNoGoalsTitle: String
    val savNoGoalsSub: String
    val savAddFirstGoal: String
    val savOnTrack: String
    val savNeedsMore: (String) -> String
    val savOver50Yrs: String
    val savGoalReached: String
    val savMonthsToTarget: (Int) -> String
    val savProjected: (String) -> String
    val savInterestEarned: (String) -> String
    val savNewGoalDialogTitle: String
    val savGoalName: String
    val savGoalNameHint: String
    val savTarget: String
    val savSaved: String
    val savMonthly: String
    val savApy: String
    val savHorizonMonths: String
    val savDepositTitle: (String) -> String
    val savDepositAmount: String
    val savApyHorizonLine: (String, Double, Long) -> String

    // Expense Tracker
    val expTitle: String
    val expSubtitle: String
    val expSpent: String
    val expIncome: String
    val expExpenses: String
    val expNet: String
    val expTopPrefix: String
    val expBudgetsTitle: String
    val expSetLimit: String
    val expNoBudgetsTitle: (String) -> String
    val expNoBudgetsSub: String
    val expTransactionsTitle: String
    val expFilterAll: String
    val expFilterIncome: String
    val expFilterExpense: String
    val expNoEntriesTitle: String
    val expNoEntriesSub: (String) -> String
    val expAddEntry: String
    val expDescription: String
    val expAmount: String
    val expNoteOptional: String
    val expCategory: String
    val expBudgetDialogTitle: String
    val expMonthlyLimit: String

    // AI Assistant
    val aiSubtitle: String
    val aiClear: String
    val aiEmptyTitle: String
    val aiEmptySub: String
    val aiAnalyzing: String
    val aiInputHint: String
    val aiSuggestedPrompts: List<String>

    // Plans & Profile
    val plansTitle: String
    val plansSubtitle: String
    val plansBillingNotice: String
    val plansCurrent: String
    val plansPendingBtn: String
    val planFreeName: String
    val planFreePeriod: String
    val planFreeFeatures: List<String>
    val planPremiumName: String
    val planPremiumPeriod: String
    val planPremiumBadge: String
    val planPremiumFeatures: List<String>
    val planKitName: String
    val planKitPeriod: String
    val planKitBadge: String
    val planKitFeatures: List<String>
    val planBundleName: String
    val billingMonthlyLabel: String
    val billingAnnualLabel: String
    val billingSaveBadge: (Int) -> String
    val billingPriceUnavailable: String
    val billingSubscribeCta: String
    val billingProcessingCta: String
    val billingCurrentPlanCta: String
    val billingRestoreCta: String
    val billingManageCta: String
    val billingRefreshCta: String
    val billingBackendUnconfigured: String
    val billingAutoRenewDisclosure: String
    val billingSameFeaturesNote: String
    val billingAiQuotaLine: (Int) -> String
    val billingLegacyNote: String
    val billingStatusActive: String
    val billingStatusGrace: String
    val billingStatusCanceled: String
    val billingStatusPending: String
    val billingStatusIncomplete: String
    val billingStatusOnHold: String
    val billingStatusPaused: String
    val billingStatusExpired: String
    val billingStatusRevoked: String
    val billingStatusFree: String
    val billingExpiryLabel: (String) -> String
    val billingCancelAtPeriodEndNote: String
    val billingRetryVerifyCta: String
    val billingFbSuccess: String
    val billingFbPending: String
    val billingFbCanceled: String
    val billingFbRestoreSuccess: String
    val billingFbRestoreEmpty: String
    val billingFbPlayUnavailable: String
    val billingFbProductUnavailable: String
    val billingFbAlreadyOwned: String
    val billingFbInvalidPurchase: String
    val billingFbAccountMismatch: String
    val billingFbTokenOtherAccount: String
    val billingFbUnauthorized: String
    val billingFbAppCheck: String
    val billingFbEmailUnverified: String
    val billingFbGooglePlayApiError: String
    val billingFbTimeout: String
    val billingFbNetwork: String
    val billingFbServiceUnavailable: String
    val billingFbAccountRegistrationRequired: String
    val billingFbRejected: String
    val billingOpenPlayError: String

    val profTitle: String
    val profDisplayName: String
    val profBaselineIncome: String
    val profEfTarget: String
    val profSave: String
    val profBackendTitle: String
    val profBackendSub: String
    val profBackendUrlLabel: String
    val profTestHealth: String
    val profNotConnected: String
    val profChecking: String
    val profConnected: (String) -> String
    val profInvalidUrl: String
    val profSignOut: String

    // Enum Labels
    val txTypeIncome: String
    val txTypeExpense: String
    val catSalary: String
    val catFreelance: String
    val catRental: String
    val catInvestments: String
    val catOtherIncome: String
    val catHousing: String
    val catGroceries: String
    val catTransport: String
    val catDining: String
    val catUtilities: String
    val catHealth: String
    val catEntertainment: String
    val catShopping: String
    val catSubscriptions: String
    val catEducation: String
    val catSavingsTransfer: String
    val catOtherExpense: String
    val goalEmergency: String
    val goalHomeDeposit: String
    val goalTravel: String
    val goalRetirement: String
    val goalEducation: String
    val goalCustom: String
    val rateFixed: String
    val rateVariable: String
    val rateMixed: String
    val condResale: String
    val condNewBuild: String
    val affordComfortable: String
    val affordCaution: String
    val affordStretched: String
    val affordUnknown: String

    // Sprint 1 — Error, Auth & Snackbar Localization
    val errorLabel: String
    val sendLabel: String
    val errQuotaExceeded: String
    val errPermissionDenied: String
    val errCloudUnavailable: String
    val errInvalidInput: String
    val errCloudGeneric: String
    val authErrMissingActivity: String
    val authErrMissingConfig: String
    val authErrNoCredentials: String
    val authErrUnexpectedCredential: String
    val authErrSignInFailed: String
    val snackProfileUpdated: String
    val snackTxSaved: (String) -> String
    val snackTxRemoved: String
    val snackBudgetUpdated: (String) -> String
    val snackGoalAdded: String
    val snackGoalDeposit: (String) -> String
    val snackGoalDeleted: String
    val snackScenarioPriceMin: String
    val snackScenarioDownPaymentMax: String
    val snackScenarioSaved: (String) -> String
    val snackScenarioRemoved: String
    val snackScenarioLoaded: (String) -> String
    val snackAiCleared: String
    val snackAiSaveFailed: String

    // Sprint 1 — Income Breakdown & Tax Warnings
    val homeBaselinePlusExtra: (String, String) -> String
    val mortCatastroWarning: String
    val mortEligibilityCheckbox: String
    val mortNoReducedRate: String
    val mortTaxConfirmBadge: String
    val mortTaxVerifiedBadge: (String, String) -> String
    val mortTaxSourceLine: (String, String) -> String
    val mortAffordSavingsNote: (String, String) -> String

    // Sprint 1 — AI Usage Limits
    val aiRemainingBadge: (Int, Int) -> String
    val aiLimitReachedTitle: String
    val aiLimitReachedBody: (Int) -> String
    val aiCooldownMsg: (Int) -> String
    val aiEmptyResponse: String
    val aiTimeoutError: String
    val aiGenericError: String
    val aiLocalLimitNote: String
    val aiViewPlans: String

    // Sprint 2B — LTV, Savings Breakdown, Validation & RGPD AI Consent
    val mortAvailableSavings: String
    val mortDesiredDownPayment: String
    val mortMaxLtvTitle: (Int) -> String
    val mortMaxLtvAssumptionNote: String
    val mortRemainingSavings: String
    val mortSavingsShortfall: String
    val mortLtvComparisonTitle: String
    val mortLtvPresetLabel: (Int) -> String
    val mortCashPresetLabel: String
    val mortOwnCashNeeded: String
    val mortFinancedAmount: String
    val mortCoveredBySavings: String
    val mortExtraSavingsNeeded: (String) -> String
    val mortBankApprovalDisclaimer: String
    val mortPrimaryAjdToggle: (Double) -> String
    val mortPrimaryAjdSub: String
    val mortTotalBaseJumpWarning: String
    val mortLtvExceededBanner: (String, Int) -> String
    val mortConstraintSavings: String
    val mortConstraintIncome: String
    val mortConstraintLtv: String
    val mortMaxPriceConstraintLine: (String, String) -> String
    val errFixInvalidFields: String
    val errTitleRequired: String
    val errAmountPositive: String
    val errInvalidMonths: String
    val aiConsentTitle: String
    val aiConsentBody: String
    val aiConsentDataItems: List<String>
    val aiConsentAccept: String
    val aiConsentDecline: String
    val aiConsentDeclinedTitle: String
    val aiConsentDeclinedBody: String
    val aiConsentEnableAgain: String
    val aiConsentRevoke: String
    val aiConsentRequiredSnack: String
    val aiLocalQuotaDisclaimer: String

    // Sprint 3C — Backend AI Integration, Authoritative Quotas & Error States
    val aiBackendNotConfiguredTitle: String
    val aiBackendNotConfiguredBody: String
    val aiBackendNotConnectedBadge: String
    val aiServerPausedBadge: String
    val aiPlanQuotaLine: (String, Int, Int, Int) -> String
    val aiQuotaLoading: String
    val aiEmailNotVerifiedError: String
    val aiUnauthorizedError: String
    val aiAppCheckError: String
    val aiForbiddenError: String
    val aiConflictInFlightError: String
    val aiServiceDisabledTitle: String
    val aiServiceDisabledBody: String
    val aiNetworkError: String
    val aiBadRequestError: String
    val aiRetryAction: String
    val aiConsentSyncFailed: String
    val aiConsentBackendNote: String
}
