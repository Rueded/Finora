package com.example.aiexpensetracker.ui.screens.subscreens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.database.IgnoredEntity
import com.example.aiexpensetracker.donut.DonutFirebase
import com.example.aiexpensetracker.donut.DonutPaymentProcessor
import com.example.aiexpensetracker.service.NotificationListener
import com.example.aiexpensetracker.service.NotificationParserEngine
import com.example.aiexpensetracker.ui.components.FinoraCard
import com.example.aiexpensetracker.ui.components.FinoraSubScreenTopBar
import com.example.aiexpensetracker.ui.components.formatCurrency
import com.example.aiexpensetracker.ui.screens.add.AddExpenseSheet
import com.example.aiexpensetracker.ui.theme.FinoraNumericStyles
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import com.example.aiexpensetracker.utils.RedeemManager
import com.example.aiexpensetracker.utils.VipConfig
import com.example.aiexpensetracker.utils.VipPlan
import com.example.aiexpensetracker.utils.VipSync
import com.example.aiexpensetracker.utils.VipUtils
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun SubscriptionsScreen(viewModel: HomeViewModel, onBack: () -> Unit) {
    val subscriptions by viewModel.subscriptions.collectAsState(initial = emptyList())
    val totalMonthly = subscriptions.sumOf { it.amount }
    val context = LocalContext.current
    val semantics = LocalFinoraColors.current
    val isZh = Locale.getDefault().language == "zh"
    var showBlacklistDialog by remember { mutableStateOf(false) }
    var showAddSubDialog by remember { mutableStateOf(false) }
    val accounts by viewModel.accounts.collectAsState(initial = emptyList())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        FinoraSubScreenTopBar(
            title = stringResource(R.string.settings_subscriptions),
            onBack = onBack,
            actions = {
                IconButton(onClick = { showAddSubDialog = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add Subscription")
                }
                TextButton(onClick = { showBlacklistDialog = true }) {
                    Icon(Icons.Outlined.Block, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isZh) "已屏蔽" else "Ignored")
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FinoraCard(
                    containerColor = semantics.champagneContainer,
                    borderColor = semantics.champagne.copy(alpha = 0.35f),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Text(
                        text = stringResource(R.string.text_subscription_fixed).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelMedium,
                        color = semantics.champagne
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "RM ${formatCurrency(totalMonthly)}",
                        style = FinoraNumericStyles.hero,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isZh) "${subscriptions.size} 个活跃订阅" else "${subscriptions.size} active subscriptions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (subscriptions.isEmpty()) {
                item {
                    FinoraCard(contentPadding = PaddingValues(32.dp)) {
                        Text(
                            text = if (isZh) "暂无订阅记录" else "No active subscriptions yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                items(subscriptions, key = { it.id }) { sub ->
                    val today = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
                    var daysLeft = sub.billingDate - today
                    if (daysLeft < 0) daysLeft += 30
                    val daysText = when {
                        daysLeft == 0 -> if (isZh) "今天扣款" else "Due today"
                        isZh -> "${daysLeft}天后扣款"
                        else -> "Due in $daysLeft days"
                    }
                    val daysColor = if (daysLeft <= 3) semantics.expense else MaterialTheme.colorScheme.onSurfaceVariant

                    FinoraCard(contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sub.merchant, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (isZh) "${sub.accountName} · 每月 ${sub.billingDate} 日" else "${sub.accountName} · Day ${sub.billingDate}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("RM ${formatCurrency(sub.amount)}", style = FinoraNumericStyles.row)
                                Text(daysText, style = MaterialTheme.typography.labelSmall, color = daysColor)
                            }
                            IconButton(onClick = { viewModel.deleteSubscription(sub) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBlacklistDialog) {
        var blacklisted by remember { mutableStateOf(viewModel.getIgnoredMerchants(context)) }
        AlertDialog(
            onDismissRequest = { showBlacklistDialog = false },
            title = { Text(if (isZh) "已屏蔽的订阅检测" else "Ignored Subscriptions") },
            text = {
                if (blacklisted.isEmpty()) {
                    Text(if (isZh) "暂无被屏蔽的商家。" else "No merchants ignored.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn {
                        items(blacklisted) { merchant ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                Text(merchant, modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    viewModel.removeIgnoredMerchant(context, merchant)
                                    blacklisted = viewModel.getIgnoredMerchants(context)
                                }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", tint = semantics.expense)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBlacklistDialog = false }) { Text(if (isZh) "关闭" else "Close") }
            }
        )
    }

    if (showAddSubDialog) {
        var merchant by remember { mutableStateOf("") }
        var amountStr by remember { mutableStateOf("") }
        var dayStr by remember { mutableStateOf("1") }
        val defaultAccount = accounts.firstOrNull()?.name ?: "Cash"
        AlertDialog(
            onDismissRequest = { showAddSubDialog = false },
            title = { Text(if (isZh) "新增周期订阅" else "Add Subscription") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = merchant,
                        onValueChange = { merchant = it },
                        label = { Text(stringResource(R.string.label_merchant)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { if (it.all { c -> c.isDigit() || c == '.' }) amountStr = it },
                        label = { Text(stringResource(R.string.hint_amount)) },
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = dayStr,
                        onValueChange = { if (it.isEmpty() || (it.toIntOrNull() in 1..31)) dayStr = it },
                        label = { Text(if (isZh) "每月扣款日 (1-31)" else "Billing Day (1-31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountStr.toDoubleOrNull()
                    val day = dayStr.toIntOrNull() ?: 1
                    if (merchant.isNotBlank() && amt != null && amt > 0.0) {
                        viewModel.addManualSubscription(
                            merchant = merchant,
                            amount = amt,
                            category = "Entertainment",
                            billingDate = day,
                            accountName = defaultAccount
                        )
                        showAddSubDialog = false
                    }
                }) { Text(stringResource(R.string.btn_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showAddSubDialog = false }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }
}

@Composable
fun IgnoredLogsScreen(vm: HomeViewModel, onBack: () -> Unit) {
    val logs by vm.ignoredLogs.collectAsState(initial = emptyList())
    val accounts by vm.accounts.collectAsState(initial = emptyList())
    val context = LocalContext.current
    val semantics = LocalFinoraColors.current
    val isZh = Locale.getDefault().language == "zh"
    var manualRecoverTarget by remember { mutableStateOf<Pair<IgnoredEntity, ExpenseEntity>?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        FinoraSubScreenTopBar(
            title = stringResource(R.string.settings_ignored),
            onBack = onBack,
            actions = {
                if (logs.isNotEmpty()) {
                    TextButton(
                        onClick = { vm.clearIgnoredLogs() },
                        colors = ButtonDefaults.textButtonColors(contentColor = semantics.expense)
                    ) {
                        Text(stringResource(R.string.btn_delete))
                    }
                }
            }
        )

        if (logs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.VisibilityOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.no_data_search), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(logs, key = { it.id }) { log ->
                    FinoraCard(contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = log.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = log.reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.expense
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(log.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = log.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = semantics.hairline)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { vm.deleteIgnoredLog(log) }) {
                                Text(stringResource(R.string.btn_delete), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(6.dp))
                            OutlinedButton(
                                onClick = {
                                    val combined = "${log.title} ${log.text}"
                                    val amtMatch = Regex("""(?:RM|MYR|SGD|USD|\$)\s*(\d{1,6}(?:,\d{3})*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE).find(combined)
                                    val guessedAmount = amtMatch?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
                                    val acc = NotificationParserEngine.detectAccountName(log.packageName)
                                    val type = NotificationParserEngine.determineType(combined)
                                    manualRecoverTarget = log to ExpenseEntity(
                                        id = 0,
                                        amount = guessedAmount,
                                        type = type,
                                        merchant = log.title.ifBlank { acc },
                                        category = "Other",
                                        timestamp = log.timestamp,
                                        originalText = log.text,
                                        note = "",
                                        accountName = acc
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, semantics.hairline),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(if (isZh) "手动补录" else "Manual")
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { vm.recoverIgnoredLog(log, context) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("AI Recover")
                            }
                        }
                    }
                }
            }
        }
    }

    manualRecoverTarget?.let { (log, draft) ->
        val rates by vm.currencyRates.collectAsState()
        AddExpenseSheet(
            expenseToEdit = draft,
            accountList = accounts.map { it.name },
            currencyRates = rates,
            onInferCategory = { merch, type -> vm.inferCategoryForMerchant(merch, type) },
            onDismiss = { manualRecoverTarget = null },
            onConfirm = { amt, merch, cat, type, ts, nt, acc, target, imgPath, curr, origAmt, claim ->
                vm.manualRecoverIgnoredLog(
                    log,
                    ExpenseEntity(
                        amount = amt,
                        type = type,
                        merchant = merch,
                        category = cat,
                        timestamp = ts,
                        originalText = log.text,
                        note = nt,
                        accountName = acc,
                        targetAccountName = target,
                        imagePath = imgPath,
                        currency = curr,
                        originalAmount = origAmt,
                        claimStatus = claim
                    )
                )
                manualRecoverTarget = null
            }
        )
    }
    }
}

@Composable
fun LearningListScreen(vm: HomeViewModel, onBack: () -> Unit) {
    val list by vm.allLearnedHabits.collectAsState(initial = emptyList())
    val semantics = LocalFinoraColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        FinoraSubScreenTopBar(
            title = stringResource(R.string.settings_memory),
            onBack = onBack
        )

        if (list.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Psychology, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.no_data_search), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(list, key = { it.id }) { habit ->
                    FinoraCard(contentPadding = PaddingValues(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(habit.merchant, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${habit.category} · ${habit.timeSlot} · ${habit.useCount}x",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (habit.note.isNotBlank()) {
                                    Text(
                                        text = habit.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { vm.deleteLearning(habit.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = semantics.expense)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FeedbackScreen(viewModel: HomeViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val semantics = LocalFinoraColors.current
    var feedbackText by remember { mutableStateOf("") }
    var attachedImageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var isSending by remember { mutableStateOf(false) }
    val maxImages = 5

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxImages)
    ) { uris ->
        if (uris.isNotEmpty()) {
            attachedImageUris = (attachedImageUris + uris).take(maxImages)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        FinoraSubScreenTopBar(
            title = stringResource(R.string.settings_feedback),
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.feedback_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = feedbackText,
                onValueChange = { feedbackText = it },
                modifier = Modifier.fillMaxWidth().height(160.dp),
                placeholder = { Text(stringResource(R.string.feedback_placeholder)) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = semantics.hairline)
            )

            if (attachedImageUris.size < maxImages) {
                OutlinedButton(
                    onClick = { photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, semantics.hairline)
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Attach Screenshots (${attachedImageUris.size}/$maxImages)")
                }
            }

            if (attachedImageUris.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(attachedImageUris.size) { index ->
                        FinoraCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Image, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                                Text("Image ${index + 1}", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.width(6.dp))
                                IconButton(
                                    onClick = { attachedImageUris = attachedImageUris.toMutableList().apply { removeAt(index) } },
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Button(
                onClick = {
                    if (feedbackText.isBlank()) {
                        Toast.makeText(context, context.getString(R.string.feedback_empty_toast), Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    isSending = true
                    viewModel.sendFeedbackToDiscord(
                        context = context,
                        feedbackText = feedbackText,
                        imageUris = attachedImageUris,
                        onSuccess = {
                            isSending = false
                            Toast.makeText(context, context.getString(R.string.feedback_success_toast), Toast.LENGTH_LONG).show()
                            onBack()
                        },
                        onError = { errorMsg ->
                            isSending = false
                            Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                enabled = !isSending,
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isSending) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.AutoMirrored.Outlined.Send, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.feedback_send_btn), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun AboutScreen(
    viewModel: HomeViewModel? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
    val semantics = LocalFinoraColors.current
    val scope = rememberCoroutineScope()

    var clickCount by remember { mutableIntStateOf(0) }
    var showDevBackdoor by remember { mutableStateOf(false) }
    var redeemCode by remember { mutableStateOf("") }

    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "—"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        FinoraSubScreenTopBar(
            title = stringResource(R.string.settings_about),
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            FinoraCard(
                containerColor = MaterialTheme.colorScheme.surface,
                contentPadding = PaddingValues(vertical = 28.dp, horizontal = 20.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF09090B))
                            .border(1.dp, semantics.champagne.copy(alpha = 0.38f), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_finora_emblem),
                            contentDescription = "Finora",
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.about_app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.about_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "v$versionName",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                clickCount++
                                if (clickCount >= 5) {
                                    showDevBackdoor = true
                                    clickCount = 0
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            Column {
                Text(stringResource(R.string.about_design_label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text("白开水 (Bai Kai Shui)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(stringResource(R.string.about_ai_label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            HorizontalDivider(color = semantics.hairline)

            Column {
                Text(stringResource(R.string.about_privacy_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.about_privacy_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            HorizontalDivider(color = semantics.hairline)

            Column {
                Text(stringResource(R.string.about_tech_stack_label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.about_tech_stack_value), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }

            Text(
                text = "© 2026 白开水. All Rights Reserved.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }
    }

    if (showDevBackdoor) {
        AlertDialog(
            onDismissRequest = { showDevBackdoor = false; redeemCode = "" },
            title = { Text("Developer Tools") },
            text = {
                OutlinedTextField(
                    value = redeemCode,
                    onValueChange = { redeemCode = it },
                    label = { Text("Enter Redeem Code") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val code = redeemCode.trim().uppercase()
                    when (code) {
                        // VIP tooling exists only in debuggable builds — no secret code ships in release APKs.
                        "VIP_ON" -> if (VipUtils.isDebugBuild(context)) {
                            VipUtils.grantLifetime(context)
                            Toast.makeText(context, "[debug] Lifetime VIP ON", Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(context, "Invalid Code", Toast.LENGTH_SHORT).show()
                        "VIP_OFF" -> if (VipUtils.isDebugBuild(context)) {
                            VipUtils.clearAll(context)
                            Toast.makeText(context, "[debug] VIP cleared", Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(context, "Invalid Code", Toast.LENGTH_SHORT).show()
                        "RECEIVER_ON" -> {
                            val activity = context as? Activity
                            if (activity == null) {
                                Toast.makeText(context, context.getString(R.string.receiver_no_activity), Toast.LENGTH_SHORT).show()
                            } else {
                                scope.launch {
                                    try {
                                        val credentialManager = CredentialManager.create(activity)
                                        val webClientId = context.getString(R.string.default_web_client_id)
                                        val googleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                                        val request = GetCredentialRequest.Builder().addCredentialOption(googleOption).build()
                                        val response = credentialManager.getCredential(activity, request)
                                        val cred = response.credential
                                        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(cred.data)
                                            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                                            FirebaseAuth.getInstance().signInWithCredential(firebaseCredential)
                                                .addOnSuccessListener { authResult ->
                                                    prefs.edit().putBoolean("is_receiver_device", true).apply()
                                                    val label = authResult.user?.email ?: context.getString(R.string.receiver_google_account_fallback)
                                                    Toast.makeText(context, context.getString(R.string.receiver_on_success, label), Toast.LENGTH_LONG).show()
                                                }
                                                .addOnFailureListener { e ->
                                                    Toast.makeText(context, context.getString(R.string.receiver_firebase_login_failed, e.message ?: e.toString()), Toast.LENGTH_LONG).show()
                                                }
                                        } else {
                                            Toast.makeText(context, context.getString(R.string.receiver_no_credential), Toast.LENGTH_LONG).show()
                                        }
                                    } catch (e: Exception) {
                                        Toast.makeText(context, context.getString(R.string.receiver_google_signin_failed, e.message ?: e.toString()), Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        }
                        "DONUT_ON" -> {
                            val activity = context as? Activity
                            if (activity == null) {
                                Toast.makeText(context, context.getString(R.string.receiver_no_activity), Toast.LENGTH_SHORT).show()
                            } else {
                                scope.launch {
                                    try {
                                        val email = DonutFirebase.signInAdmin(activity)
                                        prefs.edit()
                                            .putBoolean(NotificationListener.KEY_DONUT_MODE, true)
                                            .putBoolean("show_event_modules", true)
                                            .apply()
                                        Toast.makeText(context, "Donutties mode ON ($email)", Toast.LENGTH_LONG).show()
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Donutties sign-in failed: ${e.message ?: e}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        }
                        "DONUT_OFF" -> {
                            DonutFirebase.signOut(context)
                            prefs.edit()
                                .putBoolean(NotificationListener.KEY_DONUT_MODE, false)
                                .putBoolean("show_event_modules", false)
                                .apply()
                            Toast.makeText(context, "Donutties mode OFF", Toast.LENGTH_SHORT).show()
                        }
                        "LABS_ON" -> {
                            prefs.edit().putBoolean("show_event_modules", true).apply()
                            Toast.makeText(context, "Event modules visible", Toast.LENGTH_SHORT).show()
                        }
                        "LABS_OFF" -> {
                            prefs.edit().putBoolean("show_event_modules", false).apply()
                            Toast.makeText(context, "Event modules hidden", Toast.LENGTH_SHORT).show()
                        }
                        "DONUT_STATUS" -> {
                            val on = prefs.getBoolean(NotificationListener.KEY_DONUT_MODE, false)
                            val signedIn = DonutFirebase.isSignedIn(context)
                            val last = prefs.getString(DonutPaymentProcessor.PREF_LAST_STATUS, "-")
                            Toast.makeText(context, "Donutties: mode=${if (on) "ON" else "OFF"}, signedIn=$signedIn\nLast: $last", Toast.LENGTH_LONG).show()
                        }
                        "DEMO_ON", "DEMO" -> {
                            viewModel?.setDemoMode(true)
                            Toast.makeText(context, "Demo Mode ON (Real data untouched)", Toast.LENGTH_LONG).show()
                        }
                        "DEMO_OFF" -> {
                            viewModel?.setDemoMode(false)
                            Toast.makeText(context, "Demo Mode OFF", Toast.LENGTH_SHORT).show()
                        }
                        "RECEIVER_OFF" -> {
                            FirebaseAuth.getInstance().signOut()
                            prefs.edit().putBoolean("is_receiver_device", false).apply()
                            Toast.makeText(context, context.getString(R.string.receiver_off_success), Toast.LENGTH_SHORT).show()
                        }
                        else -> Toast.makeText(context, "Invalid Code", Toast.LENGTH_SHORT).show()
                    }
                    showDevBackdoor = false
                    redeemCode = ""
                }) { Text("Unlock / Execute") }
            },
            dismissButton = {
                TextButton(onClick = { showDevBackdoor = false; redeemCode = "" }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumScreen(viewModel: HomeViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val semantics = LocalFinoraColors.current
    val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)

    if (prefs.getBoolean("is_vip", false)) {
        prefs.edit().putBoolean("is_lifetime_vip", true).remove("is_vip").apply()
    }

    var isLifetimeVip by remember { mutableStateOf(VipUtils.isLifetimeVip(context)) }
    var vipExpiryTime by remember { mutableStateOf(VipUtils.getVipExpiryTime(context)) }
    val currentTime = System.currentTimeMillis()
    val isVip = isLifetimeVip || currentTime < vipExpiryTime

    // Plans, prices and the free quota come from Firebase app_config/vip (cached; built-in defaults when offline).
    var cfg by remember { mutableStateOf(VipConfig.current(context)) }
    LaunchedEffect(Unit) { VipConfig.refresh(context) { cfg = VipConfig.current(context) } }
    val plans = cfg.plans

    var selectedPlan by remember { mutableIntStateOf(plans.indexOfFirst { it.bestValue }.coerceAtLeast(0)) }
    val plan = plans.getOrNull(selectedPlan) ?: plans.first()

    var showRedeemDialog by remember { mutableStateOf(false) }
    var redeemCode by remember { mutableStateOf("") }
    var redeemBusy by remember { mutableStateOf(false) }

    var showPaymentSheet by remember { mutableStateOf(false) }
    var senderName by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    // Per-purchase order (unique reference + amount); the receiver device matches the payment to it.
    var order by remember { mutableStateOf<VipSync.Order?>(null) }
    var orderLoading by remember { mutableStateOf(false) }
    var orderError by remember { mutableStateOf(false) }
    var baselineLifetime by remember { mutableStateOf(false) }
    var baselineExpiry by remember { mutableStateOf(0L) }

    var accountUid by remember { mutableStateOf(VipSync.currentUid()) }
    var googleEmail by remember { mutableStateOf(VipSync.linkedEmail()) }

    // Live entitlement listener: a verified payment / redeem shows up here within seconds.
    DisposableEffect(accountUid) {
        val uid = accountUid
        val stop = if (uid != null) VipSync.listen(context, uid) {
            isLifetimeVip = VipUtils.isLifetimeVip(context)
            vipExpiryTime = VipUtils.getVipExpiryTime(context)
            val upgraded = (isLifetimeVip && !baselineLifetime) || vipExpiryTime > baselineExpiry
            if (order != null && showPaymentSheet && upgraded) {
                showPaymentSheet = false
                order = null
                Toast.makeText(context, context.getString(R.string.toast_payment_success), Toast.LENGTH_LONG).show()
            }
        } else null
        onDispose { stop?.invoke() }
    }

    val features = listOf(
        R.string.premium_feat_1,
        R.string.premium_feat_2,
        R.string.premium_feat_3,
        R.string.premium_feat_4,
        R.string.premium_feat_5
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        FinoraSubScreenTopBar(
            title = stringResource(R.string.settings_premium),
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isVip) {
                item {
                    val formattedDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(vipExpiryTime))
                    val expiryDateStr = if (isLifetimeVip) stringResource(R.string.premium_lifetime_access)
                    else stringResource(R.string.premium_expires_on, formattedDate)
                    FinoraCard(
                        containerColor = semantics.champagneContainer,
                        borderColor = semantics.champagne.copy(alpha = 0.5f),
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WorkspacePremium, null, tint = semantics.champagne, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(stringResource(R.string.premium_vip), style = MaterialTheme.typography.titleMedium, color = semantics.champagne, fontWeight = FontWeight.SemiBold)
                                Text(expiryDateStr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else {
                item {
                    FinoraCard(
                        containerColor = semantics.champagneContainer,
                        borderColor = semantics.champagne.copy(alpha = 0.35f),
                        contentPadding = PaddingValues(20.dp)
                    ) {
                        Icon(Icons.Outlined.WorkspacePremium, null, tint = semantics.champagne, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.premium_title1), style = MaterialTheme.typography.headlineSmall, color = semantics.champagne, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.premium_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item {
                FinoraCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        features.forEach { resId ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.CheckCircle, null, tint = semantics.income, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(resId), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    stringResource(R.string.premium_free_vs_vip, cfg.freeDailyQuota),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            cfg.promoText?.let { promo ->
                item {
                    FinoraCard(
                        containerColor = semantics.champagneContainer,
                        borderColor = semantics.champagne.copy(alpha = 0.5f),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Text(promo, style = MaterialTheme.typography.bodyMedium, color = semantics.champagne, fontWeight = FontWeight.Medium)
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    plans.forEachIndexed { index, p ->
                        PricingTierCard(
                            title = planTitle(p),
                            price = p.priceLabel,
                            subtitle = planSubtitle(p),
                            isSelected = selectedPlan == index,
                            isBestValue = p.bestValue,
                            onClick = { selectedPlan = index; order = null }
                        )
                    }
                }
            }

            // VIP account: binding to Google makes the entitlement follow the user to a new phone / reinstall.
            item {
                FinoraCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.premium_account_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (googleEmail != null) {
                            Text(stringResource(R.string.premium_account_linked, googleEmail ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text(stringResource(R.string.premium_account_not_linked), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = {
                                val activity = context as? Activity
                                if (activity == null) {
                                    Toast.makeText(context, context.getString(R.string.receiver_no_activity), Toast.LENGTH_SHORT).show()
                                } else {
                                    VipSync.signInWithGoogle(activity, scope) { email, error ->
                                        if (email != null) {
                                            googleEmail = email
                                            accountUid = VipSync.currentUid()
                                            VipSync.refresh(context) {
                                                isLifetimeVip = VipUtils.isLifetimeVip(context)
                                                vipExpiryTime = VipUtils.getVipExpiryTime(context)
                                            }
                                            Toast.makeText(context, context.getString(R.string.premium_account_ok, email), Toast.LENGTH_LONG).show()
                                        } else {
                                            Toast.makeText(context, context.getString(R.string.premium_account_failed, error ?: ""), Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            }) { Text(stringResource(R.string.premium_account_btn)) }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = semantics.hairline)
        Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
            val priceStr = plan.priceLabel
            val btnText = if (isVip && !plan.isLifetime) stringResource(R.string.premium_btn_renew, priceStr)
            else stringResource(R.string.premium_btn_pay, priceStr)

            Button(
                onClick = { showPaymentSheet = true },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = semantics.champagne,
                    contentColor = Color(0xFF141008)
                ),
                shape = RoundedCornerShape(14.dp),
                enabled = !isLifetimeVip || !plan.isLifetime
            ) {
                Text(
                    text = if (isLifetimeVip && plan.isLifetime) stringResource(R.string.premium_btn_owned) else btnText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            TextButton(onClick = { showRedeemDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.premium_btn_redeem), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showPaymentSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPaymentSheet = false; order = null; orderError = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.premium_duitnow_title), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = senderName,
                    onValueChange = { senderName = it.uppercase(); if (order != null) order = null },
                    label = { Text(stringResource(R.string.premium_sender_name_label)) },
                    placeholder = { Text(stringResource(R.string.premium_sender_name_hint)) },
                    supportingText = {
                        Text(stringResource(R.string.premium_sender_name_warning), color = semantics.expense, fontSize = 11.sp)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(16.dp))
                val nameReady = senderName.trim().length >= 3
                val currentOrder = order

                if (currentOrder == null) {
                    Button(
                        enabled = nameReady && !orderLoading,
                        onClick = {
                            orderLoading = true; orderError = false
                            baselineLifetime = VipUtils.isLifetimeVip(context)
                            baselineExpiry = VipUtils.getVipExpiryTime(context)
                            VipSync.createOrder(plan, senderName) { created ->
                                orderLoading = false
                                if (created == null) {
                                    orderError = true
                                } else {
                                    order = created
                                    accountUid = VipSync.currentUid()   // starts the live entitlement listener
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = semantics.champagne, contentColor = Color(0xFF141008)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (orderLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text(stringResource(R.string.premium_order_continue), fontWeight = FontWeight.SemiBold)
                    }
                    if (!nameReady) {
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.premium_name_too_short), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (orderError) {
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.premium_order_failed), color = semantics.expense, textAlign = TextAlign.Center, fontSize = 12.sp)
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.premium_pay_exact), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(currentOrder.amountLabel, style = MaterialTheme.typography.headlineMedium, color = semantics.champagne, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.premium_order_ref, currentOrder.id), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Image(painter = painterResource(id = R.drawable.duitnow_qr), contentDescription = "QR", modifier = Modifier.size(200.dp).clip(RoundedCornerShape(12.dp)))
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.premium_exact_amount_warning), color = semantics.expense, fontSize = 12.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.premium_order_hint), fontSize = 11.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.premium_waiting_payment), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = {
                    val subject = context.getString(R.string.premium_support_email_subject, senderName.ifBlank { "Unknown" })
                    val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                    val amountText = order?.amountLabel ?: plan.priceLabel
                    val body = context.getString(R.string.premium_support_email_body, senderName.ifBlank { "N/A" }, amountText, timeStr) +
                        (order?.let { "\nOrder: ${it.id}" } ?: "")
                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("mailto:")
                        putExtra(Intent.EXTRA_EMAIL, arrayOf("rightstar.eshop@gmail.com"))
                        putExtra(Intent.EXTRA_SUBJECT, subject)
                        putExtra(Intent.EXTRA_TEXT, body)
                    }
                    try { context.startActivity(intent) } catch (_: Exception) {
                        Toast.makeText(context, "No email app found. Contact rightstar.eshop@gmail.com", Toast.LENGTH_LONG).show()
                    }
                }) {
                    Text(stringResource(R.string.premium_support_btn), color = MaterialTheme.colorScheme.onSurfaceVariant, textDecoration = TextDecoration.Underline)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showRedeemDialog) {
        AlertDialog(
            onDismissRequest = { showRedeemDialog = false },
            title = { Text(stringResource(R.string.premium_redeem_title)) },
            text = {
                OutlinedTextField(
                    value = redeemCode,
                    onValueChange = { redeemCode = it },
                    label = { Text(stringResource(R.string.premium_redeem_hint)) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(enabled = !redeemBusy, onClick = {
                    redeemBusy = true
                    RedeemManager.redeem(context, redeemCode) { result ->
                        redeemBusy = false
                        when (result) {
                            is RedeemManager.Result.Lifetime -> {
                                isLifetimeVip = true
                                Toast.makeText(context, context.getString(R.string.toast_lifetime_activated), Toast.LENGTH_LONG).show()
                                showRedeemDialog = false; redeemCode = ""
                            }
                            is RedeemManager.Result.Days -> {
                                vipExpiryTime = VipUtils.getVipExpiryTime(context)
                                Toast.makeText(context, context.getString(R.string.redeem_activated_days, result.days), Toast.LENGTH_LONG).show()
                                showRedeemDialog = false; redeemCode = ""
                            }
                            RedeemManager.Result.AlreadyUsed ->
                                Toast.makeText(context, context.getString(R.string.code_used), Toast.LENGTH_SHORT).show()
                            RedeemManager.Result.Invalid ->
                                Toast.makeText(context, context.getString(R.string.toast_invalid_code), Toast.LENGTH_SHORT).show()
                            RedeemManager.Result.Unavailable ->
                                Toast.makeText(context, context.getString(R.string.redeem_unavailable), Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text(stringResource(R.string.premium_redeem_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showRedeemDialog = false }) { Text(stringResource(R.string.premium_redeem_cancel)) }
            }
        )
    }
}

@Composable
private fun planTitle(plan: VipPlan): String = when (plan.id) {
    "monthly" -> stringResource(R.string.premium_plan_monthly)
    "yearly" -> stringResource(R.string.premium_plan_yearly)
    "lifetime" -> stringResource(R.string.premium_plan_lifetime)
    else -> plan.title ?: plan.id
}

@Composable
private fun planSubtitle(plan: VipPlan): String = when {
    plan.id == "monthly" -> stringResource(R.string.premium_plan_monthly_sub)
    plan.id == "yearly" -> stringResource(R.string.premium_plan_yearly_sub)
    plan.id == "lifetime" -> stringResource(R.string.premium_plan_lifetime_sub)
    plan.isLifetime -> stringResource(R.string.premium_plan_lifetime_sub)
    else -> stringResource(R.string.premium_plan_days_sub, plan.days)
}

@Composable
private fun PricingTierCard(
    title: String,
    price: String,
    subtitle: String,
    isSelected: Boolean,
    isBestValue: Boolean = false,
    onClick: () -> Unit
) {
    val semantics = LocalFinoraColors.current
    FinoraCard(
        containerColor = if (isSelected) semantics.champagneContainer else MaterialTheme.colorScheme.surface,
        borderColor = if (isSelected) semantics.champagne else semantics.hairline,
        onClick = onClick,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (isBestValue) {
                        Spacer(Modifier.width(8.dp))
                        Surface(shape = CircleShape, color = semantics.champagne) {
                            Text(
                                text = stringResource(R.string.premium_badge_best_value),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF141008),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = price,
                style = FinoraNumericStyles.cardLarge,
                color = if (isSelected) semantics.champagne else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
