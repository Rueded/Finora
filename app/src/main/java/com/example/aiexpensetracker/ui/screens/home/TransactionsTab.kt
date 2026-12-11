package com.example.aiexpensetracker.ui.screens.home

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.database.PendingNotificationEntity
import com.example.aiexpensetracker.database.SubscriptionEntity
import com.example.aiexpensetracker.ui.components.FinoraAmountText
import com.example.aiexpensetracker.ui.components.FinoraCard
import com.example.aiexpensetracker.ui.components.FinoraSectionHeader
import com.example.aiexpensetracker.ui.components.MomTrendBadge
import com.example.aiexpensetracker.ui.components.formatCurrency
import com.example.aiexpensetracker.ui.components.swipeMonthNavigation
import com.example.aiexpensetracker.ui.theme.FinoraNumericStyles
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import com.example.aiexpensetracker.viewmodel.AccountBalance
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import com.example.aiexpensetracker.viewmodel.SubscriptionSuggestion
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TransactionsTab(
    viewModel: HomeViewModel,
    listState: LazyListState,
    isSearchActive: Boolean,
    isCalendarView: Boolean,
    onToggleCalendarView: (Boolean) -> Unit,
    isBalanceVisible: Boolean,
    onToggleBalanceVisible: () -> Unit,
    onEditExpense: (ExpenseEntity) -> Unit,
    onDeleteWithUndo: (ExpenseEntity) -> Unit,
    onConfirmSubscription: (SubscriptionSuggestion) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val semantics = LocalFinoraColors.current
    val isZh = Locale.getDefault().language == "zh"
    val prefs = remember { context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE) }

    var isListenerEnabled by remember {
        mutableStateOf(NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName))
    }
    var listenerBannerDismissed by remember {
        mutableStateOf(prefs.getBoolean("dismiss_listener_banner", false))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isListenerEnabled = NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val expenses by viewModel.filteredExpenses.collectAsState(initial = emptyList())
    val accountBalances by viewModel.accountBalances.collectAsState(initial = emptyList())
    val totalNetBalance by viewModel.totalNetBalance.collectAsState(initial = 0.0)
    val accountFilter by viewModel.accountFilter.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState(initial = emptyList())
    val pendingList by viewModel.pendingNotifications.collectAsState(initial = emptyList())
    val subscriptionSuggestions by viewModel.subscriptionSuggestions.collectAsState()
    val smartPrediction by viewModel.smartPrediction.collectAsState()
    val currentMonthMillis by viewModel.currentMonth.collectAsState()
    val categoryFilter by viewModel.categoryFilter.collectAsState()
    val pendingClaimsCount by viewModel.pendingClaimsCount.collectAsState(initial = 0)
    val pendingClaimsTotal by viewModel.pendingClaimsTotal.collectAsState(initial = 0.0)
    val momDeltaPercent by viewModel.momDeltaPercent.collectAsState(initial = null)

    var selectedDay by remember { mutableStateOf<Int?>(null) }
    var typeFilter by remember { mutableStateOf<String?>(null) }
    var claimOnlyFilter by remember { mutableStateOf(false) }
    var expenseToDelete by remember { mutableStateOf<ExpenseEntity?>(null) }
    val activeSearchQuery by viewModel.searchQuery.collectAsState()
    var selectedIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var showBatchCategoryDialog by remember { mutableStateOf(false) }
    var claimToSettle by remember { mutableStateOf<ExpenseEntity?>(null) }
    LaunchedEffect(currentMonthMillis, isCalendarView) { selectedDay = null }

    val latestExpense = expenses.firstOrNull()
    LaunchedEffect(latestExpense) {
        if (latestExpense != null && latestExpense.type == "EXPENSE") {
            viewModel.checkLatestExpenseForSubscription(context, latestExpense)
        }
    }

    val finalExpenses = remember(expenses, selectedDay, isCalendarView, categoryFilter, typeFilter, claimOnlyFilter) {
        var list = expenses
        if (isCalendarView && selectedDay != null) {
            list = list.filter {
                Calendar.getInstance().apply { timeInMillis = it.timestamp }.get(Calendar.DAY_OF_MONTH) == selectedDay
            }
        }
        if (categoryFilter != null) {
            list = list.filter { it.category == categoryFilter }
        }
        if (typeFilter != null) {
            list = list.filter { it.type == typeFilter }
        }
        if (claimOnlyFilter) {
            list = list.filter { it.claimStatus == 1 }
        }
        list
    }

    val periodExpense = remember(finalExpenses) { finalExpenses.filter { it.type == "EXPENSE" }.sumOf { it.amount } }
    val periodIncome = remember(finalExpenses) { finalExpenses.filter { it.type == "INCOME" }.sumOf { it.amount } }
    val periodNet = periodIncome - periodExpense

    // Cumulative balance: inherits all past months' income, expenses & initial account balances.
    val displayedNetWorth = remember(accountBalances, totalNetBalance, accountFilter) {
        if (accountFilter != null) {
            accountBalances.find { it.name == accountFilter }?.balance ?: 0.0
        } else {
            totalNetBalance
        }
    }

    val dateHeaderPattern = if (isZh) "MM月dd日 · EEEE" else "MMM dd · EEEE"
    val groupedExpenses = remember(finalExpenses, dateHeaderPattern) {
        val fmt = SimpleDateFormat(dateHeaderPattern, Locale.getDefault())
        finalExpenses.groupBy { fmt.format(Date(it.timestamp)) }
    }

    val todaySubs = remember(selectedDay, subscriptions) {
        if (selectedDay != null) subscriptions.filter { it.billingDate == selectedDay } else emptyList()
    }

    val currentSubSuggestion = subscriptionSuggestions.firstOrNull()

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .swipeMonthNavigation(
                enabled = !isSearchActive,
                onPrevMonth = { viewModel.prevMonth() },
                onNextMonth = { viewModel.nextMonth() }
            ),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Month Selector + View Toggle
        if (!isSearchActive) {
            item {
                val monthFmt = remember(isZh) {
                    SimpleDateFormat(if (isZh) "yyyy年 MM月" else "MMMM yyyy", Locale.getDefault())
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
                        IconButton(onClick = { viewModel.prevMonth() }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month", modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = monthFmt.format(Date(currentMonthMillis)),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(onClick = { viewModel.nextMonth() }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month", modifier = Modifier.size(18.dp))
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
                        ViewModeIconButton(
                            selected = !isCalendarView,
                            icon = Icons.AutoMirrored.Outlined.List,
                            contentDescription = "List",
                            onClick = { onToggleCalendarView(false) }
                        )
                        ViewModeIconButton(
                            selected = isCalendarView,
                            icon = Icons.Outlined.CalendarMonth,
                            contentDescription = "Calendar",
                            onClick = { onToggleCalendarView(true) }
                        )
                    }
                }
            }
        } else {
            item {
                Text(
                    text = stringResource(R.string.search_result_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        // Hero Net Worth + Period Cashflow Card
        item {
            val heroLabel = when {
                accountFilter != null -> {
                    val accName = if (accountFilter == "Cash") stringResource(R.string.text_cash) else accountFilter!!
                    if (isZh) "$accName 累计余额" else "$accName Balance"
                }
                else -> if (isZh) "总资产结余" else "Total Balance"
            }
            val flowPrefixLabel = when {
                isSearchActive -> if (isZh) "搜索汇总" else "Filtered"
                isCalendarView && selectedDay != null -> stringResource(R.string.text_daily_summary)
                else -> if (isZh) "本月" else "Month"
            }

            FinoraCard(
                containerColor = MaterialTheme.colorScheme.surface,
                contentPadding = PaddingValues(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = heroLabel.uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = onToggleBalanceVisible,
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = if (isBalanceVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = if (isZh) "切换余额显示" else "Toggle balance visibility",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (accountFilter != null) {
                        Text(
                            text = if (isZh) "查看全部" else "All accounts",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { viewModel.setAccountFilter(null) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FinoraAmountText(
                        amount = abs(displayedNetWorth),
                        prefix = if (displayedNetWorth < 0) "-" else "",
                        isVisible = isBalanceVisible,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = FinoraNumericStyles.hero,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!isSearchActive && isBalanceVisible) {
                        MomTrendBadge(deltaPercent = momDeltaPercent, isZh = isZh)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = semantics.hairline)
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$flowPrefixLabel · ${stringResource(R.string.total_income)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(3.dp))
                        FinoraAmountText(
                            amount = periodIncome,
                            prefix = "+",
                            isVisible = isBalanceVisible,
                            color = semantics.income,
                            style = FinoraNumericStyles.row
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$flowPrefixLabel · ${stringResource(R.string.total_expense)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(3.dp))
                        FinoraAmountText(
                            amount = periodExpense,
                            prefix = "-",
                            isVisible = isBalanceVisible,
                            color = semantics.expense,
                            style = FinoraNumericStyles.row
                        )
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isZh) "$flowPrefixLabel · 净额" else "$flowPrefixLabel · Net",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(3.dp))
                        FinoraAmountText(
                            amount = abs(periodNet),
                            prefix = if (periodNet > 0) "+" else if (periodNet < 0) "-" else "",
                            isVisible = isBalanceVisible,
                            color = when {
                                periodNet > 0 -> semantics.income
                                periodNet < 0 -> semantics.expense
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            style = FinoraNumericStyles.row
                        )
                    }
                }
            }
        }

        // Auto-Tracking Onboarding Card (shown only if Notification Listener permission is off)
        if (!isSearchActive && !isListenerEnabled && !listenerBannerDismissed) {
            item {
                FinoraCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isZh) "开启自动记账监听" else "Enable Automatic Tracking",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isZh) "授权读取银行与钱包通知，消费后自动入账" else "Grant notification access to log bank & e-wallet spend automatically",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                listenerBannerDismissed = true
                                prefs.edit().putBoolean("dismiss_listener_banner", true).apply()
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            try {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            } catch (_: Exception) {}
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isZh) "前往授权" else "Grant Permission")
                    }
                }
            }
        }

        // Account Balances Rail (Tap to Filter, Long-press or Tune to Adjust/Delete)
        if (!isSearchActive) {
            item {
                AccountBalanceRail(
                    balances = accountBalances,
                    selectedAccount = accountFilter,
                    onSelectAccount = { acc ->
                        viewModel.setAccountFilter(if (accountFilter == acc) null else acc)
                    },
                    onAddAccount = { viewModel.addNewAccount(it) },
                    onDeleteAccount = {
                        if (accountFilter == it) viewModel.setAccountFilter(null)
                        viewModel.deleteAccount(it)
                    },
                    onAdjustBalance = { name, bal -> viewModel.adjustAccountBalance(name, bal) },
                    isVisible = isBalanceVisible
                )
            }
        }

        // Quick Filter Chips (Type + Category)
        item {
            val typeChips = listOf(
                null to (if (isZh) "全部" else "All"),
                "EXPENSE" to stringResource(R.string.type_expense),
                "INCOME" to stringResource(R.string.type_income),
                "TRANSFER" to stringResource(R.string.type_trans)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val hasActiveFilter = typeFilter != null || categoryFilter != null || claimOnlyFilter || accountFilter != null ||
                    activeSearchQuery.isNotBlank() || selectedDay != null
                if (hasActiveFilter) {
                    item(key = "reset_filters_chip") {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    typeFilter = null
                                    claimOnlyFilter = false
                                    selectedDay = null
                                    viewModel.setCategoryFilter(null)
                                    viewModel.setAccountFilter(null)
                                    viewModel.onSearchQueryChanged("")
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.RestartAlt,
                                    contentDescription = "Reset filters",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isZh) "重置筛选" else "Reset",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
                items(typeChips) { (key, label) ->
                    val selected = typeFilter == key
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else semantics.hairline),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { typeFilter = key }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                if (pendingClaimsCount > 0 || claimOnlyFilter) {
                    item {
                        Surface(
                            shape = CircleShape,
                            color = if (claimOnlyFilter) semantics.champagneContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (claimOnlyFilter) semantics.champagne else semantics.champagne.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { claimOnlyFilter = !claimOnlyFilter }
                        ) {
                            Text(
                                text = if (isZh) "待报销 ($pendingClaimsCount) · RM ${formatCurrency(pendingClaimsTotal)}"
                                else "Claims ($pendingClaimsCount) · RM ${formatCurrency(pendingClaimsTotal)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantics.champagne,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                if (categoryFilter != null) {
                    item {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { viewModel.setCategoryFilter(null) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = categoryFilter!!,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Outlined.Close, contentDescription = "Clear", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }

        // Smart Inbox: Pending Notifications + Subscription Suggestions + Smart Prediction
        if (pendingList.size >= 2) {
            item(key = "pending_header") {
                FinoraSectionHeader(
                    title = if (isZh) "待确认通知 (${pendingList.size})" else "Pending Review (${pendingList.size})",
                    actionLabel = if (isZh) "全部 AI 识别" else "Retry All AI",
                    onActionClick = { viewModel.retryAllPendingNotifications(context) }
                )
            }
        }
        items(pendingList, key = { "pending_${it.id}" }) { pending ->
            PendingNotificationCard(
                item = pending,
                onRetryAi = { viewModel.retryPendingNotification(context, pending) },
                onQuickEdit = {
                    val draft = ExpenseEntity(
                        id = 0,
                        amount = pending.guessedAmount ?: 0.0,
                        type = pending.guessedType,
                        merchant = pending.title.ifBlank { pending.accountName },
                        category = "Other",
                        timestamp = pending.timestamp,
                        originalText = pending.text,
                        note = "",
                        accountName = pending.accountName
                    )
                    viewModel.dismissPendingNotification(pending)
                    onEditExpense(draft)
                },
                onDismiss = { viewModel.dismissPendingNotification(pending) }
            )
        }

        if (currentSubSuggestion != null) {
            item(key = "sub_suggestion_${currentSubSuggestion.expense.id}") {
                FinoraCard(
                    containerColor = semantics.champagneContainer,
                    borderColor = semantics.champagne.copy(alpha = 0.35f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Repeat, null, tint = semantics.champagne, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.sub_detect_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = semantics.champagne,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            R.string.sub_detect_msg,
                            currentSubSuggestion.expense.merchant,
                            formatCurrency(currentSubSuggestion.expense.amount)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { viewModel.dismissSuggestion(context, currentSubSuggestion, ignoreMerchantForever = true) }) {
                            Text(if (isZh) "不再提醒" else "Never", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { viewModel.dismissSuggestion(context, currentSubSuggestion, ignoreMerchantForever = false) }) {
                            Text(stringResource(R.string.btn_no), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(4.dp))
                        Button(
                            onClick = { onConfirmSubscription(currentSubSuggestion) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(stringResource(R.string.btn_yes_add))
                        }
                    }
                }
            }
        }

        item {
            AnimatedVisibility(
                visible = smartPrediction != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                smartPrediction?.let { prediction ->
                    FinoraCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.predict_message, prediction.merchant),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = stringResource(R.string.predict_amount, formatCurrency(prediction.amount)),
                                    style = FinoraNumericStyles.caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { viewModel.dismissPrediction() }) {
                                Text(stringResource(R.string.btn_no_need))
                            }
                            Button(
                                onClick = { viewModel.acceptPrediction(prediction) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(stringResource(R.string.btn_record_it))
                            }
                        }
                    }
                }
            }
        }

        // Calendar Grid
        if (isCalendarView) {
            item {
                CalendarGridCard(
                    currentMonthMillis = currentMonthMillis,
                    expenses = expenses,
                    selectedDate = selectedDay,
                    onDateSelected = { selectedDay = if (selectedDay == it) null else it },
                    subscriptions = subscriptions
                )
            }
        }

        // Upcoming subscriptions for selected day
        if (isCalendarView && selectedDay != null && todaySubs.isNotEmpty()) {
            item {
                FinoraSectionHeader(title = stringResource(R.string.text_upcoming))
            }
            items(todaySubs) { sub ->
                FinoraCard(
                    containerColor = semantics.champagneContainer,
                    borderColor = semantics.champagne.copy(alpha = 0.3f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(sub.merchant, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                            Text(
                                stringResource(R.string.text_subscription_fixed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FinoraAmountText(
                            amount = sub.amount,
                            isVisible = isBalanceVisible,
                            color = semantics.champagne,
                            style = FinoraNumericStyles.row
                        )
                    }
                }
            }
        }

        // Batch Multi-Select Action Bar
        if (selectedIds.isNotEmpty()) {
            stickyHeader(key = "batch_bar") {
                FinoraCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isZh) "已选 ${selectedIds.size} 项" else "${selectedIds.size} selected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { showBatchCategoryDialog = true }) {
                                Text(if (isZh) "改分类" else "Category")
                            }
                            TextButton(
                                onClick = {
                                    val targets = finalExpenses.filter { it.id in selectedIds }
                                    viewModel.batchDeleteExpenses(targets)
                                    selectedIds = emptySet()
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = semantics.expense)
                            ) {
                                Text(stringResource(R.string.btn_delete))
                            }
                            IconButton(onClick = { selectedIds = emptySet() }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Outlined.Close, contentDescription = "Cancel selection", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Grouped Transactions with Swipe-to-Delete & Long-press Multi-Select
        if (finalExpenses.isEmpty() && todaySubs.isEmpty()) {
            item {
                FinoraCard(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    contentPadding = PaddingValues(vertical = 36.dp, horizontal = 16.dp)
                ) {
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
            groupedExpenses.forEach { (header, dayExpenses) ->
                stickyHeader(key = "header_$header") {
                    val daySpent = dayExpenses.filter { it.type == "EXPENSE" }.sumOf { it.amount }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = header.uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (daySpent > 0 && isBalanceVisible) {
                            Text(
                                text = "-RM ${formatCurrency(daySpent)}",
                                style = FinoraNumericStyles.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(dayExpenses, key = { it.id }) { expense ->
                    val isRowSelected = expense.id in selectedIds
                    val inSelectionMode = selectedIds.isNotEmpty()
                    // A swipe only ASKS to delete (needs a long, deliberate swipe + a confirmation);
                    // the row always snaps back, so an accidental swipe can never remove a bill.
                    val dismissState = rememberSwipeToDismissBoxState(
                        positionalThreshold = { totalDistance -> totalDistance * 0.65f },
                        confirmValueChange = { value ->
                            if (!inSelectionMode && value == SwipeToDismissBoxValue.EndToStart) {
                                expenseToDelete = expense
                            }
                            false
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = !inSelectionMode,
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(semantics.expenseContainer)
                                    .padding(horizontal = 20.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete",
                                    tint = semantics.expense
                                )
                            }
                        },
                        content = {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        1.dp,
                                        if (isRowSelected) MaterialTheme.colorScheme.secondary else semantics.hairline,
                                        RoundedCornerShape(14.dp)
                                    )
                            ) {
                                TransactionRow(
                                    expense = expense,
                                    isBalanceVisible = isBalanceVisible,
                                    isSelected = isRowSelected,
                                    onSettleClaim = { target ->
                                        if (target.claimStatus == 1) {
                                            claimToSettle = target
                                        } else {
                                            viewModel.settleExpenseClaim(target)
                                        }
                                    },
                                    onClick = {
                                        if (inSelectionMode) {
                                            selectedIds = if (isRowSelected) selectedIds - expense.id else selectedIds + expense.id
                                        } else if (expense.type != "ADJUST") {
                                            // Calibration entries are audit records: view/delete only, not editable.
                                            onEditExpense(expense)
                                        }
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedIds = if (isRowSelected) selectedIds - expense.id else selectedIds + expense.id
                                    }
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    expenseToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { expenseToDelete = null },
            title = { Text(if (isZh) "删除这笔账单？" else "Delete this bill?") },
            text = { Text("${target.merchant} · RM ${formatCurrency(target.amount)}") },
            confirmButton = {
                Button(onClick = {
                    expenseToDelete = null
                    onDeleteWithUndo(target)
                }) { Text(if (isZh) "删除" else "Delete") }
            },
            dismissButton = {
                TextButton(onClick = { expenseToDelete = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    claimToSettle?.let { target ->
        AlertDialog(
            onDismissRequest = { claimToSettle = null },
            title = { Text(if (isZh) "结算报销单" else "Settle Reimbursement") },
            text = {
                Text(
                    if (isZh) {
                        "${target.merchant} · RM ${formatCurrency(target.amount)}\n是否同时在「${target.accountName}」记录一笔回款收入？"
                    } else {
                        "${target.merchant} · RM ${formatCurrency(target.amount)}\nAlso log a matching reimbursement income into \"${target.accountName}\"?"
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.settleExpenseClaim(target, recordReimbursementIncome = true)
                    claimToSettle = null
                }) {
                    Text(if (isZh) "结算并记入回款" else "Settle + Log Income")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { claimToSettle = null }) {
                        Text(stringResource(R.string.btn_cancel))
                    }
                    TextButton(onClick = {
                        viewModel.settleExpenseClaim(target, recordReimbursementIncome = false)
                        claimToSettle = null
                    }) {
                        Text(if (isZh) "仅标为已结" else "Mark Only")
                    }
                }
            }
        )
    }

    if (showBatchCategoryDialog && selectedIds.isNotEmpty()) {
        val categories = listOf(
            stringResource(R.string.cat_food),
            stringResource(R.string.cat_transport),
            stringResource(R.string.cat_shopping),
            stringResource(R.string.cat_entertainment),
            stringResource(R.string.cat_home),
            stringResource(R.string.cat_medical),
            stringResource(R.string.cat_other)
        )
        AlertDialog(
            onDismissRequest = { showBatchCategoryDialog = false },
            title = { Text(if (isZh) "批量修改分类" else "Set Category (${selectedIds.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    categories.forEach { cat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val targets = finalExpenses.filter { it.id in selectedIds }
                                    viewModel.batchUpdateCategory(targets, cat)
                                    selectedIds = emptySet()
                                    showBatchCategoryDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(cat, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBatchCategoryDialog = false }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }
}

@Composable
private fun ViewModeIconButton(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun PendingNotificationCard(
    item: PendingNotificationEntity,
    onRetryAi: () -> Unit,
    onQuickEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    val semantics = LocalFinoraColors.current
    FinoraCard(
        containerColor = semantics.warningContainer,
        borderColor = semantics.warning.copy(alpha = 0.35f),
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.NotificationsActive, null, tint = semantics.warning, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${item.accountName} · Pending Review",
                style = MaterialTheme.typography.titleSmall,
                color = semantics.warning,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (item.guessedAmount != null && item.guessedAmount > 0) {
                Text(
                    text = "RM ${formatCurrency(item.guessedAmount)}",
                    style = FinoraNumericStyles.row,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "${item.title}: ${item.text}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_no_need), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(
                onClick = onQuickEdit,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                border = BorderStroke(1.dp, semantics.hairline)
            ) {
                Text(stringResource(R.string.btn_confirm))
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onRetryAi,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Retry AI")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountBalanceRail(
    balances: List<AccountBalance>,
    selectedAccount: String?,
    onSelectAccount: (String) -> Unit,
    onAddAccount: (String) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onAdjustBalance: (String, Double) -> Unit,
    isVisible: Boolean
) {
    val semantics = LocalFinoraColors.current
    var showAddDialog by remember { mutableStateOf(false) }
    var accountActionSheet by remember { mutableStateOf<AccountBalance?>(null) }
    var showAdjustDialog by remember { mutableStateOf(false) }
    var accountToDelete by remember { mutableStateOf<String?>(null) }

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(balances) { acc ->
            val displayName = if (acc.name == "Cash") stringResource(R.string.text_cash) else acc.name
            val isSelected = selectedAccount == acc.name
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary else semantics.hairline
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .combinedClickable(
                        onClick = { onSelectAccount(acc.name) },
                        onLongClick = { accountActionSheet = acc }
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(3.dp))
                        FinoraAmountText(
                            amount = acc.balance,
                            prefix = if (acc.balance < 0) "-" else "",
                            isVisible = isVisible,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = FinoraNumericStyles.row
                        )
                    }
                    if (isSelected) {
                        Spacer(Modifier.width(10.dp))
                        IconButton(
                            onClick = { accountActionSheet = acc },
                            modifier = Modifier.size(22.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = "Manage account",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, semantics.hairline),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showAddDialog = true }
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add account", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    if (accountActionSheet != null) {
        val displayName = if (accountActionSheet!!.name == "Cash") stringResource(R.string.text_cash) else accountActionSheet!!.name
        AlertDialog(
            onDismissRequest = { accountActionSheet = null },
            title = { Text(displayName) },
            text = { Text(stringResource(R.string.dialog_account_action)) },
            confirmButton = {
                TextButton(onClick = { showAdjustDialog = true }) {
                    Text(stringResource(R.string.dialog_adjust_balance))
                }
            },
            dismissButton = {
                if (accountActionSheet?.name != "Cash") {
                    TextButton(
                        onClick = { accountToDelete = accountActionSheet!!.name; accountActionSheet = null },
                        colors = ButtonDefaults.textButtonColors(contentColor = semantics.expense)
                    ) { Text(stringResource(R.string.btn_delete)) }
                }
            }
        )
    }

    if (showAdjustDialog && accountActionSheet != null) {
        var newBalanceStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdjustDialog = false; accountActionSheet = null },
            title = { Text(stringResource(R.string.dialog_adjust_balance)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.dialog_current_balance, formatCurrency(accountActionSheet!!.balance)),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newBalanceStr,
                        onValueChange = { if (it.all { c -> c.isDigit() || c == '.' || c == '-' }) newBalanceStr = it },
                        label = { Text(stringResource(R.string.hint_actual_balance)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val bal = newBalanceStr.toDoubleOrNull()
                    if (bal != null) {
                        onAdjustBalance(accountActionSheet!!.name, bal)
                        showAdjustDialog = false
                        accountActionSheet = null
                    }
                }) { Text(stringResource(R.string.btn_confirm)) }
            }
        )
    }

    if (showAddDialog) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("${stringResource(R.string.btn_add)} ${stringResource(R.string.label_account)}") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.label_account)) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = { if (newName.isNotBlank()) { onAddAccount(newName.trim()); showAddDialog = false } }) {
                    Text(stringResource(R.string.btn_add))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }

    if (accountToDelete != null) {
        AlertDialog(
            onDismissRequest = { accountToDelete = null },
            title = { Text(stringResource(R.string.dialog_delete_account)) },
            text = { Text(stringResource(R.string.dialog_delete_account_msg, accountToDelete!!)) },
            confirmButton = {
                TextButton(
                    onClick = { onDeleteAccount(accountToDelete!!); accountToDelete = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = semantics.expense)
                ) { Text(stringResource(R.string.btn_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { accountToDelete = null }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }
}

@Composable
private fun CalendarGridCard(
    currentMonthMillis: Long,
    expenses: List<ExpenseEntity>,
    selectedDate: Int?,
    onDateSelected: (Int) -> Unit,
    subscriptions: List<SubscriptionEntity>
) {
    val semantics = LocalFinoraColors.current
    val calendar = remember(currentMonthMillis) {
        Calendar.getInstance().apply {
            timeInMillis = currentMonthMillis
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    val offset = calendar.get(Calendar.DAY_OF_WEEK) - 1

    val todayCal = Calendar.getInstance()
    val currentRealDay = todayCal.get(Calendar.DAY_OF_MONTH)
    val isSameMonthAsReal = calendar.get(Calendar.MONTH) == todayCal.get(Calendar.MONTH) &&
        calendar.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR)

    val dayStatus = remember(expenses, currentMonthMillis, subscriptions) {
        val map = mutableMapOf<Int, Triple<Boolean, Boolean, Boolean>>()
        val cal = Calendar.getInstance()
        expenses.forEach {
            cal.timeInMillis = it.timestamp
            val day = cal.get(Calendar.DAY_OF_MONTH)
            val current = map.getOrDefault(day, Triple(false, false, false))
            if (it.type == "EXPENSE") map[day] = current.copy(first = true)
            else if (it.type == "INCOME") map[day] = current.copy(second = true)
        }
        if (isSameMonthAsReal) {
            subscriptions.forEach { sub ->
                if (sub.billingDate >= currentRealDay) {
                    val current = map.getOrDefault(sub.billingDate, Triple(false, false, false))
                    map[sub.billingDate] = current.copy(third = true)
                }
            }
        }
        map
    }

    val weeks = listOf("S", "M", "T", "W", "T", "F", "S")
    FinoraCard(contentPadding = PaddingValues(14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            weeks.forEach { day ->
                Text(
                    text = day,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            modifier = Modifier.height(244.dp),
            userScrollEnabled = false
        ) {
            items(offset) { Box(modifier = Modifier.size(38.dp)) }
            items(daysInMonth) { index ->
                val day = index + 1
                val isSelected = selectedDate == day
                val status = dayStatus[day]
                val hasExpense = status?.first == true
                val hasIncome = status?.second == true
                val hasSub = status?.third == true

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { onDateSelected(day) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = day.toString(),
                            style = FinoraNumericStyles.caption,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                        if (!isSelected && (hasExpense || hasIncome || hasSub)) {
                            Row(modifier = Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (hasExpense) Box(Modifier.size(4.dp).background(semantics.expense, CircleShape))
                                if (hasIncome) Box(Modifier.size(4.dp).background(semantics.income, CircleShape))
                                if (hasSub) Box(Modifier.size(4.dp).background(semantics.champagne, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}
