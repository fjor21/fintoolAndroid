package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fastfood
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.SpanishRegion
import com.example.data.model.TransactionCategory
import com.example.domain.calc.CurrencyFormatters
import com.example.domain.calc.ProjectionPoint
import com.example.domain.calc.YearlyAmortizationPoint
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalStrings
import com.example.ui.i18n.formatMonthLabel
import com.example.ui.i18n.localizedLabel
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Navy700
import com.example.ui.theme.Navy800
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Slate400

fun categoryIcon(category: TransactionCategory): ImageVector = when (category) {
    TransactionCategory.SALARY -> Icons.Outlined.Payments
    TransactionCategory.FREELANCE -> Icons.Outlined.WorkOutline
    TransactionCategory.RENTAL_INCOME -> Icons.Outlined.Home
    TransactionCategory.INVESTMENTS -> Icons.AutoMirrored.Filled.TrendingUp
    TransactionCategory.OTHER_INCOME -> Icons.Outlined.AccountBalanceWallet
    TransactionCategory.HOUSING -> Icons.Outlined.AccountBalance
    TransactionCategory.GROCERIES -> Icons.Outlined.ShoppingCart
    TransactionCategory.TRANSPORT -> Icons.Outlined.DirectionsCar
    TransactionCategory.DINING -> Icons.Outlined.Fastfood
    TransactionCategory.UTILITIES -> Icons.Outlined.Bolt
    TransactionCategory.HEALTH -> Icons.Outlined.LocalHospital
    TransactionCategory.ENTERTAINMENT -> Icons.Outlined.Movie
    TransactionCategory.SHOPPING -> Icons.Outlined.ShoppingBag
    TransactionCategory.SUBSCRIPTIONS -> Icons.Outlined.Repeat
    TransactionCategory.EDUCATION -> Icons.Outlined.School
    TransactionCategory.SAVINGS_TRANSFER -> Icons.Outlined.Savings
    TransactionCategory.OTHER_EXPENSE -> Icons.Outlined.AccountBalanceWallet
}

@Composable
fun CategoryIconBadge(
    category: TransactionCategory,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val strings = LocalStrings.current
    val accent = Color(category.colorHex)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = categoryIcon(category),
            contentDescription = category.localizedLabel(strings),
            tint = accent,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun NavyHeroCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Navy900, Navy800, Navy700),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 600f),
                )
            )
            .border(
                width = 1.dp,
                color = PureWhite.copy(alpha = 0.08f),
                shape = RoundedCornerShape(24.dp),
            )
            .padding(20.dp)
            .animateContentSize(),
    ) {
        content()
    }
}

@Composable
fun FintechCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            ),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Box(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (actionLabel != null && onActionClick != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
fun MonthSelectorBar(
    monthKey: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lang = LocalAppLanguage.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onPrevious,
                modifier = Modifier.testTag("month_prev_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = if (lang == AppLanguage.ES) "Mes anterior" else "Previous month",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = formatMonthLabel(monthKey, lang),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            IconButton(
                onClick = onNext,
                modifier = Modifier.testTag("month_next_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = if (lang == AppLanguage.ES) "Mes siguiente" else "Next month",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun RegionDropdownSelector(
    selectedRegion: SpanishRegion,
    onRegionSelected: (SpanishRegion) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .testTag("region_selector"),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val strings = LocalStrings.current
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.mortRegionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${selectedRegion.displayName} (ITP ${selectedRegion.itpStandardPct}% · AJD ${selectedRegion.ajdPct}%)",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ArrowDropDown,
                    contentDescription = strings.mortRegionLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth(0.85f),
        ) {
            SpanishRegion.entries.forEach { region ->
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(region.displayName, fontWeight = if (region == selectedRegion) FontWeight.Bold else FontWeight.Normal)
                            Text(
                                "ITP ${region.itpStandardPct}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = {
                        onRegionSelected(region)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
fun ExpenseDonutChart(
    slices: List<Pair<TransactionCategory, Double>>,
    totalEur: Double,
    modifier: Modifier = Modifier,
) {
    val activeSlices = slices.filter { it.second > 0.0 }
    Box(
        modifier = modifier.size(156.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val strokeWidth = 22.dp.toPx()
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

            if (activeSlices.isEmpty() || totalEur <= 0.0) {
                drawArc(
                    color = Slate400.copy(alpha = 0.25f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            } else {
                var startAngle = -90f
                val gap = if (activeSlices.size > 1) 2.5f else 0f
                activeSlices.forEach { (cat, value) ->
                    val sweep = ((value / totalEur) * 360.0).toFloat()
                    drawArc(
                        color = Color(cat.colorHex),
                        startAngle = startAngle + gap / 2f,
                        sweepAngle = (sweep - gap).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                    )
                    startAngle += sweep
                }
            }
        }
        val strings = LocalStrings.current
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = strings.expSpent,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = CurrencyFormatters.formatCompactEur(totalEur),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun SavingsProjectionChart(
    points: List<ProjectionPoint>,
    targetEur: Double,
    modifier: Modifier = Modifier,
) {
    val lineColor = Emerald500
    val contribColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val targetLineColor = MaterialTheme.colorScheme.tertiary

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
            .padding(vertical = 8.dp),
    ) {
        if (points.size < 2) return@Canvas
        val maxVal = maxOf(
            points.maxOf { it.balanceEur },
            targetEur,
            1.0,
        ) * 1.08

        // Horizontal guide lines
        for (i in 0..2) {
            val y = size.height * (i / 2f)
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
            )
        }

        // Target line
        if (targetEur > 0.0) {
            val targetY = size.height - ((targetEur / maxVal) * size.height).toFloat()
            drawLine(
                color = targetLineColor.copy(alpha = 0.65f),
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 1.5.dp.toPx(),
            )
        }

        val balancePath = Path()
        val fillPath = Path()
        val contribPath = Path()
        val stepX = size.width / (points.size - 1).coerceAtLeast(1)

        points.forEachIndexed { idx, pt ->
            val x = idx * stepX
            val by = size.height - ((pt.balanceEur / maxVal) * size.height).toFloat()
            val cy = size.height - ((pt.contributedEur / maxVal) * size.height).toFloat()
            if (idx == 0) {
                balancePath.moveTo(x, by)
                contribPath.moveTo(x, cy)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, by)
            } else {
                balancePath.lineTo(x, by)
                contribPath.lineTo(x, cy)
                fillPath.lineTo(x, by)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f)),
            ),
        )
        drawPath(
            path = contribPath,
            color = contribColor.copy(alpha = 0.55f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
            path = balancePath,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
fun AmortizationChart(
    schedule: List<YearlyAmortizationPoint>,
    modifier: Modifier = Modifier,
) {
    val principalColor = Emerald500
    val interestColor = Color(0xFFD97706)
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .padding(vertical = 8.dp),
    ) {
        if (schedule.isEmpty()) return@Canvas
        val maxTotal = (schedule.maxOf { it.principalPaidCumEur + it.interestPaidCumEur }).coerceAtLeast(1.0)
        val sampled = if (schedule.size > 15) {
            schedule.filterIndexed { idx, _ -> idx % 2 == 0 || idx == schedule.lastIndex }
        } else {
            schedule
        }
        val barSlot = size.width / sampled.size
        val barWidth = (barSlot * 0.58f).coerceAtLeast(4f)

        drawLine(
            color = trackColor,
            start = Offset(0f, size.height),
            end = Offset(size.width, size.height),
            strokeWidth = 1.dp.toPx(),
        )

        sampled.forEachIndexed { idx, pt ->
            val x = idx * barSlot + (barSlot - barWidth) / 2f
            val pHeight = ((pt.principalPaidCumEur / maxTotal) * size.height).toFloat()
            val iHeight = ((pt.interestPaidCumEur / maxTotal) * size.height).toFloat()
            drawRect(
                color = principalColor,
                topLeft = Offset(x, size.height - pHeight),
                size = Size(barWidth, pHeight),
            )
            drawRect(
                color = interestColor,
                topLeft = Offset(x, size.height - pHeight - iHeight),
                size = Size(barWidth, iHeight),
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
fun ErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    val strings = LocalStrings.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = strings.errorLabel,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            if (onDismiss != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = strings.ok,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    FintechCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onActionClick != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onActionClick),
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ChartLegendDot(
    color: Color,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun LanguageTogglePill(
    currentLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    onDarkBackground: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val container = if (onDarkBackground) {
        PureWhite.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val activeBg = if (onDarkBackground) Emerald500 else MaterialTheme.colorScheme.primary
    val activeFg = if (onDarkBackground) Navy900 else MaterialTheme.colorScheme.onPrimary
    val inactiveFg = if (onDarkBackground) PureWhite.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .padding(3.dp)
            .testTag("language_toggle_pill"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppLanguage.entries.forEach { lang ->
            val selected = currentLanguage == lang
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) activeBg else Color.Transparent)
                    .clickable { onLanguageSelected(lang) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("lang_option_${lang.code}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = lang.shortCode,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) activeFg else inactiveFg,
                    maxLines = 1,
                )
            }
        }
    }
}
