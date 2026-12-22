package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FinancialTransaction
import com.example.data.model.PlanTier
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.domain.calc.CurrencyFormatters
import com.example.domain.calc.SavingsProjectionEngine
import com.example.ui.MonthlySummary
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FintechCard
import com.example.ui.components.LanguageTogglePill
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.NavyHeroCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalStrings
import com.example.ui.i18n.localizedLabel
import com.example.ui.i18n.localizedName
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.MoneyDisplayStyle
import com.example.ui.theme.MoneyValueStyle
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Slate400
import com.example.ui.theme.SoftRose
import java.util.Locale

@Composable
fun HomeDashboardScreen(
    profileState: UiState<UserProfile?>,
    summary: MonthlySummary,
    goalsState: UiState<List<SavingsGoal>>,
    transactionsState: UiState<List<FinancialTransaction>>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onNavigateToMortgage: () -> Unit,
    onNavigateToSavings: () -> Unit,
    onNavigateToExpenses: () -> Unit,
    onNavigateToAssistant: (String?) -> Unit,
    onOpenPlans: () -> Unit,
    onOpenProfile: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
) {
    val strings = LocalStrings.current
    val currentLanguage = LocalAppLanguage.current
    val profile = (profileState as? UiState.Success)?.data
    val displayName = profile?.displayName?.substringBefore(" ")?.ifBlank { strings.homeFallbackName }
        ?: strings.homeFallbackName
    val activePlan = profile?.planTierEnum() ?: PlanTier.FREE
    val goals = (goalsState as? UiState.Success)?.data.orEmpty()
    val recentTx = (transactionsState as? UiState.Success)?.data.orEmpty()
        .filter { it.monthKey == summary.monthKey }
        .take(4)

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
                .testTag("home_dashboard_list"),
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
                            text = "${strings.homeGreetingPrefix}, $displayName",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${profile?.regionEnum()?.displayName ?: strings.spain} · ${strings.homePlanSuffix} ${activePlan.localizedName(strings)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LanguageTogglePill(
                            currentLanguage = currentLanguage,
                            onLanguageSelected = onSelectLanguage,
                            onDarkBackground = false,
                        )
                        IconButton(
                            onClick = onOpenProfile,
                            modifier = Modifier.testTag("open_profile_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Navy900),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = displayName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = PureWhite,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MonthSelectorBar(
                        monthKey = summary.monthKey,
                        onPrevious = onPrevMonth,
                        onNext = onNextMonth,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenPlans)
                            .testTag("open_plans_chip"),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WorkspacePremium,
                                contentDescription = strings.homePlansChip,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.homePlansChip,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            val streamError = (profileState as? UiState.Error)?.message
                ?: (transactionsState as? UiState.Error)?.message
                ?: (goalsState as? UiState.Error)?.message
            if (streamError != null) {
                item { ErrorBanner(message = streamError) }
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
                                text = strings.homeAvailableSavings,
                                style = MaterialTheme.typography.labelLarge,
                                color = Slate400,
                            )
                            val ratePositive = summary.savingsRatePct >= 0.0
                            StatusPill(
                                text = "${if (ratePositive) "+" else ""}${CurrencyFormatters.formatPercent(summary.savingsRatePct)} ${strings.homeSavedBadgeSuffix}",
                                containerColor = if (ratePositive) Emerald500.copy(alpha = 0.2f) else SoftRose.copy(alpha = 0.25f),
                                contentColor = if (ratePositive) Emerald400 else Color(0xFFFCA5A5),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = CurrencyFormatters.formatEur(summary.availableSavingsEur),
                            style = MoneyDisplayStyle,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("hero_available_savings"),
                        )
                        if (summary.incomeBreakdown.effectiveSalaryEur > 0.0 && summary.incomeBreakdown.additionalIncomeEur > 0.0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.homeBaselinePlusExtra(
                                    CurrencyFormatters.formatEurWhole(summary.incomeBreakdown.effectiveSalaryEur),
                                    CurrencyFormatters.formatEurWhole(summary.incomeBreakdown.additionalIncomeEur),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate400,
                            )
                        } else if (summary.loggedIncomeEur == 0.0 && summary.baselineIncomeEur == 0.0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.homeIncomeHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = Emerald400,
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HeroStatTile(
                                icon = Icons.Outlined.TrendingUp,
                                label = strings.homeMonthlyIncome,
                                value = CurrencyFormatters.formatEurWhole(summary.effectiveIncomeEur),
                                accent = Emerald400,
                                modifier = Modifier.weight(1f),
                            )
                            HeroStatTile(
                                icon = Icons.Outlined.TrendingDown,
                                label = strings.homeMonthlyExpenses,
                                value = CurrencyFormatters.formatEurWhole(summary.totalExpensesEur),
                                accent = Color(0xFFFDA4AF),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickActionTile(
                        icon = Icons.Outlined.Add,
                        label = strings.quickLog,
                        onClick = onNavigateToExpenses,
                        modifier = Modifier.weight(1f).testTag("quick_action_log"),
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.HomeWork,
                        label = strings.quickMortgage,
                        onClick = onNavigateToMortgage,
                        modifier = Modifier.weight(1f).testTag("quick_action_mortgage"),
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.Savings,
                        label = strings.quickGoals,
                        onClick = onNavigateToSavings,
                        modifier = Modifier.weight(1f).testTag("quick_action_goals"),
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.AutoAwesome,
                        label = strings.quickAskAi,
                        onClick = { onNavigateToAssistant(strings.quickAiPrompt) },
                        highlighted = true,
                        modifier = Modifier.weight(1f).testTag("quick_action_ai"),
                    )
                }
            }

            item {
                val ef = summary.emergencyFund
                FintechCard(onClick = onNavigateToSavings) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Shield,
                                        contentDescription = strings.homeEfTitle,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = strings.homeEfTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${strings.homeEfTargetPrefix} ${ef.targetMonths} ${strings.homeEfTargetSuffix}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = "${String.format(Locale.US, "%.1f", ef.monthsCovered)} ${strings.monthsShort}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (ef.fundedPct >= 100.0) Emerald600 else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { (ef.fundedPct / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = Emerald500,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${CurrencyFormatters.formatEurWhole(ef.currentSavedEur)} ${strings.homeEfSavedSuffix}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (ef.targetEur > 0.0) "${strings.homeEfGoalPrefix} ${CurrencyFormatters.formatEurWhole(ef.targetEur)}" else strings.homeEfAddExpenses,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onNavigateToMortgage)
                        .testTag("homebuyer_spotlight_card"),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column {
                        Box(modifier = Modifier.fillMaxWidth().height(104.dp)) {
                            Image(
                                painter = painterResource(id = R.drawable.img_homebuyer_kit_1797930545747),
                                contentDescription = strings.homeSpotlightTitle,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                            Box(modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
                                StatusPill(
                                    text = strings.homeSpotlightBadge,
                                    containerColor = Navy900.copy(alpha = 0.88f),
                                    contentColor = Emerald400,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.homeSpotlightTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = strings.homeSpotlightSub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                    contentDescription = strings.navMortgage,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = strings.homeGoalsTitle,
                    actionLabel = strings.homeManage,
                    onActionClick = onNavigateToSavings,
                )
            }

            if (goalsState is UiState.Loading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Emerald500)
                    }
                }
            } else if (goals.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Savings,
                        title = strings.homeNoGoalsTitle,
                        subtitle = strings.homeNoGoalsSub,
                        actionLabel = strings.homeCreateGoal,
                        onActionClick = onNavigateToSavings,
                    )
                }
            } else {
                items(goals.take(3), key = { it.id }) { goal ->
                    val projection = SavingsProjectionEngine.calculateProjection(goal)
                    FintechCard(onClick = onNavigateToSavings) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = goal.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${goal.goalTypeEnum().localizedLabel(strings)} · +${CurrencyFormatters.formatEurWhole(goal.monthlyContributionEur)}${strings.perMonthShort}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "${projection.currentProgressPct.toInt()}%",
                                    style = MoneyValueStyle,
                                    color = Emerald600,
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (projection.currentProgressPct / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = Emerald500,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${CurrencyFormatters.formatEurWhole(goal.currentEur)} ${strings.homeOf} ${CurrencyFormatters.formatEurWhole(goal.targetEur)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = strings.homeRecentTitle,
                    actionLabel = strings.homeSeeAll,
                    onActionClick = onNavigateToExpenses,
                )
            }

            if (recentTx.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.TrendingUp,
                        title = strings.homeNoEntriesTitle,
                        subtitle = strings.homeNoEntriesSub,
                        actionLabel = strings.homeAddTransaction,
                        onActionClick = onNavigateToExpenses,
                    )
                }
            } else {
                item {
                    FintechCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            recentTx.forEach { tx ->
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
                                            text = tx.categoryEnum().localizedLabel(strings),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val isIncome = tx.typeEnum() == TransactionType.INCOME
                                    Text(
                                        text = "${if (isIncome) "+" else "-"}${CurrencyFormatters.formatEur(tx.amountEur)}",
                                        style = MoneyValueStyle,
                                        color = if (isIncome) Emerald600 else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun HeroStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(PureWhite.copy(alpha = 0.08f))
            .padding(12.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = Slate400, maxLines = 1)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = PureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (highlighted) Emerald500.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) Emerald600 else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
