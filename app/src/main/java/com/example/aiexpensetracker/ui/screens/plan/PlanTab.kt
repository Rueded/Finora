package com.example.aiexpensetracker.ui.screens.plan

import android.content.Context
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.ui.components.CategoryIconBadge
import com.example.aiexpensetracker.ui.components.FinoraCard
import com.example.aiexpensetracker.ui.components.FinoraSectionHeader
import com.example.aiexpensetracker.ui.components.formatCurrency
import com.example.aiexpensetracker.ui.components.swipeMonthNavigation
import com.example.aiexpensetracker.ui.theme.FinoraNumericStyles
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun PlanTab(
    viewModel: HomeViewModel,
    onOpenSubscriptions: () -> Unit
) {
    val context = LocalContext.current
    val semantics = LocalFinoraColors.current
    val isZh = Locale.getDefault().language == "zh"
    val prefs = remember { context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE) }

    val expenses by viewModel.filteredExpenses.collectAsState(initial = emptyList())
    val subscriptions by viewModel.subscriptions.collectAsState(initial = emptyList())
    val monthlyBudget by viewModel.monthlyBudget.collectAsState()
    val categoryBudgets by viewModel.categoryBudgets.collectAsState()
    val currentMonthMillis by viewModel.currentMonth.collectAsState()

    val totalSpent = remember(expenses) { expenses.filter { it.type == "EXPENSE" }.sumOf { it.amount } }
    val totalSubscriptions = remember(subscriptions) { subscriptions.sumOf { it.amount } }
    val categorySpendings = remember(expenses) {
        expenses.filter { it.type == "EXPENSE" }.groupBy { it.category }.mapValues { it.value.sumOf { e -> e.amount } }
    }

    val defaultExpenseCategories = listOf(
        stringResource(R.string.cat_food), stringResource(R.string.cat_transport),
        stringResource(R.string.cat_shopping), stringResource(R.string.cat_entertainment),
        stringResource(R.string.cat_home), stringResource(R.string.cat_medical), stringResource(R.string.cat_other)
    )
    val deletedDefaults = prefs.getStringSet("deleted_default_exp", emptySet()) ?: emptySet()
    val activeDefaults = defaultExpenseCategories.filter { it !in deletedDefaults }
    val savedCustomCategories = prefs.getStringSet("custom_cat_expense", emptySet())?.toList() ?: emptyList()
    val allCategories = (activeDefaults + savedCustomCategories).distinct()

    var showTotalBudgetDialog by remember { mutableStateOf(false) }
    var targetCategoryForBudget by remember { mutableStateOf<String?>(null) }

    val safeBudget = if (monthlyBudget > 0) monthlyBudget else 1.0
    val spentProgress = (totalSpent / safeBudget).toFloat().coerceIn(0f, 1f)
    val reservedProgress = ((totalSpent + totalSubscriptions) / safeBudget).toFloat().coerceIn(0f, 1f)
    val isTotalOver = monthlyBudget > 0 && (totalSpent + totalSubscriptions) > monthlyBudget

    val remainingBudget = (monthlyBudget - totalSpent - totalSubscriptions).coerceAtLeast(0.0)
    val selectedCal = remember(currentMonthMillis) { Calendar.getInstance().apply { timeInMillis = currentMonthMillis } }
    val realCal = Calendar.getInstance()
    val isCurrentRealMonth = selectedCal.get(Calendar.YEAR) == realCal.get(Calendar.YEAR) &&
        selectedCal.get(Calendar.MONTH) == realCal.get(Calendar.MONTH)
    val daysRemaining = if (isCurrentRealMonth) {
        (realCal.getActualMaximum(Calendar.DAY_OF_MONTH) - realCal.get(Calendar.DAY_OF_MONTH) + 1).coerceAtLeast(1)
    } else {
        selectedCal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
    }
    val dailySafeToSpend = remainingBudget / daysRemaining
    val upcomingBills = remember(subscriptions) {
        HomeViewModel.computeUpcomingSubscriptions(
            subscriptions = subscriptions,
            todayDayOfMonth = realCal.get(Calendar.DAY_OF_MONTH),
            daysInCurrentMonth = realCal.getActualMaximum(Calendar.DAY_OF_MONTH),
            windowDays = 7
        )
    }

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
        // Month Selector Pill
        item {
            val monthFmt = remember(isZh) {
                SimpleDateFormat(if (isZh) "yyyy年 MM月" else "MMMM yyyy", Locale.getDefault())
            }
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
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                IconButton(onClick = { viewModel.nextMonth() }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month", modifier = Modifier.size(17.dp))
                }
            }
        }
        // Monthly Budget Hero Card
        item {
            FinoraCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.budget_title).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = { showTotalBudgetDialog = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit budget", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "RM ${formatCurrency(monthlyBudget, includeDecimals = false)}",
                    style = FinoraNumericStyles.hero,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Layered progress: reserved + spent
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    LinearProgressIndicator(
                        progress = { reservedProgress },
                        modifier = Modifier.fillMaxSize(),
                        color = semantics.champagne.copy(alpha = 0.55f),
                        trackColor = Color.Transparent
                    )
                    LinearProgressIndicator(
                        progress = { spentProgress },
                        modifier = Modifier.fillMaxSize(),
                        color = if (isTotalOver) semantics.expense else MaterialTheme.colorScheme.secondary,
                        trackColor = Color.Transparent
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = semantics.hairline)
                Spacer(modifier = Modifier.height(12.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.budget_used),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "RM ${formatCurrency(totalSpent, includeDecimals = false)}",
                            style = FinoraNumericStyles.row,
                            color = if (isTotalOver) semantics.expense else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.text_reserved),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "RM ${formatCurrency(totalSubscriptions, includeDecimals = false)}",
                            style = FinoraNumericStyles.row,
                            color = semantics.champagne
                        )
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isZh) "日均可用" else "Daily Safe",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "RM ${formatCurrency(dailySafeToSpend, includeDecimals = false)}",
                            style = FinoraNumericStyles.row,
                            color = semantics.income
                        )
                    }
                }
            }
        }

        // Subscriptions Entry Card
        item {
            FinoraCard(
                onClick = onOpenSubscriptions,
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(semantics.champagneContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Repeat, null, tint = semantics.champagne, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_subscriptions),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        val countDesc = if (isZh) {
                            "${subscriptions.size} 个固定扣款 · 每月 RM ${formatCurrency(totalSubscriptions)}"
                        } else {
                            "${subscriptions.size} active · RM ${formatCurrency(totalSubscriptions)}/mo"
                        }
                        Text(
                            text = countDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Proactive Next-7-Days Upcoming Subscriptions Strip
        if (upcomingBills.isNotEmpty()) {
            item {
                val upcomingTotal = remember(upcomingBills) { upcomingBills.sumOf { it.subscription.amount } }
                FinoraCard(
                    onClick = onOpenSubscriptions,
                    containerColor = semantics.champagneContainer,
                    borderColor = semantics.champagne.copy(alpha = 0.35f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.EventAvailable,
                                contentDescription = null,
                                tint = semantics.champagne,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isZh) "未来 7 天待扣款 (${upcomingBills.size})" else "Due Soon · Next 7 Days (${upcomingBills.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = semantics.champagne
                            )
                        }
                        Text(
                            text = "RM ${formatCurrency(upcomingTotal)}",
                            style = FinoraNumericStyles.row,
                            color = semantics.champagne
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        upcomingBills.take(4).forEach { item ->
                            val sub = item.subscription
                            val dueTag = when (item.daysUntilDue) {
                                0 -> if (isZh) "今天扣款" else "Today"
                                1 -> if (isZh) "明天扣款" else "Tomorrow"
                                else -> if (isZh) "${item.daysUntilDue} 天后 · 每月 ${sub.billingDate} 日" else "In ${item.daysUntilDue}d · Day ${sub.billingDate}"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sub.merchant,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "$dueTag · ${sub.accountName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "RM ${formatCurrency(sub.amount)}",
                                    style = FinoraNumericStyles.row,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            FinoraSectionHeader(
                title = stringResource(R.string.budget_detail_hint),
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(allCategories) { category ->
            val spent = categorySpendings[category] ?: 0.0
            val budget = categoryBudgets[category] ?: 0.0
            val hasBudget = budget > 0
            val progress = if (hasBudget) (spent / budget).toFloat().coerceIn(0f, 1f) else 0f
            val isOver = hasBudget && spent > budget

            FinoraCard(
                onClick = { targetCategoryForBudget = category },
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryIconBadge(category = category, type = "EXPENSE", size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "RM ${formatCurrency(spent, includeDecimals = false)}",
                                    style = FinoraNumericStyles.row,
                                    color = if (isOver) semantics.expense else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (hasBudget) " / ${formatCurrency(budget, includeDecimals = false)}"
                                    else " / ${stringResource(R.string.budget_unlimited)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (hasBudget) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (isOver) semantics.expense else MaterialTheme.colorScheme.secondary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTotalBudgetDialog) {
        BudgetInputDialog(
            title = stringResource(R.string.dialog_set_total_budget),
            init = monthlyBudget,
            onDismiss = { showTotalBudgetDialog = false },
            onConfirm = { viewModel.updateMonthlyBudget(it); showTotalBudgetDialog = false }
        )
    }

    if (targetCategoryForBudget != null) {
        BudgetInputDialog(
            title = "${stringResource(R.string.dialog_set_cat_budget)} $targetCategoryForBudget",
            init = categoryBudgets[targetCategoryForBudget] ?: 0.0,
            onDismiss = { targetCategoryForBudget = null },
            onConfirm = { viewModel.updateCategoryBudget(targetCategoryForBudget!!, it); targetCategoryForBudget = null },
            onDelete = { viewModel.updateCategoryBudget(targetCategoryForBudget!!, 0.0); targetCategoryForBudget = null }
        )
    }
}

@Composable
private fun BudgetInputDialog(
    title: String,
    init: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val semantics = LocalFinoraColors.current
    var value by remember { mutableStateOf(if (init > 0) String.format(Locale.US, "%.0f", init) else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { if (it.all { c -> c.isDigit() || c == '.' }) value = it },
                label = { Text(stringResource(R.string.hint_amount)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(value.toDoubleOrNull() ?: 0.0) }) {
                Text(stringResource(R.string.btn_save))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = semantics.expense)
                    ) {
                        Text(stringResource(R.string.btn_delete))
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) }
            }
        }
    )
}
