package com.example.aiexpensetracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aiexpensetracker.ui.theme.FinoraNumericStyles
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import java.text.DecimalFormat
import java.util.Locale

private val AMOUNT_FORMATTER = DecimalFormat("#,##0.00")
private val COMPACT_AMOUNT_FORMATTER = DecimalFormat("#,##0")

fun formatCurrency(amount: Double, includeDecimals: Boolean = true): String {
    val formatter = if (includeDecimals) AMOUNT_FORMATTER else COMPACT_AMOUNT_FORMATTER
    return formatter.format(amount)
}

/**
 * Refined flagship card surface: uses crisp 1.dp hairline borders instead of heavy shadows.
 */
@Composable
fun FinoraCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalFinoraColors.current.hairline,
    shape: Shape = RoundedCornerShape(18.dp),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val baseModifier = modifier
        .clip(shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Surface(
        modifier = baseModifier,
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun FinoraSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        if (actionLabel != null && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun FinoraAmountText(
    amount: Double,
    modifier: Modifier = Modifier,
    prefix: String = "",
    currency: String = "RM",
    isVisible: Boolean = true,
    color: Color = MaterialTheme.colorScheme.onSurface,
    style: TextStyle = FinoraNumericStyles.row,
    includeDecimals: Boolean = true
) {
    // A negative amount carries its own sign: render it once, in front of the currency ("-RM 100.00"),
    // and never stack it on top of a caller-supplied "-" prefix (which used to give "-RM -100.00").
    val isNegative = amount < 0
    val shownPrefix = if (isNegative) "-" else prefix
    val display = if (!isVisible) {
        "$shownPrefix$currency ••••"
    } else {
        "$shownPrefix$currency ${formatCurrency(kotlin.math.abs(amount), includeDecimals)}"
    }
    Text(
        text = display,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinoraSubScreenTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back"
                    )
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground,
                navigationIconContentColor = MaterialTheme.colorScheme.onBackground
            )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(LocalFinoraColors.current.hairline)
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantics = LocalFinoraColors.current
    val dotColor = if (active) semantics.income else MaterialTheme.colorScheme.onSurfaceVariant
    val bgColor = if (active) semantics.incomeContainer else MaterialTheme.colorScheme.surfaceVariant
    val borderColor = if (active) semantics.income.copy(alpha = 0.35f) else semantics.hairline

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) semantics.income else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun CategoryIconBadge(
    category: String,
    type: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val semantics = LocalFinoraColors.current
    val lower = category.lowercase(Locale.ROOT)
    val icon: ImageVector = when {
        type == "TRANSFER" -> Icons.Outlined.SwapHoriz
        type == "ADJUST" -> Icons.Outlined.Tune
        lower.contains("food") || lower.contains("饮食") -> Icons.Outlined.Restaurant
        lower.contains("transport") || lower.contains("交通") -> Icons.Outlined.DirectionsCar
        lower.contains("shop") || lower.contains("购物") -> Icons.Outlined.ShoppingBag
        lower.contains("entertain") || lower.contains("娱乐") -> Icons.Outlined.Movie
        lower.contains("home") || lower.contains("util") || lower.contains("居家") -> Icons.Outlined.Home
        lower.contains("medic") || lower.contains("医疗") -> Icons.Outlined.LocalHospital
        lower.contains("salary") || lower.contains("薪水") -> Icons.Outlined.Payments
        lower.contains("bonus") || lower.contains("奖金") -> Icons.AutoMirrored.Outlined.TrendingUp
        lower.contains("allow") || lower.contains("津贴") -> Icons.Outlined.AccountBalanceWallet
        lower.contains("invest") || lower.contains("投资") -> Icons.Outlined.AccountBalance
        lower.contains("red") || lower.contains("红包") -> Icons.Outlined.CardGiftcard
        type == "INCOME" -> Icons.Outlined.AttachMoney
        else -> Icons.AutoMirrored.Outlined.ReceiptLong
    }

    val tint = when {
        type == "INCOME" -> semantics.income
        type == "TRANSFER" || type == "ADJUST" -> semantics.transfer
        else -> MaterialTheme.colorScheme.primary
    }
    val container = when {
        type == "INCOME" -> semantics.incomeContainer
        type == "TRANSFER" || type == "ADJUST" -> semantics.transferContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .border(1.dp, semantics.hairline, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = category,
            tint = tint,
            modifier = Modifier.size(size * 0.48f)
        )
    }
}

fun Modifier.swipeMonthNavigation(
    enabled: Boolean = true,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit
): Modifier = composed {
    if (!enabled) return@composed this
    val currentPrev = androidx.compose.runtime.rememberUpdatedState(onPrevMonth)
    val currentNext = androidx.compose.runtime.rememberUpdatedState(onNextMonth)
    val haptic = LocalHapticFeedback.current
    pointerInput(enabled) {
        var totalDx = 0f
        var triggered = false
        detectHorizontalDragGestures(
            onDragStart = {
                totalDx = 0f
                triggered = false
            },
            onDragEnd = {
                totalDx = 0f
                triggered = false
            },
            onDragCancel = {
                totalDx = 0f
                triggered = false
            },
            onHorizontalDrag = { _, dragAmount ->
                totalDx += dragAmount
                if (!triggered) {
                    if (totalDx > 96f) {
                        triggered = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentPrev.value()
                    } else if (totalDx < -96f) {
                        triggered = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentNext.value()
                    }
                }
            }
        )
    }
}

@Composable
fun MomTrendBadge(
    deltaPercent: Double?,
    isZh: Boolean,
    isExpenseMetric: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (deltaPercent == null) return
    val semantics = LocalFinoraColors.current
    val rounded = kotlin.math.abs(kotlin.math.round(deltaPercent)).toInt()
    val isUp = deltaPercent > 0.5
    val isDown = deltaPercent < -0.5
    val arrow = when {
        isUp -> "↑"
        isDown -> "↓"
        else -> "→"
    }
    val tint = when {
        !isUp && !isDown -> MaterialTheme.colorScheme.onSurfaceVariant
        isExpenseMetric && isDown -> semantics.income
        isExpenseMetric && isUp -> semantics.expense
        !isExpenseMetric && isUp -> semantics.income
        else -> semantics.expense
    }
    val bg = when {
        !isUp && !isDown -> MaterialTheme.colorScheme.surfaceVariant
        tint == semantics.income -> semantics.incomeContainer
        else -> semantics.expenseContainer
    }
    val label = if (isZh) {
        if (rounded == 0) "与上月持平" else "较上月 $arrow$rounded%"
    } else {
        if (rounded == 0) "Flat vs last mo" else "$arrow$rounded% vs last mo"
    }

    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(0.5.dp, tint.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
