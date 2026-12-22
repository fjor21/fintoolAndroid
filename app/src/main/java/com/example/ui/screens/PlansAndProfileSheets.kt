package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.PlanTier
import com.example.data.model.SpanishRegion
import com.example.data.model.UserProfile
import com.example.data.network.BackendApiFactory
import com.example.data.network.BackendConnectionStatus
import com.example.ui.components.RegionDropdownSelector
import com.example.ui.components.StatusPill
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.Amber700
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlansBottomSheet(
    profileTier: PlanTier,
    billingState: com.example.ui.BillingUiState,
    onSelectBasePlan: (String) -> Unit,
    onSubscribeClicked: () -> Unit,
    onRestorePurchases: () -> Unit,
    onRetryPendingVerification: () -> Unit,
    onRefreshBilling: () -> Unit,
    onDismissFeedback: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var openPlayError by remember { mutableStateOf(false) }

    val effectiveTier = if (billingState.isAuthoritative) billingState.activePlanTier else profileTier
    val isLegacyTier = effectiveTier == PlanTier.HOMEBUYER_KIT || effectiveTier == PlanTier.BUNDLE
    // Premium entitlement is decided strictly by authoritative backend `entitled` / `hasPremium`.
    val isPremiumEffective = billingState.hasActivePremium
    val aiQuotaDisplay = billingState.aiDailyLimit ?: if (isPremiumEffective) {
        com.example.data.billing.BillingCatalog.AI_DAILY_LIMIT_PREMIUM
    } else {
        com.example.data.billing.BillingCatalog.AI_DAILY_LIMIT_FREE
    }

    val statusText = when (billingState.subscriptionStatus) {
        com.example.data.billing.SubscriptionLifecycleStatus.ACTIVE -> strings.billingStatusActive
        com.example.data.billing.SubscriptionLifecycleStatus.IN_GRACE_PERIOD -> strings.billingStatusGrace
        com.example.data.billing.SubscriptionLifecycleStatus.CANCELED ->
            if (isPremiumEffective) strings.billingStatusCanceled else strings.billingStatusExpired
        com.example.data.billing.SubscriptionLifecycleStatus.PENDING -> strings.billingStatusPending
        com.example.data.billing.SubscriptionLifecycleStatus.INCOMPLETE -> strings.billingStatusIncomplete
        com.example.data.billing.SubscriptionLifecycleStatus.ON_HOLD -> strings.billingStatusOnHold
        com.example.data.billing.SubscriptionLifecycleStatus.PAUSED -> strings.billingStatusPaused
        com.example.data.billing.SubscriptionLifecycleStatus.EXPIRED -> strings.billingStatusExpired
        com.example.data.billing.SubscriptionLifecycleStatus.REVOKED -> strings.billingStatusRevoked
        com.example.data.billing.SubscriptionLifecycleStatus.FREE -> strings.billingStatusFree
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(strings.plansTitle, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(strings.plansSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            // Authoritative status card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isPremiumEffective) Navy900 else MaterialTheme.colorScheme.surface,
                border = if (isPremiumEffective) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("billing_status_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isPremiumEffective) strings.planPremiumName else strings.planFreeName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isPremiumEffective) PureWhite else MaterialTheme.colorScheme.onSurface,
                        )
                        StatusPill(
                            text = statusText,
                            containerColor = when {
                                isPremiumEffective -> Emerald500
                                billingState.subscriptionStatus == com.example.data.billing.SubscriptionLifecycleStatus.PENDING ||
                                    billingState.subscriptionStatus == com.example.data.billing.SubscriptionLifecycleStatus.INCOMPLETE -> AmberContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = when {
                                isPremiumEffective -> Navy900
                                billingState.subscriptionStatus == com.example.data.billing.SubscriptionLifecycleStatus.PENDING ||
                                    billingState.subscriptionStatus == com.example.data.billing.SubscriptionLifecycleStatus.INCOMPLETE -> Amber700
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Text(
                        text = strings.billingAiQuotaLine(aiQuotaDisplay),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPremiumEffective) PureWhite.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    billingState.expiryTime?.takeIf { it.isNotBlank() }?.let { expiry ->
                        Text(
                            text = strings.billingExpiryLabel(expiry),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isPremiumEffective) PureWhite.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (isPremiumEffective && billingState.cancelAtPeriodEnd) {
                        Text(
                            text = strings.billingCancelAtPeriodEndNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = Emerald500,
                        )
                    }
                    if (isLegacyTier) {
                        Text(
                            text = strings.billingLegacyNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isPremiumEffective) Emerald500 else Emerald700,
                        )
                    }
                }
            }

            if (!billingState.isBackendConfigured) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AmberContainer,
                    modifier = Modifier.fillMaxWidth().testTag("billing_unconfigured_banner"),
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = Amber700, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.billingBackendUnconfigured, style = MaterialTheme.typography.bodySmall, color = Amber700)
                    }
                }
            }

            // Feedback banner (purchase result, pending, conflict, network error)
            billingState.feedback?.let { fb ->
                val isPositive = fb is com.example.ui.BillingFeedback.PurchaseSuccess ||
                    fb is com.example.ui.BillingFeedback.RestoreSuccess
                val message = when (fb) {
                    com.example.ui.BillingFeedback.BackendNotConfigured -> strings.billingBackendUnconfigured
                    com.example.ui.BillingFeedback.PurchaseSuccess -> strings.billingFbSuccess
                    com.example.ui.BillingFeedback.PurchasePending -> strings.billingFbPending
                    com.example.ui.BillingFeedback.PurchaseCanceled -> strings.billingFbCanceled
                    com.example.ui.BillingFeedback.RestoreSuccess -> strings.billingFbRestoreSuccess
                    com.example.ui.BillingFeedback.RestoreNothingFound -> strings.billingFbRestoreEmpty
                    com.example.ui.BillingFeedback.PlayUnavailable -> strings.billingFbPlayUnavailable
                    com.example.ui.BillingFeedback.ProductUnavailable -> strings.billingFbProductUnavailable
                    com.example.ui.BillingFeedback.AlreadyOwned -> strings.billingFbAlreadyOwned
                    com.example.ui.BillingFeedback.InvalidPurchase -> strings.billingFbInvalidPurchase
                    com.example.ui.BillingFeedback.ObfuscatedAccountMismatch -> strings.billingFbAccountMismatch
                    com.example.ui.BillingFeedback.TokenOwnedByOtherAccount -> strings.billingFbTokenOtherAccount
                    com.example.ui.BillingFeedback.Unauthorized -> strings.billingFbUnauthorized
                    com.example.ui.BillingFeedback.AppCheckFailed -> strings.billingFbAppCheck
                    com.example.ui.BillingFeedback.EmailNotVerified -> strings.billingFbEmailUnverified
                    com.example.ui.BillingFeedback.GooglePlayApiError -> strings.billingFbGooglePlayApiError
                    com.example.ui.BillingFeedback.Timeout -> strings.billingFbTimeout
                    com.example.ui.BillingFeedback.NetworkError -> strings.billingFbNetwork
                    com.example.ui.BillingFeedback.ServiceUnavailable -> strings.billingFbServiceUnavailable
                    com.example.ui.BillingFeedback.AccountRegistrationRequired -> strings.billingFbAccountRegistrationRequired
                    com.example.ui.BillingFeedback.VerificationRejected -> strings.billingFbRejected
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isPositive) Emerald100 else AmberContainer,
                    modifier = Modifier.fillMaxWidth().testTag("billing_feedback_banner"),
                    onClick = onDismissFeedback,
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = if (isPositive) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
                            contentDescription = null,
                            tint = if (isPositive) Emerald700 else Amber700,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isPositive) Emerald700 else Amber700,
                        )
                    }
                }
            }

            if (openPlayError) {
                Text(
                    text = strings.billingOpenPlayError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            // Monthly / Annual selectable cards using ONLY real Google Play ProductDetails prices
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlanBaseOptionCard(
                    label = strings.billingMonthlyLabel,
                    priceText = billingState.monthlyOffer?.formattedPrice ?: strings.billingPriceUnavailable,
                    hasRealPrice = billingState.monthlyOffer != null,
                    badge = null,
                    selected = billingState.selectedBasePlanId == com.example.data.billing.BillingCatalog.BASE_PLAN_MONTHLY,
                    onClick = { onSelectBasePlan(com.example.data.billing.BillingCatalog.BASE_PLAN_MONTHLY) },
                    modifier = Modifier.weight(1f).testTag("billing_plan_monthly"),
                )
                PlanBaseOptionCard(
                    label = strings.billingAnnualLabel,
                    priceText = billingState.annualOffer?.formattedPrice ?: strings.billingPriceUnavailable,
                    hasRealPrice = billingState.annualOffer != null,
                    badge = billingState.annualSavingsPercent?.let { strings.billingSaveBadge(it) },
                    selected = billingState.selectedBasePlanId == com.example.data.billing.BillingCatalog.BASE_PLAN_ANNUAL,
                    onClick = { onSelectBasePlan(com.example.data.billing.BillingCatalog.BASE_PLAN_ANNUAL) },
                    modifier = Modifier.weight(1f).testTag("billing_plan_annual"),
                )
            }

            // Included Premium benefits (same for monthly and annual)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.billingSameFeaturesNote, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    strings.planPremiumFeatures.forEach { feat ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = Emerald600, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(feat, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            Button(
                onClick = onSubscribeClicked,
                enabled = billingState.canStartPurchase,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("billing_subscribe_button"),
            ) {
                Text(
                    text = when {
                        billingState.isBusy -> strings.billingProcessingCta
                        billingState.isCurrentSelectionActive -> strings.billingCurrentPlanCta
                        else -> strings.billingSubscribeCta
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (billingState.canRetryVerification) {
                Button(
                    onClick = onRetryPendingVerification,
                    enabled = !billingState.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Emerald600,
                        contentColor = PureWhite,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("billing_retry_verify_button"),
                ) {
                    Text(strings.billingRetryVerifyCta, style = MaterialTheme.typography.labelLarge)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onRestorePurchases,
                    enabled = billingState.isBackendConfigured && !billingState.isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("billing_restore_button"),
                ) {
                    Text(strings.billingRestoreCta, style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onRefreshBilling,
                    enabled = !billingState.isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("billing_refresh_button"),
                ) {
                    Text(strings.billingRefreshCta, style = MaterialTheme.typography.labelMedium)
                }
            }

            // Official Google Play Store subscription management link (never cancels in-app)
            OutlinedButton(
                onClick = {
                    val uri = android.net.Uri.parse(
                        com.example.data.billing.BillingCatalog.manageSubscriptionsUrl(
                            packageName = context.packageName
                        )
                    )
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                    try {
                        context.startActivity(intent)
                        openPlayError = false
                    } catch (_: Exception) {
                        openPlayError = true
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("billing_manage_button"),
            ) {
                Text(strings.billingManageCta, style = MaterialTheme.typography.labelLarge)
            }

            Text(
                text = strings.billingAutoRenewDisclosure,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = strings.plansBillingNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlanBaseOptionCard(
    label: String,
    priceText: String,
    hasRealPrice: Boolean,
    badge: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (selected) Emerald600 else MaterialTheme.colorScheme.outlineVariant
    val bgColor = if (selected) Emerald100.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = priceText,
                style = if (hasRealPrice) {
                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = if (hasRealPrice) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (badge != null) {
                StatusPill(
                    text = badge,
                    containerColor = Emerald500,
                    contentColor = Navy900,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsBottomSheet(
    profile: UserProfile?,
    userEmail: String,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSaveProfile: (displayName: String, monthlyIncomeEur: Double, region: SpanishRegion, emergencyFundMonths: Int) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val currentLanguage = LocalAppLanguage.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var nameText by remember(profile) { mutableStateOf(profile?.displayName.orEmpty()) }
    var incomeText by remember(profile, currentLanguage) {
        mutableStateOf(
            if ((profile?.monthlyIncomeEur ?: 0.0) > 0.0) {
                com.example.domain.calc.LocalizedNumberParser.formatForInput(profile!!.monthlyIncomeEur, currentLanguage)
            } else {
                ""
            }
        )
    }
    var region by remember(profile) { mutableStateOf(profile?.regionEnum() ?: SpanishRegion.MADRID) }
    var efMonthsText by remember(profile) { mutableStateOf((profile?.emergencyFundMonths ?: 6L).toString()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(strings.profTitle, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            if (userEmail.isNotBlank()) {
                Text(userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Language Picker
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Language, contentDescription = strings.languageLabel, tint = Emerald600, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = currentLanguage == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text(lang.nativeName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier.testTag("profile_lang_${lang.code}"),
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                label = { Text(strings.profDisplayName) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
            )
            val incomeParsed = com.example.domain.calc.LocalizedNumberParser.parse(incomeText, currentLanguage, maxAbsValue = 1_000_000.0)
            val efParsed = com.example.domain.calc.LocalizedNumberParser.parseInt(efMonthsText, 1, 24)
            val canSaveProfile = incomeParsed.isValidOrEmpty() && efParsed is com.example.domain.calc.ParsedNumberResult.Valid

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = incomeText,
                    onValueChange = { incomeText = it },
                    label = { Text(strings.profBaselineIncome) },
                    isError = incomeParsed.isError,
                    supportingText = (incomeParsed as? com.example.domain.calc.ParsedNumberResult.Invalid)?.let {
                        { Text(com.example.domain.calc.LocalizedNumberParser.errorMessage(it.error, currentLanguage)) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).testTag("profile_income_input"),
                )
                OutlinedTextField(
                    value = efMonthsText,
                    onValueChange = { efMonthsText = it },
                    label = { Text(strings.profEfTarget) },
                    isError = efParsed.isError,
                    supportingText = (efParsed as? com.example.domain.calc.ParsedNumberResult.Invalid)?.let {
                        { Text(strings.errInvalidMonths) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.6f),
                )
            }

            RegionDropdownSelector(selectedRegion = region, onRegionSelected = { region = it })

            Button(
                onClick = {
                    if (canSaveProfile && efParsed is com.example.domain.calc.ParsedNumberResult.Valid) {
                        val inc = incomeParsed.validOrNull ?: 0.0
                        onSaveProfile(nameText.ifBlank { "FinanTool User" }, inc, region, efParsed.value.toInt())
                        onDismiss()
                    }
                },
                enabled = canSaveProfile,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_profile_button"),
                shape = RoundedCornerShape(14.dp),
            ) { Text(strings.profSave) }

            if (BuildConfig.DEBUG) {
                val scope = rememberCoroutineScope()
                var backendUrl by remember { mutableStateOf("") }
                var backendStatus by remember { mutableStateOf<BackendConnectionStatus>(BackendConnectionStatus.NotConfigured) }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(strings.profBackendTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(strings.profBackendSub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = backendUrl,
                    onValueChange = { backendUrl = it },
                    label = { Text(strings.profBackendUrlLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("debug_backend_url_input"),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val api = BackendApiFactory.create(backendUrl)
                            if (api == null) {
                                backendStatus = BackendConnectionStatus.Error(strings.profInvalidUrl)
                            } else {
                                backendStatus = BackendConnectionStatus.Checking
                                scope.launch {
                                    backendStatus = try {
                                        val resp = api.checkHealth()
                                        BackendConnectionStatus.Connected(resp.status.ifBlank { "OK" })
                                    } catch (e: Exception) {
                                        BackendConnectionStatus.Error(e.localizedMessage ?: strings.errorLabel)
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("debug_backend_health_button"),
                    ) {
                        Icon(Icons.Outlined.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.profTestHealth)
                    }
                    val statusLabel = when (val s = backendStatus) {
                        BackendConnectionStatus.NotConfigured -> strings.profNotConnected
                        BackendConnectionStatus.Checking -> strings.profChecking
                        is BackendConnectionStatus.Connected -> strings.profConnected(s.statusText)
                        is BackendConnectionStatus.Error -> s.message
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (backendStatus) {
                            is BackendConnectionStatus.Connected -> Emerald600
                            is BackendConnectionStatus.Error -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.profSignOut)
            }
        }
    }
}
