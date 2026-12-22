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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.GoalType
import com.example.data.model.SavingsGoal
import com.example.data.model.UiState
import com.example.domain.calc.CurrencyFormatters
import com.example.domain.calc.EmergencyFundStatus
import com.example.domain.calc.SavingsProjectionEngine
import com.example.ui.components.ChartLegendDot
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FintechCard
import com.example.ui.components.NavyHeroCard
import com.example.ui.components.SavingsProjectionChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavingsPlannerScreen(
    goalsState: UiState<List<SavingsGoal>>,
    emergencyFund: EmergencyFundStatus,
    onAddGoal: (name: String, type: GoalType, target: Double, current: Double, monthly: Double, annualReturnPct: Double, months: Int) -> Unit,
    onAddContribution: (SavingsGoal, Double) -> Unit,
    onDeleteGoal: (String) -> Unit,
) {
    val strings = LocalStrings.current
    val goals = (goalsState as? UiState.Success)?.data.orEmpty()
    val totalSaved = goals.sumOf { it.currentEur }
    val totalMonthlyContribution = goals.sumOf { it.monthlyContributionEur }

    var showCreateDialog by remember { mutableStateOf(false) }
    var contributionTarget by remember { mutableStateOf<SavingsGoal?>(null) }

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
                .testTag("savings_planner_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.savTitle,
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = strings.savSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = { showCreateDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("add_savings_goal_button"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.savNewGoal)
                    }
                }
            }

            if (goalsState is UiState.Error) {
                item { ErrorBanner(message = goalsState.message) }
            }

            item {
                NavyHeroCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(strings.savTotalSaved, style = MaterialTheme.typography.labelLarge, color = Slate400)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(CurrencyFormatters.formatEur(totalSaved), style = MoneyDisplayStyle, color = PureWhite)
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(strings.savMonthlyPace, style = MaterialTheme.typography.labelSmall, color = Slate400)
                                Text(
                                    "+${CurrencyFormatters.formatEurWhole(totalMonthlyContribution)}${strings.perMonthShort}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Emerald400,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(strings.savActiveGoals, style = MaterialTheme.typography.labelSmall, color = Slate400)
                                Text(
                                    "${goals.size}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = PureWhite,
                                )
                            }
                        }
                    }
                }
            }

            item {
                FintechCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Shield, contentDescription = strings.savEfTitle, tint = Emerald600, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.savEfTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            StatusPill(
                                text = "${String.format(Locale.US, "%.1f", emergencyFund.monthsCovered)} / ${emergencyFund.targetMonths} ${strings.monthsShort}",
                                containerColor = if (emergencyFund.fundedPct >= 100.0) Emerald100 else AmberContainer,
                                contentColor = if (emergencyFund.fundedPct >= 100.0) Emerald700 else Amber700,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (emergencyFund.fundedPct / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                            color = Emerald500,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                        )
                        Text(
                            text = if (emergencyFund.targetEur > 0.0) {
                                if (emergencyFund.shortfallEur > 0.0) {
                                    strings.savEfShortfall(CurrencyFormatters.formatEurWhole(emergencyFund.shortfallEur))
                                } else {
                                    strings.savEfFullyFunded(CurrencyFormatters.formatEurWhole(emergencyFund.targetEur))
                                }
                            } else {
                                strings.savEfNeedExpenses(emergencyFund.targetMonths)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { SectionHeader(title = strings.savProjectionsTitle) }

            if (goalsState is UiState.Loading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Emerald500)
                    }
                }
            } else if (goals.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Savings,
                        title = strings.savNoGoalsTitle,
                        subtitle = strings.savNoGoalsSub,
                        actionLabel = strings.savAddFirstGoal,
                        onActionClick = { showCreateDialog = true },
                    )
                }
            } else {
                items(goals, key = { it.id }) { goal ->
                    val proj = remember(goal) { SavingsProjectionEngine.calculateProjection(goal) }
                    FintechCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(goal.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                                    Text(
                                        text = strings.savApyHorizonLine(
                                            goal.goalTypeEnum().localizedLabel(strings),
                                            goal.expectedAnnualReturnPct,
                                            goal.targetMonths,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusPill(
                                    text = if (proj.onTrack) strings.savOnTrack else strings.savNeedsMore(
                                        CurrencyFormatters.formatEurWhole(
                                            (proj.requiredMonthlyContributionEur - goal.monthlyContributionEur).coerceAtLeast(0.0)
                                        )
                                    ),
                                    containerColor = if (proj.onTrack) Emerald100 else AmberContainer,
                                    contentColor = if (proj.onTrack) Emerald700 else Amber700,
                                )
                            }

                            LinearProgressIndicator(
                                progress = { (proj.currentProgressPct / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                                color = Emerald500,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${CurrencyFormatters.formatEurWhole(goal.currentEur)} / ${CurrencyFormatters.formatEurWhole(goal.targetEur)}",
                                    style = MoneyValueStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = when (val m = proj.monthsToTarget) {
                                        null -> strings.savOver50Yrs
                                        0 -> strings.savGoalReached
                                        else -> strings.savMonthsToTarget(m)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            SavingsProjectionChart(points = proj.timeline, targetEur = goal.targetEur)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                ChartLegendDot(Emerald500, strings.savProjected(CurrencyFormatters.formatCompactEur(proj.projectedFinalBalanceEur)))
                                ChartLegendDot(MaterialTheme.colorScheme.primary, strings.savInterestEarned(CurrencyFormatters.formatCompactEur(proj.projectedInterestEarnedEur)))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = { onAddContribution(goal, 100.0) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) { Text("+€100") }
                                Button(
                                    onClick = { contributionTarget = goal },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Emerald600, contentColor = PureWhite),
                                    modifier = Modifier.weight(1f),
                                ) { Text(strings.deposit) }
                                IconButton(onClick = { onDeleteGoal(goal.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var selectedType by remember { mutableStateOf(GoalType.HOME_DEPOSIT) }
        var targetText by remember { mutableStateOf("50000") }
        var currentText by remember { mutableStateOf("5000") }
        var monthlyText by remember { mutableStateOf("600") }
        var returnText by remember { mutableStateOf("3.0") }
        var monthsText by remember { mutableStateOf("60") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(strings.savNewGoalDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(strings.savGoalName) },
                        placeholder = { Text(strings.savGoalNameHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("goal_name_input"),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        GoalType.entries.forEach { t ->
                            FilterChip(
                                selected = selectedType == t,
                                onClick = { selectedType = t },
                                label = { Text(t.localizedLabel(strings)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                    selectedLabelColor = PureWhite,
                                ),
                            )
                        }
                    }
                    val lang = com.example.ui.i18n.LocalAppLanguage.current
                    val targetParsed = com.example.domain.calc.LocalizedNumberParser.parse(targetText, lang, maxAbsValue = 10_000_000.0)
                    val currentParsed = com.example.domain.calc.LocalizedNumberParser.parse(currentText, lang, maxAbsValue = 10_000_000.0)
                    val monthlyParsed = com.example.domain.calc.LocalizedNumberParser.parse(monthlyText, lang, maxAbsValue = 1_000_000.0)
                    val apyParsed = com.example.domain.calc.LocalizedNumberParser.parse(returnText, lang, maxAbsValue = 30.0)
                    val monthsParsed = com.example.domain.calc.LocalizedNumberParser.parseInt(monthsText, 1, 600)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetText,
                            onValueChange = { targetText = it },
                            label = { Text(strings.savTarget) },
                            isError = targetParsed.isError,
                            supportingText = (targetParsed as? com.example.domain.calc.ParsedNumberResult.Invalid)?.let {
                                { Text(com.example.domain.calc.LocalizedNumberParser.errorMessage(it.error, lang)) }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = currentText,
                            onValueChange = { currentText = it },
                            label = { Text(strings.savSaved) },
                            isError = currentParsed.isError,
                            supportingText = (currentParsed as? com.example.domain.calc.ParsedNumberResult.Invalid)?.let {
                                { Text(com.example.domain.calc.LocalizedNumberParser.errorMessage(it.error, lang)) }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = monthlyText,
                            onValueChange = { monthlyText = it },
                            label = { Text(strings.savMonthly) },
                            isError = monthlyParsed.isError,
                            supportingText = (monthlyParsed as? com.example.domain.calc.ParsedNumberResult.Invalid)?.let {
                                { Text(com.example.domain.calc.LocalizedNumberParser.errorMessage(it.error, lang)) }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = returnText,
                            onValueChange = { returnText = it },
                            label = { Text(strings.savApy) },
                            isError = apyParsed.isError,
                            supportingText = (apyParsed as? com.example.domain.calc.ParsedNumberResult.Invalid)?.let {
                                { Text(com.example.domain.calc.LocalizedNumberParser.errorMessage(it.error, lang)) }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = monthsText,
                        onValueChange = { monthsText = it },
                        label = { Text(strings.savHorizonMonths) },
                        isError = monthsParsed.isError,
                        supportingText = (monthsParsed as? com.example.domain.calc.ParsedNumberResult.Invalid)?.let {
                            { Text(strings.errInvalidMonths) }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                val lang = com.example.ui.i18n.LocalAppLanguage.current
                val targetParsed = com.example.domain.calc.LocalizedNumberParser.parse(targetText, lang, maxAbsValue = 10_000_000.0)
                val currentParsed = com.example.domain.calc.LocalizedNumberParser.parse(currentText, lang, maxAbsValue = 10_000_000.0)
                val monthlyParsed = com.example.domain.calc.LocalizedNumberParser.parse(monthlyText, lang, maxAbsValue = 1_000_000.0)
                val apyParsed = com.example.domain.calc.LocalizedNumberParser.parse(returnText, lang, maxAbsValue = 30.0)
                val monthsParsed = com.example.domain.calc.LocalizedNumberParser.parseInt(monthsText, 1, 600)
                val targetVal = targetParsed.validOrNull
                val canCreate = name.isNotBlank() &&
                    targetVal != null && targetVal > 0.0 &&
                    currentParsed.isValidOrEmpty() &&
                    monthlyParsed.isValidOrEmpty() &&
                    apyParsed.isValidOrEmpty() &&
                    monthsParsed is com.example.domain.calc.ParsedNumberResult.Valid

                Button(
                    onClick = {
                        if (canCreate && targetVal != null && monthsParsed is com.example.domain.calc.ParsedNumberResult.Valid) {
                            onAddGoal(
                                name.trim(),
                                selectedType,
                                targetVal,
                                currentParsed.validOrNull ?: 0.0,
                                monthlyParsed.validOrNull ?: 0.0,
                                apyParsed.validOrNull ?: 0.0,
                                monthsParsed.value.toInt(),
                            )
                            showCreateDialog = false
                        }
                    },
                    enabled = canCreate,
                    modifier = Modifier.testTag("confirm_add_goal_button"),
                ) { Text(strings.create) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text(strings.cancel) }
            },
        )
    }

    contributionTarget?.let { goal ->
        val lang = com.example.ui.i18n.LocalAppLanguage.current
        var amountText by remember { mutableStateOf("250") }
        val amtParsed = com.example.domain.calc.LocalizedNumberParser.parse(amountText, lang, maxAbsValue = 10_000_000.0)
        val amtVal = amtParsed.validOrNull
        AlertDialog(
            onDismissRequest = { contributionTarget = null },
            title = { Text(strings.savDepositTitle(goal.name)) },
            text = {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(strings.savDepositAmount) },
                    isError = amtParsed.isError,
                    supportingText = (amtParsed as? com.example.domain.calc.ParsedNumberResult.Invalid)?.let {
                        { Text(com.example.domain.calc.LocalizedNumberParser.errorMessage(it.error, lang)) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (amtVal != null && amtVal > 0.0) {
                            onAddContribution(goal, amtVal)
                            contributionTarget = null
                        }
                    },
                    enabled = amtVal != null && amtVal > 0.0,
                ) { Text(strings.add) }
            },
            dismissButton = {
                TextButton(onClick = { contributionTarget = null }) { Text(strings.cancel) }
            },
        )
    }
}
