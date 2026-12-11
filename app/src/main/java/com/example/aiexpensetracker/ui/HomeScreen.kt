package com.example.aiexpensetracker.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Stars
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.database.AppDatabase
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.donut.DonutScreen
import com.example.aiexpensetracker.ui.components.StatusPill
import com.example.aiexpensetracker.ui.screens.add.AddExpenseSheet
import com.example.aiexpensetracker.ui.screens.home.TransactionsTab
import com.example.aiexpensetracker.ui.screens.insights.InsightsTab
import com.example.aiexpensetracker.ui.screens.plan.PlanTab
import com.example.aiexpensetracker.ui.screens.settings.ManageTab
import com.example.aiexpensetracker.ui.screens.subscreens.AboutScreen
import com.example.aiexpensetracker.ui.screens.subscreens.FeedbackScreen
import com.example.aiexpensetracker.ui.screens.subscreens.IgnoredLogsScreen
import com.example.aiexpensetracker.ui.screens.subscreens.LearningListScreen
import com.example.aiexpensetracker.ui.screens.subscreens.PremiumScreen
import com.example.aiexpensetracker.ui.screens.subscreens.SubscriptionsScreen
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import com.example.aiexpensetracker.viewmodel.SubscriptionSuggestion
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.api.services.drive.DriveScopes
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

enum class AppScreen {
    Home, Stats, Budget, Manage,
    Learning, Logs, About, Subscriptions, Feedback, Premium, Whitelist, Donut
}

private val PRIMARY_TABS = setOf(AppScreen.Home, AppScreen.Stats, AppScreen.Budget, AppScreen.Manage)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    isDarkTheme: Boolean,
    accountList: List<String>,
    onToggleTheme: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantics = LocalFinoraColors.current
    val prefs = remember { context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE) }
    val isZh = Locale.getDefault().language == "zh"

    var currentScreen by remember { mutableStateOf(AppScreen.Home) }
    var lastPrimaryTab by remember { mutableStateOf(AppScreen.Home) }
    var showChatBot by remember { mutableStateOf(false) }

    var showAddExpenseSheet by remember { mutableStateOf(false) }
    var expenseToEdit by remember { mutableStateOf<ExpenseEntity?>(null) }
    var expenseToDeleteConfirm by remember { mutableStateOf<ExpenseEntity?>(null) }
    var suggestionToEdit by remember { mutableStateOf<SubscriptionSuggestion?>(null) }

    val scannedReceipt by viewModel.scannedReceipt.collectAsState()
    val currencyRates by viewModel.currencyRates.collectAsState()
    val isDemoMode by viewModel.isDemoMode.collectAsState()
    val showPaywall by viewModel.showPaywall.collectAsState()
    var exportDialogFormat by remember { mutableStateOf<String?>(null) } // "CSV" or "PDF"
    var pendingExportStartMs by remember { mutableStateOf<Long?>(null) }
    var pendingExportEndMs by remember { mutableStateOf<Long?>(null) }
    var pendingExportRangeLabel by remember { mutableStateOf("All Time") }
    var showExitDemoDialog by remember { mutableStateOf(false) }
    val updateInfo by viewModel.updateInfo.collectAsState()
    val forceUpdate by viewModel.forceUpdate.collectAsState()
    val editRequest by viewModel.editRequest.collectAsState()
    val widgetAction by viewModel.widgetAction.collectAsState()

    var isTracking by remember { mutableStateOf(prefs.getBoolean("tracking_enabled", true)) }
    var isBalanceVisible by remember { mutableStateOf(prefs.getBoolean("balance_visible", true)) }
    val searchQuery by viewModel.searchQuery.collectAsState()
    var isSearchActive by remember { mutableStateOf(false) }
    var isCalendarView by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val showScrollToTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 1 } }
    val snackbarHostState = remember { SnackbarHostState() }

    val focusRequester = remember { FocusRequester() }
    // A jump from Insights (e.g. tap a merchant) sets a search query; make it visible & clearable.
    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotBlank() && !isSearchActive) isSearchActive = true
    }
    val focusManager = LocalFocusManager.current

    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    fun createTempPictureUri(): Uri {
        val tempFile = File.createTempFile("receipt_${System.currentTimeMillis()}", ".jpg", context.cacheDir)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            viewModel.scanReceipt(context, it) { showAddExpenseSheet = true }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && tempCameraUri != null) {
            viewModel.scanReceipt(context, tempCameraUri!!) { showAddExpenseSheet = true }
        }
    }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)
                viewModel.initializeDriveHelper(context, account)
                Toast.makeText(context, "Connected: ${account.email}", Toast.LENGTH_SHORT).show()
                viewModel.performCloudRestore(context)
            } catch (_: ApiException) {
                Toast.makeText(context, "Sign-in cancelled", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { viewModel.exportCsvRange(context, it, pendingExportStartMs, pendingExportEndMs, pendingExportRangeLabel) }
    }
    val exportPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
        uri?.let { viewModel.exportPdfRange(context, it, pendingExportStartMs, pendingExportEndMs, pendingExportRangeLabel) }
    }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.backupData(context, it) }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.restoreData(context, it) }
    }

    LaunchedEffect(scannedReceipt) {
        if (scannedReceipt != null) {
            showAddExpenseSheet = true
        }
    }

    LaunchedEffect(editRequest) {
        editRequest?.let { id ->
            val target = viewModel.getExpenseById(id)
            if (target != null) {
                expenseToEdit = target
                showAddExpenseSheet = true
            }
            viewModel.clearEditRequest()
        }
    }

    LaunchedEffect(widgetAction) {
        when (widgetAction) {
            com.example.aiexpensetracker.widget.FinoraWidgetProvider.ACTION_QUICK_ADD -> {
                currentScreen = AppScreen.Home
                expenseToEdit = null
                viewModel.clearScannedReceipt()
                showAddExpenseSheet = true
                viewModel.clearWidgetAction()
            }
            com.example.aiexpensetracker.widget.FinoraWidgetProvider.ACTION_QUICK_SCAN -> {
                currentScreen = AppScreen.Home
                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                viewModel.clearWidgetAction()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.applyCachedForceUpdate(context)
        viewModel.checkForUpdates(context, showToastIfLatest = false)
    }

    // Foreground metadata check fallback (12s) when RTDB real-time rules aren't deployed yet
    LaunchedEffect(viewModel.driveServiceHelper) {
        while (true) {
            kotlinx.coroutines.delay(12_000L)
            if (viewModel.driveServiceHelper != null &&
                viewModel.realtimeSyncState.value != com.example.aiexpensetracker.network.RealtimeSyncState.ACTIVE
            ) {
                viewModel.autoRestoreOnOpen(context)
            }
        }
    }

    DisposableEffect(Unit) {
        val listener = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isTracking = prefs.getBoolean("tracking_enabled", true)
                viewModel.autoRestoreOnOpen(context)
            }
        }
        val lifecycle = (context as LifecycleOwner).lifecycle
        lifecycle.addObserver(listener)
        onDispose { lifecycle.removeObserver(listener) }
    }

    fun navigateTo(screen: AppScreen) {
        if (currentScreen in PRIMARY_TABS) lastPrimaryTab = currentScreen
        currentScreen = screen
    }

    // Delete = hide first, really delete (and sync) only after the Undo window closes.
    // Undo therefore just un-hides the bill: nothing was deleted, so nothing can be re-synced away.
    fun deleteWithUndo(expense: ExpenseEntity) {
        viewModel.hideForPendingDelete(expense)
        scope.launch {
            // Dismissing an older snackbar finishes (and commits) its delete first.
            snackbarHostState.currentSnackbarData?.dismiss()
            val msg = if (isZh) "已删除 ${expense.merchant}" else "Deleted ${expense.merchant}"
            val undoLabel = if (isZh) "撤销" else "Undo"
            try {
                val res = snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Long
                )
                if (res == SnackbarResult.ActionPerformed) {
                    viewModel.cancelPendingDelete(expense)
                } else {
                    viewModel.commitPendingDelete(expense)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Screen went away mid-window: keep the bill rather than lose it silently.
                viewModel.cancelPendingDelete(expense)
                throw e
            }
        }
    }

    BackHandler(enabled = showChatBot || currentScreen !in PRIMARY_TABS || isSearchActive) {
        when {
            showChatBot -> showChatBot = false
            isSearchActive -> {
                isSearchActive = false
                viewModel.onSearchQueryChanged("")
            }
            currentScreen !in PRIMARY_TABS -> currentScreen = lastPrimaryTab
        }
    }

    if (showChatBot) {
        val db = remember { AppDatabase.getDatabase(context) }
        val monthExpenses by viewModel.filteredExpenses.collectAsState(initial = emptyList())
        val monthBudget by viewModel.monthlyBudget.collectAsState()
        val balances by viewModel.accountBalances.collectAsState(initial = emptyList())
        val pendingClaimsTotal by viewModel.pendingClaimsTotal.collectAsState(initial = 0.0)
        val snapshot = remember(monthExpenses, monthBudget, balances, pendingClaimsTotal) {
            val spent = monthExpenses.filter { it.type == "EXPENSE" }.sumOf { it.amount }
            val income = monthExpenses.filter { it.type == "INCOME" }.sumOf { it.amount }
            val topCats = monthExpenses.filter { it.type == "EXPENSE" }
                .groupBy { it.category }
                .mapValues { it.value.sumOf { e -> e.amount } }
                .entries.sortedByDescending { it.value }.take(3)
                .joinToString(", ") { "${it.key}: RM ${String.format(Locale.US, "%.0f", it.value)}" }
            val accSummary = balances.joinToString(", ") { "${it.name}: RM ${String.format(Locale.US, "%.2f", it.balance)}" }
            "Monthly Budget: RM ${String.format(Locale.US, "%.0f", monthBudget)}, Month Spent: RM ${String.format(Locale.US, "%.2f", spent)}, Month Income: RM ${String.format(Locale.US, "%.2f", income)}, Remaining Budget: RM ${String.format(Locale.US, "%.2f", (monthBudget - spent).coerceAtLeast(0.0))}, Pending Claims: RM ${String.format(Locale.US, "%.2f", pendingClaimsTotal)}, Top Categories: [$topCats], Accounts: [$accSummary]"
        }
        ChatBotScreen(
            expensesFlow = viewModel.ledgerExpenses,
            chatDao = if (isDemoMode) viewModel.demoChatDao else db.chatDao(),
            accountList = accountList,
            persona = viewModel.getAiPersona(context),
            financialSnapshot = snapshot,
            onBackClick = { showChatBot = false },
            onAddTransactionReturningId = { newExpense -> viewModel.addExpenseReturningId(newExpense) },
            onExpenseClick = { clickedExpense ->
                expenseToEdit = clickedExpense
                showAddExpenseSheet = true
            },
            onLocateExpense = { clickedExpense ->
                viewModel.setAccountFilter(null)
                viewModel.setCategoryFilter(null)
                viewModel.jumpToMonth(clickedExpense.timestamp)
                currentScreen = AppScreen.Home
                showChatBot = false
                expenseToEdit = clickedExpense
                showAddExpenseSheet = true
            },
            onDeleteTransaction = { expense -> deleteWithUndo(expense) }
        )
    } else if (currentScreen !in PRIMARY_TABS) {
        val backToOrigin = { currentScreen = lastPrimaryTab }
        when (currentScreen) {
            AppScreen.Learning -> LearningListScreen(viewModel, onBack = backToOrigin)
            AppScreen.Logs -> IgnoredLogsScreen(viewModel, onBack = backToOrigin)
            AppScreen.Whitelist -> MonitoredAppsScreen(onBack = backToOrigin)
            AppScreen.About -> AboutScreen(viewModel = viewModel, onBack = backToOrigin)
            AppScreen.Subscriptions -> SubscriptionsScreen(viewModel, onBack = backToOrigin)
            AppScreen.Feedback -> FeedbackScreen(viewModel = viewModel, onBack = backToOrigin)
            AppScreen.Premium -> PremiumScreen(viewModel = viewModel, onBack = backToOrigin)
            AppScreen.Donut -> DonutScreen(onBack = backToOrigin)
            else -> Unit
        }
    } else {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            if (isSearchActive) {
                                TextField(
                                    value = searchQuery,
                                    onValueChange = { viewModel.onSearchQueryChanged(it) },
                                    placeholder = { Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyMedium) },
                                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                                    singleLine = true,
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent
                                    ),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
                                )
                                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val titleText = when (currentScreen) {
                                        AppScreen.Home -> stringResource(R.string.app_name)
                                        AppScreen.Stats -> stringResource(R.string.stats_title)
                                        AppScreen.Budget -> stringResource(R.string.budget_title)
                                        AppScreen.Manage -> stringResource(R.string.settings_title)
                                        else -> stringResource(R.string.app_name)
                                    }
                                    Text(
                                        text = titleText,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (currentScreen == AppScreen.Home) {
                                        Spacer(Modifier.width(10.dp))
                                        StatusPill(
                                            label = if (isTracking) (if (isZh) "监听中" else "Live") else (if (isZh) "已暂停" else "Paused"),
                                            active = isTracking,
                                            onClick = {
                                                val next = !isTracking
                                                isTracking = next
                                                com.example.aiexpensetracker.service.NotificationListener.applyTrackingToggle(context, next)
                                            }
                                        )
                                        if (isDemoMode) {
                                            Spacer(Modifier.width(6.dp))
                                            Surface(
                                                shape = CircleShape,
                                                color = semantics.champagneContainer,
                                                border = BorderStroke(1.dp, semantics.champagne.copy(alpha = 0.55f)),
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable { showExitDemoDialog = true }
                                            ) {
                                                Text(
                                                    text = "DEMO",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = semantics.champagne,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        actions = {
                            if (isSearchActive) {
                                IconButton(onClick = { isSearchActive = false; viewModel.onSearchQueryChanged("") }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Close search")
                                }
                            } else if (currentScreen == AppScreen.Home) {
                                IconButton(onClick = { isSearchActive = true }) {
                                    Icon(Icons.Outlined.Search, contentDescription = "Search")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                    HorizontalDivider(color = semantics.hairline)
                }
            },
            bottomBar = {
                Column {
                    HorizontalDivider(color = semantics.hairline)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        NavigationBarItem(
                            icon = { Icon(Icons.Outlined.Home, contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_transactions)) },
                            selected = currentScreen == AppScreen.Home,
                            onClick = { currentScreen = AppScreen.Home },
                            colors = navColors
                        )
                        NavigationBarItem(
                            icon = { Icon(Icons.AutoMirrored.Outlined.TrendingUp, contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_stats)) },
                            selected = currentScreen == AppScreen.Stats,
                            onClick = { currentScreen = AppScreen.Stats },
                            colors = navColors
                        )
                        NavigationBarItem(
                            icon = { Icon(Icons.Outlined.PieChart, contentDescription = null) },
                            label = { Text(stringResource(R.string.budget)) },
                            selected = currentScreen == AppScreen.Budget,
                            onClick = { currentScreen = AppScreen.Budget },
                            colors = navColors
                        )
                        NavigationBarItem(
                            icon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                            label = { Text(if (isZh) "管理" else "Manage") },
                            selected = currentScreen == AppScreen.Manage,
                            onClick = { currentScreen = AppScreen.Manage },
                            colors = navColors
                        )
                    }
                }
            },
            floatingActionButton = {
                if (currentScreen == AppScreen.Home) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AnimatedVisibility(visible = showScrollToTop, enter = fadeIn(), exit = fadeOut()) {
                            SmallFloatingActionButton(
                                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                shape = CircleShape,
                                elevation = FloatingActionButtonDefaults.elevation(0.dp)
                            ) {
                                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Scroll to top")
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SmallFloatingActionButton(
                                onClick = { showChatBot = true },
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.primary,
                                shape = CircleShape,
                                elevation = FloatingActionButtonDefaults.elevation(0.dp),
                                modifier = Modifier.border(1.dp, semantics.hairline, CircleShape)
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = "AI Assistant", modifier = Modifier.size(20.dp))
                            }
                            FloatingActionButton(
                                onClick = {
                                    expenseToEdit = null
                                    viewModel.clearScannedReceipt()
                                    showAddExpenseSheet = true
                                },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                shape = RoundedCornerShape(16.dp),
                                elevation = FloatingActionButtonDefaults.elevation(0.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "Add Transaction")
                            }
                        }
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .padding(paddingValues)
                    .fillMaxSize()
            ) {
                Crossfade(
                    targetState = currentScreen,
                    animationSpec = tween(durationMillis = 160),
                    label = "tab_crossfade"
                ) { tab ->
                    when (tab) {
                        AppScreen.Home -> TransactionsTab(
                            viewModel = viewModel,
                            listState = listState,
                            isSearchActive = isSearchActive,
                            isCalendarView = isCalendarView,
                            onToggleCalendarView = { isCalendarView = it },
                            isBalanceVisible = isBalanceVisible,
                            onToggleBalanceVisible = {
                                isBalanceVisible = !isBalanceVisible
                                prefs.edit().putBoolean("balance_visible", isBalanceVisible).apply()
                            },
                            onEditExpense = { exp ->
                                expenseToEdit = exp
                                showAddExpenseSheet = true
                            },
                            onDeleteWithUndo = { exp -> deleteWithUndo(exp) },
                            onConfirmSubscription = { suggestion -> suggestionToEdit = suggestion }
                        )
                        AppScreen.Stats -> InsightsTab(
                            viewModel = viewModel,
                            onNavigateToTransactions = { currentScreen = AppScreen.Home }
                        )
                        AppScreen.Budget -> PlanTab(
                            viewModel = viewModel,
                            onOpenSubscriptions = { navigateTo(AppScreen.Subscriptions) }
                        )
                        AppScreen.Manage -> ManageTab(
                            viewModel = viewModel,
                            isDarkTheme = isDarkTheme,
                            onToggleTheme = onToggleTheme,
                            onLanguageChange = onLanguageChange,
                            onConnectGoogleDrive = {
                                val signInOptions = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                    .requestIdToken(context.getString(R.string.default_web_client_id))
                                    .requestEmail()
                                    .requestScopes(Scope(DriveScopes.DRIVE_APPDATA))
                                    .build()
                                googleSignInLauncher.launch(GoogleSignIn.getClient(context, signInOptions).signInIntent)
                            },
                            onExportCsv = { exportDialogFormat = "CSV" },
                            onExportPdf = { exportDialogFormat = "PDF" },
                            onBackupLocal = { backupLauncher.launch("Finora_Backup.json") },
                            onRestoreLocal = { restoreLauncher.launch(arrayOf("*/*")) },
                            onNavigate = { target -> navigateTo(target) }
                        )
                        else -> Unit
                    }
                }
            }
        }
    }

    if (showAddExpenseSheet) {
        androidx.compose.runtime.key(expenseToEdit?.id, scannedReceipt) {
            AddExpenseSheet(
                expenseToEdit = expenseToEdit,
                scannedReceipt = scannedReceipt,
                scannedImageUri = viewModel.currentScannedUri?.toString(),
                accountList = accountList,
                currencyRates = currencyRates,
                onScanCamera = {
                    tempCameraUri = createTempPictureUri()
                    cameraLauncher.launch(tempCameraUri!!)
                },
                onScanGallery = {
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onInferCategory = { merch, type -> viewModel.inferCategoryForMerchant(merch, type) },
                onParseNote = { text, done -> viewModel.parseNoteItems(context, text, done) },
                onCheckDuplicate = { merch, amt, ts, exId -> viewModel.hasDuplicateExpense(merch, amt, ts, exId) },
                onDeleteExpense = { target ->
                    expenseToDeleteConfirm = target
                },
                onDismiss = {
                    showAddExpenseSheet = false
                    expenseToEdit = null
                    viewModel.clearScannedReceipt()
                },
                onConfirm = { amt, merch, cat, type, ts, nt, acc, target, imgPath, curr, origAmt, claim ->
                    val newExpense = ExpenseEntity(
                        id = expenseToEdit?.id ?: 0,
                        amount = amt,
                        merchant = merch,
                        category = cat,
                        type = type,
                        timestamp = ts,
                        note = nt,
                        accountName = acc,
                        targetAccountName = target,
                        originalText = if (scannedReceipt != null) "OCR Scan" else (expenseToEdit?.originalText ?: "Manual"),
                        imagePath = imgPath,
                        currency = curr,
                        originalAmount = origAmt,
                        claimStatus = claim,
                        recordSource = when {
                            scannedReceipt != null -> "OCR"
                            expenseToEdit != null -> expenseToEdit!!.recordSource
                            else -> "MANUAL"
                        }
                    )
                    viewModel.addExpense(newExpense)
                    showAddExpenseSheet = false
                    expenseToEdit = null
                    viewModel.clearScannedReceipt()
                }
            )
        }
    }

    if (expenseToDeleteConfirm != null) {
        AlertDialog(
            onDismissRequest = { expenseToDeleteConfirm = null },
            title = { Text(stringResource(R.string.dialog_delete_title)) },
            confirmButton = {
                TextButton(onClick = {
                    val target = expenseToDeleteConfirm!!
                    expenseToDeleteConfirm = null
                    showAddExpenseSheet = false
                    expenseToEdit = null
                    deleteWithUndo(target)
                }) {
                    Text(stringResource(R.string.btn_delete), color = semantics.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { expenseToDeleteConfirm = null }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }

    if (suggestionToEdit != null) {
        var editAmount by remember { mutableStateOf(suggestionToEdit!!.expense.amount.toString()) }
        var editDate by remember { mutableStateOf(suggestionToEdit!!.predictedBillingDate.toString()) }
        AlertDialog(
            onDismissRequest = { suggestionToEdit = null },
            title = { Text(stringResource(R.string.settings_subscriptions)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(suggestionToEdit!!.expense.merchant, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = editAmount,
                        onValueChange = { editAmount = it },
                        label = { Text(stringResource(R.string.hint_amount)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editDate,
                        onValueChange = { if (it.toIntOrNull() in 1..31 || it.isEmpty()) editDate = it },
                        label = { Text(if (isZh) "每月扣款日 (1-31)" else "Billing Day (1-31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val finalAmt = editAmount.toDoubleOrNull() ?: suggestionToEdit!!.expense.amount
                    val finalDay = editDate.toIntOrNull() ?: suggestionToEdit!!.predictedBillingDate
                    viewModel.confirmSubscription(suggestionToEdit!!, finalDay, finalAmt)
                    suggestionToEdit = null
                }) { Text(stringResource(R.string.btn_save)) }
            },
            dismissButton = {
                TextButton(onClick = { suggestionToEdit = null }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }

    if (showPaywall) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissPaywall() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Stars, null, tint = semantics.champagne)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.paywall_title), fontWeight = FontWeight.SemiBold)
                }
            },
            text = { Text(stringResource(R.string.paywall_message, com.example.aiexpensetracker.utils.VipConfig.freeDailyQuota(context)), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(onClick = {
                    viewModel.dismissPaywall()
                    navigateTo(AppScreen.Premium)
                }) {
                    Text(stringResource(R.string.premium_title))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPaywall() }) {
                    Text(stringResource(R.string.paywall_btn_cancel))
                }
            }
        )
    }

    if (updateInfo != null) {
        AlertDialog(
            onDismissRequest = { if (!forceUpdate) viewModel.dismissUpdateDialog() },
            properties = androidx.compose.ui.window.DialogProperties(
                dismissOnBackPress = !forceUpdate,
                dismissOnClickOutside = !forceUpdate
            ),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CloudDownload, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.update_available), style = MaterialTheme.typography.titleLarge)
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (forceUpdate) {
                        Text(
                            text = if (isZh) "此版本已停止支持，请更新后继续使用。" else "This version is no longer supported. Please update to continue.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        text = stringResource(R.string.update_version, updateInfo!!.versionName),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = semantics.hairline)
                    Box(
                        modifier = Modifier
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Text(text = updateInfo!!.changelog, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.downloadUpdate(context, updateInfo!!.downloadUrl, updateInfo!!.versionName)
                    viewModel.dismissUpdateDialog()
                }) { Text(stringResource(R.string.update_now)) }
            },
            dismissButton = {
                if (forceUpdate) {
                    TextButton(onClick = { (context as? android.app.Activity)?.finishAffinity() }) {
                        Text(if (isZh) "退出 App" else "Exit app", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                        Text(stringResource(R.string.update_later), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        )
    }

    if (showExitDemoDialog) {
        AlertDialog(
            onDismissRequest = { showExitDemoDialog = false },
            title = { Text(if (isZh) "退出演示模式？" else "Exit Demo Mode?") },
            text = {
                Text(
                    if (isZh) "将切换回你的真实账本数据，演示数据不会写入本地库或云端。"
                    else "Switch back to your real ledger. Demo data was never saved to your database or Drive."
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.setDemoMode(false)
                    showExitDemoDialog = false
                }) { Text(if (isZh) "退出演示" else "Exit Demo") }
            },
            dismissButton = {
                TextButton(onClick = { showExitDemoDialog = false }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }

    if (exportDialogFormat != null) {
        val isPdf = exportDialogFormat == "PDF"
        var allTime by remember(exportDialogFormat) { mutableStateOf(false) }
        val nowCal = remember { java.util.Calendar.getInstance() }
        var fromYear by remember(exportDialogFormat) { mutableStateOf(nowCal.get(java.util.Calendar.YEAR)) }
        var fromMonth by remember(exportDialogFormat) { mutableStateOf(nowCal.get(java.util.Calendar.MONTH)) }
        var toYear by remember(exportDialogFormat) { mutableStateOf(nowCal.get(java.util.Calendar.YEAR)) }
        var toMonth by remember(exportDialogFormat) { mutableStateOf(nowCal.get(java.util.Calendar.MONTH)) }

        fun shiftMonth(y: Int, m: Int, delta: Int): Pair<Int, Int> {
            val c = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.YEAR, y)
                set(java.util.Calendar.MONTH, m)
                set(java.util.Calendar.DAY_OF_MONTH, 1)
                add(java.util.Calendar.MONTH, delta)
            }
            return c.get(java.util.Calendar.YEAR) to c.get(java.util.Calendar.MONTH)
        }

        fun fmtYm(y: Int, m: Int): String = String.format(Locale.US, "%04d-%02d", y, m + 1)

        AlertDialog(
            onDismissRequest = { exportDialogFormat = null },
            title = {
                Text(
                    text = if (isPdf) {
                        if (isZh) "导出月度账单 (网页)" else "Export Monthly Statement (HTML)"
                    } else {
                        if (isZh) "导出账单表格 (CSV)" else "Export Excel (CSV)"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "THIS" to (if (isZh) "本月" else "This Mo"),
                            "3M" to (if (isZh) "近3月" else "3 Mos"),
                            "YEAR" to (if (isZh) "今年" else "This Yr"),
                            "ALL" to (if (isZh) "全部" else "All")
                        ).forEach { (presetKey, label) ->
                            val selected = allTime && presetKey == "ALL"
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val cal = java.util.Calendar.getInstance()
                                        val curY = cal.get(java.util.Calendar.YEAR)
                                        val curM = cal.get(java.util.Calendar.MONTH)
                                        when (presetKey) {
                                            "ALL" -> allTime = true
                                            "THIS" -> {
                                                allTime = false
                                                fromYear = curY; fromMonth = curM
                                                toYear = curY; toMonth = curM
                                            }
                                            "3M" -> {
                                                allTime = false
                                                val (sy, sm) = shiftMonth(curY, curM, -2)
                                                fromYear = sy; fromMonth = sm
                                                toYear = curY; toMonth = curM
                                            }
                                            "YEAR" -> {
                                                allTime = false
                                                fromYear = curY; fromMonth = 0
                                                toYear = curY; toMonth = curM
                                            }
                                        }
                                    }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    if (!allTime) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (isZh) "起始月份" else "From", style = MaterialTheme.typography.bodyMedium)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        val (ny, nm) = shiftMonth(fromYear, fromMonth, -1)
                                        fromYear = ny; fromMonth = nm
                                    }) { Text("<") }
                                    Text(fmtYm(fromYear, fromMonth), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    TextButton(onClick = {
                                        val (ny, nm) = shiftMonth(fromYear, fromMonth, 1)
                                        fromYear = ny; fromMonth = nm
                                    }) { Text(">") }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (isZh) "结束月份" else "To", style = MaterialTheme.typography.bodyMedium)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        val (ny, nm) = shiftMonth(toYear, toMonth, -1)
                                        toYear = ny; toMonth = nm
                                    }) { Text("<") }
                                    Text(fmtYm(toYear, toMonth), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    TextButton(onClick = {
                                        val (ny, nm) = shiftMonth(toYear, toMonth, 1)
                                        toYear = ny; toMonth = nm
                                    }) { Text(">") }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = if (isZh) "将导出全部历史月份交易记录。" else "All recorded months will be included.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val format = exportDialogFormat
                    exportDialogFormat = null
                    if (allTime) {
                        pendingExportStartMs = null
                        pendingExportEndMs = null
                        pendingExportRangeLabel = "All Time"
                    } else {
                        val sCal = java.util.Calendar.getInstance().apply {
                            set(fromYear, fromMonth, 1, 0, 0, 0)
                            set(java.util.Calendar.MILLISECOND, 0)
                        }
                        val eCal = java.util.Calendar.getInstance().apply {
                            set(toYear, toMonth, 1, 23, 59, 59)
                            set(java.util.Calendar.MILLISECOND, 999)
                            set(java.util.Calendar.DAY_OF_MONTH, getActualMaximum(java.util.Calendar.DAY_OF_MONTH))
                        }
                        val sMs = minOf(sCal.timeInMillis, eCal.timeInMillis)
                        val eMs = maxOf(sCal.timeInMillis, eCal.timeInMillis)
                        pendingExportStartMs = sMs
                        pendingExportEndMs = eMs
                        pendingExportRangeLabel = "${fmtYm(fromYear, fromMonth)} to ${fmtYm(toYear, toMonth)}"
                    }
                    val suffix = if (allTime) "All_Time" else "${fmtYm(fromYear, fromMonth)}_to_${fmtYm(toYear, toMonth)}"
                    if (format == "PDF") {
                        exportPdfLauncher.launch("Finora_Statement_$suffix.html")
                    } else {
                        exportCsvLauncher.launch("Finora_Report_$suffix.csv")
                    }
                }) {
                    Text(if (isZh) "下一步" else "Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { exportDialogFormat = null }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }
}
