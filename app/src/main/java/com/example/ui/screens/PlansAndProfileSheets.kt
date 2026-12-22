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
import com.example.data.billing.BillingCatalog
import com.example.data.billing.BillingProductType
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
    activeTier: PlanTier,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(strings.plansTitle, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(strings.plansSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Surface(shape = RoundedCornerShape(14.dp), color = AmberContainer, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = Amber700, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.plansBillingNotice, style = MaterialTheme.typography.bodySmall, color = Amber700)
                }
            }

            BillingCatalog.products.forEach { product ->
                val isCurrent = activeTier == product.tier
                val highlight = product.type == BillingProductType.SUBSCRIPTION
                val (localizedTitle, periodLabel, badgeText, featuresList) = when (product.tier) {
                    PlanTier.FREE -> Quad(strings.planFreeName, strings.planFreePeriod, null, strings.planFreeFeatures)
                    PlanTier.PREMIUM -> Quad(strings.planPremiumName, strings.planPremiumPeriod, strings.planPremiumBadge, strings.planPremiumFeatures)
                    PlanTier.HOMEBUYER_KIT -> Quad(strings.planKitName, strings.planKitPeriod, strings.planKitBadge, strings.planKitFeatures)
                    PlanTier.BUNDLE -> Quad(strings.planBundleName, "", null, product.features)
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (highlight) Navy900 else MaterialTheme.colorScheme.surface,
                    border = if (highlight) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = localizedTitle,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (highlight) PureWhite else MaterialTheme.colorScheme.onSurface,
                            )
                            badgeText?.let { badge ->
                                StatusPill(
                                    text = badge,
                                    containerColor = if (highlight) Emerald500 else Emerald100,
                                    contentColor = if (highlight) Navy900 else Emerald700,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = product.priceDisplay,
                                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (highlight) PureWhite else MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = periodLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (highlight) PureWhite.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 5.dp),
                            )
                        }
                        featuresList.forEach { feat ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = if (highlight) Emerald500 else Emerald600, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(feat, style = MaterialTheme.typography.bodyMedium, color = if (highlight) PureWhite.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {},
                            enabled = false,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(
                                disabledContainerColor = if (highlight) PureWhite.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                                disabledContentColor = if (highlight) PureWhite.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        ) {
                            Text(if (isCurrent) strings.plansCurrent else strings.plansPendingBtn, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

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
    val scope = rememberCoroutineScope()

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

    var backendUrl by remember { mutableStateOf("") }
    var backendStatus by remember { mutableStateOf<BackendConnectionStatus>(BackendConnectionStatus.NotConfigured) }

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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(strings.profBackendTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.profBackendSub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = backendUrl,
                onValueChange = { backendUrl = it },
                label = { Text(strings.profBackendUrlLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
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
