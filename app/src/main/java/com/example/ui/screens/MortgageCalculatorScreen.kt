package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.example.domain.calc.AffordabilityStatus
import com.example.domain.calc.CurrencyFormatters
import com.example.domain.calc.SpanishMortgageEngine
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
    val result = remember(input) { input.compute() }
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
                            MiniHeroMetric(strings.mortDti, if (input.monthlyIncome > 0) CurrencyFormatters.formatPercent(result.debtToIncomePct) else "—")
                        }
                        if (result.exceedsStandardLtv) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(AmberContainer.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                                    .padding(10.dp),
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
                                    text = strings.mortLtvWarning,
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
                            OutlinedTextField(
                                value = input.propertyPriceText,
                                onValueChange = { txt -> onUpdateInput { it.copy(propertyPriceText = txt.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }) } },
                                label = { Text(strings.mortPropertyPrice) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f).testTag("mortgage_price_input"),
                            )
                            OutlinedTextField(
                                value = input.downPaymentText,
                                onValueChange = { txt -> onUpdateInput { it.copy(downPaymentText = txt.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }) } },
                                label = { Text(strings.mortDownPayment) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f).testTag("mortgage_down_payment_input"),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = input.interestRateText,
                                onValueChange = { txt -> onUpdateInput { it.copy(interestRateText = txt.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }) } },
                                label = { Text(strings.mortInterestTin) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f).testTag("mortgage_rate_input"),
                            )
                            Column(modifier = Modifier.weight(1f)) {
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

                        if (input.condition == PropertyCondition.RESALE) {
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
                                        text = strings.mortYoungBuyerSub(input.region.itpYoungReducedPct),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = input.youngBuyerDiscount,
                                    onCheckedChange = { checked -> onUpdateInput { it.copy(youngBuyerDiscount = checked) } },
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text(
                            text = strings.mortAffordTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = input.monthlyIncomeText,
                                onValueChange = { txt -> onUpdateInput { it.copy(monthlyIncomeText = txt.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }) } },
                                label = { Text(strings.mortNetIncome) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = input.existingDebtText,
                                onValueChange = { txt -> onUpdateInput { it.copy(existingDebtText = txt.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }) } },
                                label = { Text(strings.mortExistingDebt) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            item {
                val c = result.purchaseCosts
                FintechCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = strings.mortCostsTitle(input.region.displayName),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        CostBreakdownRow("${c.taxLabel} (${CurrencyFormatters.formatPercent(c.taxRatePct)})", c.totalTaxesEur)
                        CostBreakdownRow(strings.mortNotary, c.notaryEur)
                        CostBreakdownRow(strings.mortRegistry, c.registryEur)
                        CostBreakdownRow(strings.mortGestoria, c.gestoriaEur)
                        CostBreakdownRow(strings.mortValuation, c.valuationEur)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CostBreakdownRow(strings.mortTotalTaxesFees, c.totalExpensesEur, bold = true)
                        CostBreakdownRow(strings.mortDownPayment, input.downPayment.coerceIn(0.0, input.propertyPrice))
                        CostBreakdownRow(
                            strings.mortTotalCash,
                            result.totalCashNeededEur,
                            bold = true,
                            valueColor = Emerald600,
                        )
                        CostBreakdownRow(strings.mortTotalInterest(input.durationYears), result.totalInterestEur)
                        CostBreakdownRow(strings.mortMaxAffordable, result.maxAffordablePriceEur, bold = true)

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
                            Text(
                                text = strings.mortEstimateNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
                                    "Evalúa una vivienda de ${CurrencyFormatters.formatEurWhole(input.propertyPrice)} (${input.condition.localizedLabel(strings)}) en ${input.region.displayName} con entrada ${CurrencyFormatters.formatEurWhole(input.downPayment)}, ${input.interestRate}% ${input.rateType.localizedLabel(strings)} a ${input.durationYears} años (cuota ${CurrencyFormatters.formatEurWhole(result.monthlyPaymentEur)}/mes, efectivo necesario ${CurrencyFormatters.formatEurWhole(result.totalCashNeededEur)})."
                                }
                            } else {
                                if (scenarios.isNotEmpty()) {
                                    "Compare my saved mortgage scenarios in Spain and advise on fixed vs variable trade-offs."
                                } else {
                                    "Evaluate a ${CurrencyFormatters.formatEurWhole(input.propertyPrice)} ${input.condition.localizedLabel(strings)} home in ${input.region.displayName} with ${CurrencyFormatters.formatEurWhole(input.downPayment)} down, ${input.interestRate}% ${input.rateType.localizedLabel(strings)} for ${input.durationYears} years (payment ${CurrencyFormatters.formatEurWhole(result.monthlyPaymentEur)}/mo, upfront cash ${CurrencyFormatters.formatEurWhole(result.totalCashNeededEur)})."
                                }
                            }
                            onAskAiCompare(prompt)
                        },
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
