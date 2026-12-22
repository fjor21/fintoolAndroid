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
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryBudget
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.domain.calc.CurrencyFormatters
import com.example.ui.MonthlySummary
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.ExpenseDonutChart
import com.example.ui.components.FintechCard
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.SectionHeader
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalStrings
import com.example.ui.i18n.formatMonthLabel
import com.example.ui.i18n.localizedLabel
import com.example.ui.theme.Amber700
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.MoneyValueStyle
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftRose

private enum class TxFilter { ALL, INCOME, EXPENSE }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpenseTrackerScreen(
    summary: MonthlySummary,
    transactionsState: UiState<List<FinancialTransaction>>,
    budgetsState: UiState<List<CategoryBudget>>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onAddTransaction: (title: String, amountEur: Double, type: TransactionType, category: TransactionCategory, note: String) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onSetBudget: (TransactionCategory, Double) -> Unit,
    onDeleteBudget: (String) -> Unit,
) {
    val strings = LocalStrings.current
    val lang = LocalAppLanguage.current
    val monthLabel = remember(summary.monthKey, lang) { formatMonthLabel(summary.monthKey, lang) }

    val allTx = (transactionsState as? UiState.Success)?.data.orEmpty()
    val monthTx = remember(allTx, summary.monthKey) { allTx.filter { it.monthKey == summary.monthKey } }
    val monthBudgets = (budgetsState as? UiState.Success)?.data.orEmpty()
        .filter { it.monthKey == summary.monthKey }

    var filter by remember { mutableStateOf(TxFilter.ALL) }
    var showAddTxDialog by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }

    val filteredTx = remember(monthTx, filter) {
        when (filter) {
            TxFilter.ALL -> monthTx
            TxFilter.INCOME -> monthTx.filter { it.typeEnum() == TransactionType.INCOME }
            TxFilter.EXPENSE -> monthTx.filter { it.typeEnum() == TransactionType.EXPENSE }
        }
    }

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
                .testTag("expense_tracker_list"),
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
                        Text(strings.expTitle, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                        Text(strings.expSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = { showAddTxDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("add_transaction_button"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.add)
                    }
                }
            }

            item {
                MonthSelectorBar(
                    monthKey = summary.monthKey,
                    onPrevious = onPrevMonth,
                    onNext = onNextMonth,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (transactionsState is UiState.Error) {
                item { ErrorBanner(message = transactionsState.message) }
            }

            item {
                val slices = remember(summary.expensesByCategory) {
                    summary.expensesByCategory.entries.map { it.key to it.value }
                }
                FintechCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExpenseDonutChart(slices = slices, totalEur = summary.totalExpensesEur)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SummaryRow(strings.expIncome, summary.effectiveIncomeEur, Emerald600)
                                SummaryRow(strings.expExpenses, summary.totalExpensesEur, SoftRose)
                                SummaryRow(
                                    strings.expNet,
                                    summary.availableSavingsEur,
                                    if (summary.availableSavingsEur >= 0.0) Emerald600 else SoftRose,
                                )
                                if (slices.isNotEmpty()) {
                                    Text(
                                        text = "${strings.expTopPrefix} ${slices.first().first.localizedLabel(strings)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (slices.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                slices.take(6).forEach { (cat, value) ->
                                    val pct = if (summary.totalExpensesEur > 0.0) (value / summary.totalExpensesEur * 100).toInt() else 0
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(Color(cat.colorHex)))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("${cat.localizedLabel(strings)} $pct%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = strings.expBudgetsTitle,
                    actionLabel = strings.expSetLimit,
                    onActionClick = { showBudgetDialog = true },
                )
            }

            if (monthBudgets.isEmpty()) {
                item {
                    FintechCard(onClick = { showBudgetDialog = true }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Outlined.PieChart, contentDescription = null, tint = Emerald600, modifier = Modifier.size(28.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.expNoBudgetsTitle(monthLabel), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(strings.expNoBudgetsSub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                items(monthBudgets, key = { it.id }) { budget ->
                    val cat = budget.categoryEnum()
                    val spent = summary.expensesByCategory[cat] ?: 0.0
                    val ratio = if (budget.limitEur > 0.0) (spent / budget.limitEur).toFloat() else 0f
                    val over = spent > budget.limitEur
                    val near = !over && ratio >= 0.8f
                    val barColor = when {
                        over -> SoftRose
                        near -> Amber700
                        else -> Emerald500
                    }
                    FintechCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CategoryIconBadge(category = cat, size = 34.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.localizedLabel(strings), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text(
                                        text = "${CurrencyFormatters.formatEurWhole(spent)} ${strings.homeOf} ${CurrencyFormatters.formatEurWhole(budget.limitEur)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (over) SoftRose else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text("${(ratio * 100).toInt()}%", style = MoneyValueStyle, color = barColor)
                                IconButton(onClick = { onDeleteBudget(budget.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                            LinearProgressIndicator(
                                progress = { ratio.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round,
                            )
                        }
                    }
                }
            }

            item { SectionHeader(title = strings.expTransactionsTitle) }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TxFilter.entries.forEach { f ->
                        val label = when (f) {
                            TxFilter.ALL -> strings.expFilterAll
                            TxFilter.INCOME -> strings.expFilterIncome
                            TxFilter.EXPENSE -> strings.expFilterExpense
                        }
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }
            }

            if (filteredTx.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.ReceiptLong,
                        title = strings.expNoEntriesTitle,
                        subtitle = strings.expNoEntriesSub(monthLabel),
                        actionLabel = strings.expAddEntry,
                        onActionClick = { showAddTxDialog = true },
                    )
                }
            } else {
                items(filteredTx, key = { it.id }) { tx ->
                    val isIncome = tx.typeEnum() == TransactionType.INCOME
                    FintechCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CategoryIconBadge(category = tx.categoryEnum())
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append(tx.categoryEnum().localizedLabel(strings))
                                        if (tx.note.isNotBlank()) append(" · ${tx.note}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${if (isIncome) "+" else "-"}${CurrencyFormatters.formatEur(tx.amountEur)}",
                                style = MoneyValueStyle,
                                color = if (isIncome) Emerald600 else MaterialTheme.colorScheme.onSurface,
                            )
                            IconButton(onClick = { onDeleteTransaction(tx.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showAddTxDialog) {
        var txType by remember { mutableStateOf(TransactionType.EXPENSE) }
        var title by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(TransactionCategory.GROCERIES) }

        val validCategories = remember(txType) {
            if (txType == TransactionType.INCOME) TransactionCategory.incomeCategories
            else TransactionCategory.expenseCategories
        }

        val amountParsed = com.example.domain.calc.LocalizedNumberParser.parse(amountText, lang, maxAbsValue = 10_000_000.0)
        val amountVal = amountParsed.validOrNull
        val canSaveTx = title.isNotBlank() && amountVal != null && amountVal > 0.0

        AlertDialog(
            onDismissRequest = { showAddTxDialog = false },
            title = { Text(strings.expAddEntry) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TransactionType.entries.forEach { t ->
                            FilterChip(
                                selected = txType == t,
                                onClick = {
                                    txType = t
                                    category = if (t == TransactionType.INCOME) TransactionCategory.SALARY else TransactionCategory.GROCERIES
                                },
                                label = { Text(t.localizedLabel(strings)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (t == TransactionType.INCOME) Emerald600 else MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = PureWhite,
                                ),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(strings.expDescription) },
                        placeholder = {
                            Text(
                                if (lang == AppLanguage.ES) {
                                    if (txType == TransactionType.INCOME) "ej., Nómina mensual" else "ej., Mercadona"
                                } else {
                                    if (txType == TransactionType.INCOME) "e.g., Monthly salary" else "e.g., Mercadona"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("tx_title_input"),
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text(strings.expAmount) },
                        isError = amountParsed.isError,
                        supportingText = (amountParsed as? com.example.domain.calc.ParsedNumberResult.Invalid)?.let {
                            { Text(com.example.domain.calc.LocalizedNumberParser.errorMessage(it.error, lang)) }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("tx_amount_input"),
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text(strings.expNoteOptional) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(strings.expCategory, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        validCategories.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.localizedLabel(strings)) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (canSaveTx && amountVal != null) {
                            onAddTransaction(title.trim(), amountVal, txType, category, note.trim())
                            showAddTxDialog = false
                        }
                    },
                    enabled = canSaveTx,
                    modifier = Modifier.testTag("confirm_add_tx_button"),
                ) { Text(strings.save) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showAddTxDialog = false }) { Text(strings.cancel) }
            },
        )
    }

    if (showBudgetDialog) {
        var selectedCat by remember { mutableStateOf(TransactionCategory.GROCERIES) }
        var limitText by remember { mutableStateOf("400") }
        val limitParsed = com.example.domain.calc.LocalizedNumberParser.parse(limitText, lang, maxAbsValue = 1_000_000.0)
        val limitVal = limitParsed.validOrNull
        val canSaveBudget = limitVal != null && limitVal > 0.0

        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text(strings.expBudgetDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TransactionCategory.expenseCategories.forEach { cat ->
                            FilterChip(
                                selected = selectedCat == cat,
                                onClick = { selectedCat = cat },
                                label = { Text(cat.localizedLabel(strings)) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        label = { Text(strings.expMonthlyLimit) },
                        isError = limitParsed.isError,
                        supportingText = (limitParsed as? com.example.domain.calc.ParsedNumberResult.Invalid)?.let {
                            { Text(com.example.domain.calc.LocalizedNumberParser.errorMessage(it.error, lang)) }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("budget_limit_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (canSaveBudget && limitVal != null) {
                            onSetBudget(selectedCat, limitVal)
                            showBudgetDialog = false
                        }
                    },
                    enabled = canSaveBudget,
                    modifier = Modifier.testTag("confirm_set_budget_button"),
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showBudgetDialog = false }) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
private fun SummaryRow(
    label: String,
    amountEur: Double,
    color: Color,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(CurrencyFormatters.formatEur(amountEur), style = MoneyValueStyle.copy(fontWeight = FontWeight.Bold), color = color)
    }
}
