package com.example.aiexpensetracker.ui.screens.insights

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.ui.TrendChart
import com.example.aiexpensetracker.ui.components.FinoraCard
import com.example.aiexpensetracker.ui.components.FinoraSectionHeader
import com.example.aiexpensetracker.ui.components.MomTrendBadge
import com.example.aiexpensetracker.ui.components.formatCurrency
import com.example.aiexpensetracker.ui.components.swipeMonthNavigation
import com.example.aiexpensetracker.ui.theme.FinoraNumericStyles
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import com.example.aiexpensetracker.utils.CurrencyConverter
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import kotlin.math.abs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InsightsTab(
    viewModel: HomeViewModel,
    onNavigateToTransactions: () -> Unit
) {
    val context = LocalContext.current
    val semantics = LocalFinoraColors.current
    val isZh = Locale.getDefault().language == "zh"
    val stats by viewModel.expenseStats.collectAsState(initial = emptyList())
    val topMerchants by viewModel.topMerchants.collectAsState(initial = emptyList())
    val dailyRhythm by viewModel.dailyRhythm.collectAsState(initial = emptyList())
    val currentType by viewModel.statsType.collectAsState()
    val currentMonthMillis by viewModel.currentMonth.collectAsState()
    val totalAmount = remember(stats) { stats.sumOf { it.totalAmount } }
    val monthlyTrend by viewModel.monthlyTrend.collectAsState()
    val netCashflowTrend by viewModel.netCashflowTrend.collectAsState(initial = emptyList())
    val totalNetBalance by viewModel.totalNetBalance.collectAsState(initial = 0.0)
    val currencyRates by viewModel.currencyRates.collectAsState()
    var previewCurrency by remember { mutableStateOf("USD") }
    val report by viewModel.monthlyReport.collectAsState()
    val isGenerating by viewModel.isGeneratingReport.collectAsState()
    val momDeltaPercent by viewModel.momDeltaPercent.collectAsState(initial = null)

    // Desaturated steel / sage / champagne / coral palette (zero purple)
    val expenseColors = remember {
        listOf(
            Color(0xFF5FA8D3), Color(0xFF4CC38A), Color(0xFFD4B475),
            Color(0xFFE27873), Color(0xFF7AC7B8), Color(0xFF9CA3B2),
            Color(0xFFD98B5F), Color(0xFF6B8FAD)
        )
    }
    val incomeColors = remember {
        listOf(
            Color(0xFF4CC38A), Color(0xFF5FA8D3), Color(0xFFD4B475),
            Color(0xFF7AC7B8), Color(0xFF9CA3B2)
        )
    }
    val currentColors = if (currentType == "EXPENSE") expenseColors else incomeColors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .swipeMonthNavigation(
                onPrevMonth = { viewModel.prevMonth() },
                onNextMonth = { viewModel.nextMonth() }
            ),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Month Selector + Type Toggle
        item {
            val monthFmt = remember(isZh) {
                SimpleDateFormat(if (isZh) "yyyy年 MM月" else "MMM yyyy", Locale.getDefault())
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, semantics.hairline, CircleShape)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    IconButton(onClick = { viewModel.prevMonth() }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month", modifier = Modifier.size(17.dp))
                    }
                    Text(
                        text = monthFmt.format(Date(currentMonthMillis)),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    IconButton(onClick = { viewModel.nextMonth() }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month", modifier = Modifier.size(17.dp))
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, semantics.hairline, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(
                        "EXPENSE" to stringResource(R.string.type_expense),
                        "INCOME" to stringResource(R.string.type_income)
                    ).forEach { (typeKey, label) ->
                        val isSelected = currentType == typeKey
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                                .clickable { viewModel.setStatsType(typeKey) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Global Multi-Currency Net Worth Card
        item {
            val convertedWorth = remember(totalNetBalance, previewCurrency, currencyRates) {
                CurrencyConverter.convertFromMyr(totalNetBalance, previewCurrency, currencyRates)
            }
            FinoraCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (isZh) "总净资产 · 多币种折算" else "Global Net Worth",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${if (totalNetBalance < 0) "-" else ""}RM ${formatCurrency(abs(totalNetBalance))}",
                            style = FinoraNumericStyles.cardLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "≈ $previewCurrency ${formatCurrency(abs(convertedWorth))}",
                            style = FinoraNumericStyles.caption,
                            color = semantics.champagne
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("USD", "SGD", "CNY", "JPY").forEach { code ->
                            val selected = previewCurrency == code
                            Surface(
                                shape = CircleShape,
                                color = if (selected) semantics.champagneContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) semantics.champagne.copy(alpha = 0.6f) else semantics.hairline
                                ),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { previewCurrency = code }
                            ) {
                                Text(
                                    text = code,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) semantics.champagne else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // AI Advisor Card
        if (currentType == "EXPENSE") {
            item {
                FinoraCard(
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.stats_ai_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(
                            onClick = { viewModel.generateMonthlyReport(context) },
                            enabled = !isGenerating,
                            modifier = Modifier.size(32.dp)
                        ) {
                            if (isGenerating) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Analyze", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (report != null) {
                        Text(
                            text = report!!.summaryText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val personaLabel = when (report!!.persona) {
                            "STRICT" -> stringResource(R.string.persona_toxic)
                            "GENTLE" -> stringResource(R.string.persona_gentle)
                            else -> stringResource(R.string.persona_neutral)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "${stringResource(R.string.settings_persona)}: $personaLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.stats_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Month-over-Month Badge + Restored 6-Month Spending Trend
        if (momDeltaPercent != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isZh) "本月 vs 上月" else "Month-over-Month",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MomTrendBadge(
                        deltaPercent = momDeltaPercent,
                        isZh = isZh,
                        isExpenseMetric = currentType == "EXPENSE"
                    )
                }
            }
        }
        if (currentType == "EXPENSE" && monthlyTrend.isNotEmpty()) {
            item {
                val isZh = Locale.getDefault().language == "zh"
                TrendChart(
                    data = monthlyTrend,
                    title = if (isZh) "近 6 个月支出趋势" else "6-Month Spending Trend"
                )
            }
        }

        // 6-Month Net Cashflow (Income vs Expense) Card
        if (netCashflowTrend.isNotEmpty()) {
            item {
                val maxBarVal = remember(netCashflowTrend) {
                    netCashflowTrend.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1.0) ?: 1.0
                }
                val latestNet = netCashflowTrend.lastOrNull()?.net ?: 0.0
                FinoraCard(contentPadding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FinoraSectionHeader(
                            title = if (isZh) "6个月净现金流轨迹" else "6-Month Net Cashflow"
                        )
                        Text(
                            text = "${if (latestNet >= 0) "+" else "-"}RM ${formatCurrency(abs(latestNet), includeDecimals = false)}",
                            style = FinoraNumericStyles.row,
                            color = if (latestNet >= 0) semantics.income else semantics.expense
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(82.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        netCashflowTrend.forEach { m ->
                            val incRatio = (m.income / maxBarVal).toFloat().coerceIn(0f, 1f)
                            val expRatio = (m.expense / maxBarVal).toFloat().coerceIn(0f, 1f)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.height(58.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(8.dp)
                                            .height((4.dp + 52.dp * incRatio))
                                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                            .background(semantics.income.copy(alpha = 0.85f))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(8.dp)
                                            .height((4.dp + 52.dp * expRatio))
                                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                            .background(semantics.expense.copy(alpha = 0.85f))
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = m.monthLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(semantics.income))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isZh) "收入" else "In", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Box(Modifier.size(7.dp).clip(CircleShape).background(semantics.expense))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isZh) "支出" else "Out", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Category Breakdown Donut & Interactive List
        if (stats.isEmpty()) {
            item {
                FinoraCard(contentPadding = PaddingValues(vertical = 40.dp, horizontal = 16.dp)) {
                    Text(
                        text = stringResource(R.string.no_data_month),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            item {
                FinoraCard(contentPadding = PaddingValues(20.dp)) {
                    FinoraSectionHeader(
                        title = if (currentType == "EXPENSE") stringResource(R.string.total_expense)
                        else stringResource(R.string.total_income)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    ) {
                        Box(modifier = Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                            FlagshipDonutChart(
                                percentages = stats.map { it.percentage },
                                colors = currentColors
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (currentType == "EXPENSE") stringResource(R.string.total_expense)
                                    else stringResource(R.string.total_income),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "RM ${formatCurrency(totalAmount)}",
                                    style = FinoraNumericStyles.cardLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            itemsIndexed(stats) { index, stat ->
                val color = currentColors[index % currentColors.size]
                FinoraCard(
                    onClick = {
                        viewModel.setCategoryFilter(stat.category)
                        onNavigateToTransactions()
                    },
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stat.category,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", stat.percentage * 100)}%",
                                    style = FinoraNumericStyles.caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { stat.percentage.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = color,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "RM ${formatCurrency(stat.totalAmount)}",
                            style = FinoraNumericStyles.row,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Daily Rhythm Bar Sparkline
            if (dailyRhythm.any { it.totalAmount > 0 }) {
                item {
                    val maxDay = remember(dailyRhythm) { (dailyRhythm.maxOfOrNull { it.totalAmount } ?: 1.0).coerceAtLeast(1.0) }
                    val barColor = if (currentType == "EXPENSE") semantics.expense else semantics.income
                    FinoraCard(contentPadding = PaddingValues(16.dp)) {
                        FinoraSectionHeader(
                            title = if (isZh) "每日消费节奏" else "Daily Rhythm"
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            dailyRhythm.forEach { d ->
                                val ratio = (d.totalAmount / maxDay).toFloat().coerceIn(0f, 1f)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((4.dp + 56.dp * ratio))
                                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                        .background(
                                            if (d.totalAmount > 0) barColor.copy(alpha = 0.85f)
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("15", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${dailyRhythm.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Top Merchants Leaderboard
            if (topMerchants.isNotEmpty()) {
                item {
                    FinoraCard(contentPadding = PaddingValues(16.dp)) {
                        FinoraSectionHeader(
                            title = if (isZh) "高频消费商户 TOP 5" else "Top Merchants"
                        )
                        Spacer(Modifier.height(12.dp))
                        val maxMerchantAmt = (topMerchants.maxOfOrNull { it.totalAmount } ?: 1.0).coerceAtLeast(1.0)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            topMerchants.forEachIndexed { idx, m ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            viewModel.onSearchQueryChanged(m.merchant)
                                            onNavigateToTransactions()
                                        }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${idx + 1}.",
                                                style = FinoraNumericStyles.caption,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = m.merchant,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "${m.count}x",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        Text(
                                            text = "RM ${formatCurrency(m.totalAmount)}",
                                            style = FinoraNumericStyles.row,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Spacer(Modifier.height(5.dp))
                                    LinearProgressIndicator(
                                        progress = { (m.totalAmount / maxMerchantAmt).toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                        color = MaterialTheme.colorScheme.secondary,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlagshipDonutChart(
    percentages: List<Float>,
    colors: List<Color>
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val strokePx = 22.dp.toPx()
        val diameter = size.minDimension - strokePx
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)
        val gapDegrees = if (percentages.size > 1) 2.5f else 0f
        var start = -90f

        percentages.forEachIndexed { idx, p ->
            val rawSweep = p * 360f
            val sweep = (rawSweep - gapDegrees).coerceAtLeast(1f)
            drawArc(
                color = colors[idx % colors.size],
                startAngle = start,
                sweepAngle = sweep,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                topLeft = topLeft,
                size = arcSize
            )
            start += rawSweep
        }
    }
}
