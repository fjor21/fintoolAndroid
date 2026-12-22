package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MortgageRateType
import com.example.data.model.MortgageScenario
import com.example.data.model.PropertyCondition
import com.example.data.model.UiState
import com.example.domain.calc.AffordabilityConstraint
import com.example.domain.calc.AffordabilityStatus
import com.example.domain.calc.CurrencyFormatters
import com.example.domain.calc.LocalizedNumberParser
import com.example.domain.calc.LtvSavingsRequirement
import com.example.domain.calc.ParsedNumberResult
import com.example.domain.calc.SpanishMortgageEngine
import com.example.domain.calc.SpanishTaxRules
import com.example.domain.calc.TaxVerificationStatus
import com.example.ui.MortgageCalculatorInput
import com.example.ui.components.AmortizationChart
import com.example.ui.components.ChartLegendDot
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FintechCard
import com.example.ui.components.NavyHeroCard
import com.example.ui.components.RegionDropdownSelector
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalStrings
import com.example.ui.i18n.localizedLabel
import com.example.ui.theme.Amber700
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald700
import com.example.ui.theme.MoneyDisplayStyle
import com.example.ui.theme.MoneyValueStyle
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Slate400
import com.example.ui.theme.SoftRose
import com.example.ui.theme.SoftRoseContainer

private val LTV_PRESETS = listOf(70.0, 80.0, 90.0, 100.0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MortgageCalculatorScreen(
    input: MortgageCalculatorInput,
    scenariosState: UiState<List<MortgageScenario>>,
    onUpdateInput: ((MortgageCalculatorInput) -> MortgageCalculatorInput) -> Unit,
    onSaveScenario: (String?) -> Unit,
    onDeleteScenario: (String) -> Unit,
    onLoadScenario: (MortgageScenario) -> Unit,
    onAskAiCompare: (String) -> Unit,
) {
    val strings = LocalStrings.current
    val lang = LocalAppLanguage.current

    val priceParsed = remember(input.propertyPriceText, lang) { input.propertyPriceParsed(lang) }
    val savingsParsed = remember(input.availableSavingsText, lang) { input.availableSavingsParsed(lang) }
    val downParsed = remember(input.downPaymentText, lang) { input.downPaymentParsed(lang) }
    val rateParsed = remember(input.interestRateText, lang) { input.interestRateParsed(lang) }
    val incomeParsed = remember(input.monthlyIncomeText, lang) { input.monthlyIncomeParsed(lang) }
    val debtParsed = remember(input.existingDebtText, lang) { input.existingDebtParsed(lang) }
    val hasErrors = remember(input, lang) { input.hasValidationErrors(lang) }

    val result = remember(input, lang) { input.compute(lang) }
    val scenarios = (scenariosState as? UiState.Success)?.data.orEmpty()
    var showSaveDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("mortgage_calculator_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column {
                    Text(
                        text = strings.mortTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = strings.mortSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                NavyHeroCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = strings.mortEstMonthly,
                                style = MaterialTheme.typography.labelLarge,
                                color = Slate400,
                            )
                            val (pillBg, pillFg) = when (result.affordabilityStatus) {
                                AffordabilityStatus.COMFORTABLE -> Emerald500.copy(alpha = 0.22f) to Emerald400
                                AffordabilityStatus.CAUTION -> AmberContainer.copy(alpha = 0.9f) to Amber700
                                AffordabilityStatus.STRETCHED -> SoftRoseContainer.copy(alpha = 0.95f) to SoftRose
                                AffordabilityStatus.UNKNOWN -> PureWhite.copy(alpha = 0.14f) to Slate400
                            }
                            StatusPill(
                                text = result.affordabilityStatus.localizedLabel(strings),
                                containerColor = pillBg,
                                contentColor = pillFg,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${CurrencyFormatters.formatEur(result.monthlyPaymentEur)}${strings.perMonthShort}",
                            style = MoneyDisplayStyle,
                            color = PureWhite,
                            modifier = Modifier.testTag("mortgage_monthly_payment"),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            MiniHeroMetric(strings.mortLoan, CurrencyFormatters.formatCompactEur(result.loanPrincipalEur))
                            MiniHeroMetric(strings.mortLtv, CurrencyFormatters.formatPercent(result.ltvPct))
                            MiniHeroMetric(strings.mortCashNeeded, CurrencyFormatters.formatCompactEur(result.totalCashNeededEur))
                            MiniHeroMetric(
                                strings.mortDti,
                                if ((incomeParsed.validOrNull ?: 0.0) > 0) CurrencyFormatters.formatPercent(result.debtToIncomePct) else "—",
                            )
                        }
                        if (result.exceedsStandardLtv) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(AmberContainer.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                                    .testTag("mortgage_ltv_warning_banner"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = Color(0xFFFCD34D),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.mortLtvExceededBanner(
                                        CurrencyFormatters.formatPercent(result.ltvPct),
                                        result.maxLtvAssumptionPct.toInt(),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFDE68A),
                                )
                            }
                        }
                    }
                }
            }

            item {
                FintechCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = strings.mortParamsTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NumericValidatedField(
                                value = input.propertyPriceText,
                                onValueChange = { txt -> onUpdateInput { it.copy(propertyPriceText = txt) } },
                                label = strings.mortPropertyPrice,
                                parsed = priceParsed,
                                lang = lang,
                                modifier = Modifier.weight(1f).testTag("mortgage_price_input"),
                            )
                            NumericValidatedField(
                                value = input.availableSavingsText,
                                onValueChange = { txt -> onUpdateInput { it.copy(availableSavingsText = txt) } },
                                label = strings.mortAvailableSavings,
                                parsed = savingsParsed,
                                lang = lang,
                                modifier = Modifier.weight(1f).testTag("mortgage_savings_input"),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NumericValidatedField(
                                value = input.downPaymentText,
                                onValueChange = { txt -> onUpdateInput { it.copy(downPaymentText = txt) } },
                                label = strings.mortDesiredDownPayment,
                                parsed = downParsed,
                                lang = lang,
                                modifier = Modifier.weight(1f).testTag("mortgage_down_payment_input"),
                            )
                            NumericValidatedField(
                                value = input.interestRateText,
                                onValueChange = { txt -> onUpdateInput { it.copy(interestRateText = txt) } },
                                label = strings.mortInterestTin,
                                parsed = rateParsed,
                                lang = lang,
                                modifier = Modifier.weight(1f).testTag("mortgage_rate_input"),
                            )
                        }

                        Column {
                            Text(
                                text = "${strings.mortDurationPrefix} ${input.durationYears} ${strings.yearsShort}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Slider(
                                value = input.durationYears.toFloat(),
                                onValueChange = { v -> onUpdateInput { it.copy(durationYears = v.toInt()) } },
                                valueRange = 5f..40f,
                                steps = 34,
                                colors = SliderDefaults.colors(
                                    thumbColor = Emerald500,
                                    activeTrackColor = Emerald500,
                                ),
                                modifier = Modifier.testTag("mortgage_duration_slider"),
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = strings.mortMaxLtvTitle(input.maxLtvPct.toInt()),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LTV_PRESETS.forEach { preset ->
                                    FilterChip(
                                        selected = input.maxLtvPct.toInt() == preset.toInt(),
                                        onClick = { onUpdateInput { it.copy(maxLtvPct = preset) } },
                                        label = { Text("${preset.toInt()}%") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        modifier = Modifier.testTag("ltv_preset_${preset.toInt()}"),
                                    )
                                }
                            }
                            Text(
                                text = strings.mortMaxLtvAssumptionNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Text(
                            text = strings.mortRateType,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MortgageRateType.entries.forEach { rt ->
                                FilterChip(
                                    selected = input.rateType == rt,
                                    onClick = { onUpdateInput { it.copy(rateType = rt) } },
                                    label = { Text(rt.localizedLabel(strings)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                )
                            }
                        }

                        Text(
                            text = strings.mortCondition,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PropertyCondition.entries.forEach { cond ->
                                FilterChip(
                                    selected = input.condition == cond,
                                    onClick = { onUpdateInput { it.copy(condition = cond) } },
                                    label = { Text(cond.localizedLabel(strings)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                        selectedLabelColor = PureWhite,
                                    ),
                                )
                            }
                        }

                        RegionDropdownSelector(
                            selectedRegion = input.region,
                            onRegionSelected = { region -> onUpdateInput { it.copy(region = region) } },
                        )

                        val taxRule = remember(input.region) { SpanishTaxRules.ruleFor(input.region) }
                        if (input.condition == PropertyCondition.RESALE) {
                            val reducedRule = taxRule.reducedResaleRule
                            if (reducedRule != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = strings.mortYoungBuyerTitle,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = if (lang == AppLanguage.ES) reducedRule.summaryEs else reducedRule.summaryEn,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Switch(
                                            checked = input.youngBuyerDiscount,
                                            onCheckedChange = { checked ->
                                                onUpdateInput {
                                                    it.copy(
                                                        youngBuyerDiscount = checked,
                                                        eligibilityConfirmed = if (checked) it.eligibilityConfirmed else false,
                                                    )
                                                }
                                            },
                                            modifier = Modifier.testTag("mortgage_young_buyer_switch"),
                                        )
                                    }
                                    if (input.youngBuyerDiscount) {
                                        EligibilityConfirmBox(
                                            checked = input.eligibilityConfirmed,
                                            onCheckedChange = { confirmed ->
                                                onUpdateInput { it.copy(eligibilityConfirmed = confirmed) }
                                            },
                                            title = strings.mortEligibilityCheckbox,
                                            detail = if (lang == AppLanguage.ES) reducedRule.eligibilityEs else reducedRule.eligibilityEn,
                                            testTag = "mortgage_eligibility_checkbox",
                                        )
                                    }
                                }
                            } else {
                                InfoStrip(strings.mortNoReducedRate)
                            }
                        } else {
                            // NEW_BUILD: support distinct primary-residence AJD (e.g. CLM 0.75%) vs youth AJD (0.25%)
                            val primaryAjd = taxRule.primaryResidenceAjdRule
                            val youthAjd = taxRule.youthNewBuildAjdRule
                            if (primaryAjd != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.mortPrimaryAjdToggle(primaryAjd.ratePct),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = if (lang == AppLanguage.ES) primaryAjd.eligibilityEs else primaryAjd.eligibilityEn,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = input.primaryResidenceAjdConfirmed,
                                        onCheckedChange = { checked ->
                                            onUpdateInput { it.copy(primaryResidenceAjdConfirmed = checked) }
                                        },
                                        modifier = Modifier.testTag("mortgage_primary_ajd_switch"),
                                    )
                                }
                            }
                            if (youthAjd != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (lang == AppLanguage.ES) youthAjd.labelEs else youthAjd.labelEn,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = if (lang == AppLanguage.ES) youthAjd.eligibilityEs else youthAjd.eligibilityEn,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Switch(
                                            checked = input.youngBuyerDiscount,
                                            onCheckedChange = { checked ->
                                                onUpdateInput {
                                                    it.copy(
                                                        youngBuyerDiscount = checked,
                                                        eligibilityConfirmed = if (checked) it.eligibilityConfirmed else false,
                                                    )
                                                }
                                            },
                                        )
                                    }
                                    if (input.youngBuyerDiscount) {
                                        EligibilityConfirmBox(
                                            checked = input.eligibilityConfirmed,
                                            onCheckedChange = { confirmed ->
                                                onUpdateInput { it.copy(eligibilityConfirmed = confirmed) }
                                            },
                                            title = strings.mortEligibilityCheckbox,
                                            detail = if (lang == AppLanguage.ES) youthAjd.eligibilityEs else youthAjd.eligibilityEn,
                                            testTag = "mortgage_ajd_youth_checkbox",
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text(
                            text = strings.mortAffordTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NumericValidatedField(
                                value = input.monthlyIncomeText,
                                onValueChange = { txt -> onUpdateInput { it.copy(monthlyIncomeText = txt) } },
                                label = strings.mortNetIncome,
                                parsed = incomeParsed,
                                lang = lang,
                                modifier = Modifier.weight(1f).testTag("mortgage_income_input"),
                            )
                            NumericValidatedField(
                                value = input.existingDebtText,
                                onValueChange = { txt -> onUpdateInput { it.copy(existingDebtText = txt) } },
                                label = strings.mortExistingDebt,
                                parsed = debtParsed,
                                lang = lang,
                                modifier = Modifier.weight(1f).testTag("mortgage_debt_input"),
                            )
                        }
                    }
                }
            }

            // Transparent breakdown card
            item {
                val c = result.purchaseCosts
                val taxRule = remember(input.region) { SpanishTaxRules.ruleFor(input.region) }
                FintechCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = strings.mortCostsTitle(input.region.displayName),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            val isVerified = c.verificationStatus == TaxVerificationStatus.VERIFIED_OFFICIAL_SOURCE
                            StatusPill(
                                text = if (isVerified) {
                                    strings.mortTaxVerifiedBadge(c.sourceName.substringBefore(" ("), c.effectivePeriod)
                                } else {
                                    strings.mortTaxConfirmBadge
                                },
                                containerColor = if (isVerified) Emerald100 else AmberContainer,
                                contentColor = if (isVerified) Emerald700 else Amber700,
                            )
                        }

                        CostBreakdownRow(strings.mortPropertyPrice, result.propertyPriceEur)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${strings.mortFinancedAmount} (${CurrencyFormatters.formatPercent(result.ltvPct)})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = CurrencyFormatters.formatEur(result.loanPrincipalEur),
                                style = MoneyValueStyle,
                                color = if (result.exceedsStandardLtv) Amber700 else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        CostBreakdownRow(strings.mortDesiredDownPayment, result.desiredDownPaymentEur)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        CostBreakdownRow("${c.taxLabel} (${CurrencyFormatters.formatPercent(c.taxRatePct)})", c.totalTaxesEur)
                        if (input.condition == PropertyCondition.NEW_BUILD) {
                            CostBreakdownRow("  · ${taxRule.newBuildTaxName} (${CurrencyFormatters.formatPercent(taxRule.newBuildTaxPct)})", c.transferTaxEur)
                            CostBreakdownRow("  · AJD (${CurrencyFormatters.formatPercent(c.ajdEffectiveRatePct)})", c.ajdTaxEur)
                        }
                        CostBreakdownRow(strings.mortNotary, c.notaryEur)
                        CostBreakdownRow(strings.mortRegistry, c.registryEur)
                        CostBreakdownRow(strings.mortGestoria, c.gestoriaEur)
                        CostBreakdownRow(strings.mortValuation, c.valuationEur)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CostBreakdownRow(strings.mortTotalTaxesFees, c.totalExpensesEur, bold = true)
                        CostBreakdownRow(
                            strings.mortOwnCashNeeded,
                            result.totalCashNeededEur,
                            bold = true,
                            valueColor = if (result.hasSufficientSavings) Emerald600 else SoftRose,
                        )
                        CostBreakdownRow(
                            if (result.hasSufficientSavings) strings.mortRemainingSavings else strings.mortSavingsShortfall,
                            if (result.hasSufficientSavings) result.remainingSavingsAfterPurchaseEur else -result.remainingSavingsAfterPurchaseEur,
                            bold = true,
                            valueColor = if (result.hasSufficientSavings) Emerald700 else SoftRose,
                        )
                        CostBreakdownRow(strings.mortTotalInterest(input.durationYears), result.totalInterestEur)

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CostBreakdownRow(strings.mortMaxAffordable, result.maxAffordablePriceEur, bold = true)
                        val constraintLabel = when (result.affordabilityBreakdown.bindingConstraint) {
                            AffordabilityConstraint.INCOME_DTI_LIMIT -> strings.mortConstraintIncome
                            AffordabilityConstraint.LTV_PRUDENTIAL_LIMIT -> strings.mortConstraintLtv
                            AffordabilityConstraint.INSUFFICIENT_SAVINGS,
                            AffordabilityConstraint.NONE -> strings.mortConstraintSavings
                        }
                        if (result.maxAffordablePriceEur > 0.0) {
                            Text(
                                text = strings.mortMaxPriceConstraintLine(
                                    constraintLabel,
                                    CurrencyFormatters.formatPercent(result.affordabilityBreakdown.ltvAtMaxPricePct),
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = strings.mortAffordSavingsNote(
                                    CurrencyFormatters.formatEurWhole(result.affordabilityBreakdown.purchaseExpensesAtMaxPriceEur),
                                    CurrencyFormatters.formatEurWhole(result.affordabilityBreakdown.downPaymentAfterExpensesEur),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (c.isTotalBaseJump) {
                            WarningStrip(strings.mortTotalBaseJumpWarning)
                        }
                        if (input.condition == PropertyCondition.RESALE) {
                            WarningStrip(strings.mortCatastroWarning)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (lang == AppLanguage.ES) taxRule.noteEs else taxRule.noteEn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = strings.mortTaxSourceLine(c.sourceName, c.effectivePeriod),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = strings.mortBankApprovalDisclaimer,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // LTV Savings Requirement Comparison Card (80%, 90%, Cash)
            item {
                FintechCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = strings.mortLtvComparisonTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        LtvRequirementRow(
                            label = strings.mortLtvPresetLabel(result.reqAtStandardLtv.financedPct.toInt()),
                            req = result.reqAtStandardLtv,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        LtvRequirementRow(
                            label = strings.mortLtvPresetLabel(result.reqAtHighLtv.financedPct.toInt()),
                            req = result.reqAtHighLtv,
                            warnAbove80 = true,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        LtvRequirementRow(
                            label = strings.mortCashPresetLabel,
                            req = result.reqAtCashPurchase,
                        )
                    }
                }
            }

            item {
                FintechCard {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = strings.mortAmortTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ChartLegendDot(Emerald500, strings.mortPrincipal)
                                ChartLegendDot(Color(0xFFD97706), strings.mortInterest)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        AmortizationChart(schedule = result.yearlySchedule)
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { showSaveDialog = true },
                        enabled = !hasErrors,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("save_mortgage_scenario_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.mortSaveScenario, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            val prompt = if (lang == AppLanguage.ES) {
                                if (scenarios.isNotEmpty()) {
                                    "Compara mis escenarios hipotecarios guardados en España y aconseja entre fija, mixta o variable."
                                } else {
                                    "Evalúa una vivienda de ${CurrencyFormatters.formatEurWhole(result.propertyPriceEur)} (${input.condition.localizedLabel(strings)}) en ${input.region.displayName} con entrada ${CurrencyFormatters.formatEurWhole(result.desiredDownPaymentEur)}, LTV ${CurrencyFormatters.formatPercent(result.ltvPct)}, ${rateParsed.validOrNull ?: 0.0}% ${input.rateType.localizedLabel(strings)} a ${input.durationYears} años (cuota ${CurrencyFormatters.formatEurWhole(result.monthlyPaymentEur)}/mes, efectivo necesario ${CurrencyFormatters.formatEurWhole(result.totalCashNeededEur)})."
                                }
                            } else {
                                if (scenarios.isNotEmpty()) {
                                    "Compare my saved mortgage scenarios in Spain and advise on fixed vs variable trade-offs."
                                } else {
                                    "Evaluate a ${CurrencyFormatters.formatEurWhole(result.propertyPriceEur)} ${input.condition.localizedLabel(strings)} home in ${input.region.displayName} with ${CurrencyFormatters.formatEurWhole(result.desiredDownPaymentEur)} down, ${CurrencyFormatters.formatPercent(result.ltvPct)} LTV, ${rateParsed.validOrNull ?: 0.0}% ${input.rateType.localizedLabel(strings)} for ${input.durationYears} years (payment ${CurrencyFormatters.formatEurWhole(result.monthlyPaymentEur)}/mo, upfront cash ${CurrencyFormatters.formatEurWhole(result.totalCashNeededEur)})."
                                }
                            }
                            onAskAiCompare(prompt)
                        },
                        enabled = !hasErrors,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("ask_ai_mortgage_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.mortAiCompare, maxLines = 1)
                    }
                }
            }

            item { SectionHeader(title = strings.mortSavedTitle(scenarios.size)) }

            if (scenarios.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.BookmarkAdd,
                        title = strings.mortNoScenariosTitle,
                        subtitle = strings.mortNoScenariosSub,
                    )
                }
            } else {
                items(scenarios, key = { it.id }) { sc ->
                    val scResult = remember(sc) { SpanishMortgageEngine.calculate(sc) }
                    FintechCard(onClick = { onLoadScenario(sc) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sc.label,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${sc.regionEnum().displayName} · ${sc.rateTypeEnum().localizedLabel(strings)} ${sc.annualInterestPct}% · ${sc.durationYears} ${strings.yearsShort}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onDeleteScenario(sc.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = strings.delete,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                ScenarioMetric(strings.mortMonthlyCol, "${CurrencyFormatters.formatEurWhole(scResult.monthlyPaymentEur)}${strings.perMonthShort}")
                                ScenarioMetric(strings.mortCashNeeded, CurrencyFormatters.formatCompactEur(scResult.totalCashNeededEur))
                                ScenarioMetric(strings.mortInterest, CurrencyFormatters.formatCompactEur(scResult.totalInterestEur))
                                StatusPill(
                                    text = "${strings.mortDti} ${scResult.debtToIncomePct.toInt()}%",
                                    containerColor = if (scResult.debtToIncomePct <= 35.0) Emerald100 else SoftRoseContainer,
                                    contentColor = if (scResult.debtToIncomePct <= 35.0) Emerald700 else SoftRose,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showSaveDialog) {
        var scenarioLabel by remember { mutableStateOf(strings.mortDefaultLabel) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(strings.mortSaveDialogTitle) },
            text = {
                OutlinedTextField(
                    value = scenarioLabel,
                    onValueChange = { scenarioLabel = it },
                    label = { Text(strings.mortScenarioLabel) },
                    placeholder = { Text(strings.mortScenarioHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("scenario_label_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveScenario(scenarioLabel)
                        showSaveDialog = false
                    },
                    modifier = Modifier.testTag("confirm_save_scenario_button"),
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
private fun NumericValidatedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    parsed: ParsedNumberResult,
    lang: AppLanguage,
    modifier: Modifier = Modifier,
) {
    val invalidError = (parsed as? ParsedNumberResult.Invalid)?.error
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        isError = invalidError != null,
        supportingText = if (invalidError != null) {
            { Text(LocalizedNumberParser.errorMessage(invalidError, lang)) }
        } else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
private fun EligibilityConfirmBox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    detail: String,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AmberContainer.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WarningStrip(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AmberContainer.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = Amber700,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = Amber700,
        )
    }
}

@Composable
private fun InfoStrip(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LtvRequirementRow(
    label: String,
    req: LtvSavingsRequirement,
    warnAbove80: Boolean = false,
) {
    val strings = LocalStrings.current
    val covered = req.savingsGapEur <= 0.01
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (warnAbove80) Amber700 else MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (covered) Emerald100 else SoftRoseContainer,
            ) {
                Text(
                    text = if (covered) strings.mortCoveredBySavings else strings.mortExtraSavingsNeeded(CurrencyFormatters.formatEurWhole(req.savingsGapEur)),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (covered) Emerald700 else SoftRose,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Text(
            text = "${strings.mortOwnCashNeeded}: ${CurrencyFormatters.formatEurWhole(req.totalOwnCashNeededEur)} · ${strings.mortFinancedAmount}: ${CurrencyFormatters.formatEurWhole(req.loanAmountEur)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MiniHeroMetric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Slate400)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
    }
}

@Composable
private fun CostBreakdownRow(
    label: String,
    amountEur: Double,
    bold: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = CurrencyFormatters.formatEur(amountEur),
            style = if (bold) MoneyValueStyle.copy(fontWeight = FontWeight.Bold) else MoneyValueStyle,
            color = valueColor,
        )
    }
}

@Composable
private fun ScenarioMetric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
    }
}
