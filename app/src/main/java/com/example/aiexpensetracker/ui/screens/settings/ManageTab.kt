package com.example.aiexpensetracker.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.network.RealtimeSyncState
import com.example.aiexpensetracker.service.NotificationListener
import com.example.aiexpensetracker.service.SubscriptionReminderReceiver
import com.example.aiexpensetracker.ui.AppScreen
import com.example.aiexpensetracker.ui.components.FinoraCard
import com.example.aiexpensetracker.ui.components.FinoraSectionHeader
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import com.example.aiexpensetracker.utils.VipUtils
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import com.google.android.gms.auth.api.signin.GoogleSignIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ManageTab(
    viewModel: HomeViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onConnectGoogleDrive: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit = {},
    onBackupLocal: () -> Unit,
    onRestoreLocal: () -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val semantics = LocalFinoraColors.current
    val prefs = remember { context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE) }

    val currentLocale = androidx.core.os.LocaleListCompat.getAdjustedDefault()[0]
    val isEnglish = currentLocale?.language == "en"
    val isZh = currentLocale?.language == "zh"

    var currentPersona by remember { mutableStateOf(viewModel.getAiPersona(context)) }
    var appLockEnabled by remember { mutableStateOf(prefs.getBoolean("app_lock_enabled", true)) }
    var privacyScreenEnabled by remember { mutableStateOf(prefs.getBoolean("privacy_screen_enabled", false)) }
    var billReminderEnabled by remember { mutableStateOf(prefs.getBoolean("bill_reminder_enabled", true)) }
    val googleAccount = remember(viewModel.driveServiceHelper) { GoogleSignIn.getLastSignedInAccount(context) }
    val isCloudSyncing by viewModel.isCloudSyncing.collectAsState()
    val lastCloudSyncAt by viewModel.lastCloudSyncAt.collectAsState()
    val realtimeSyncState by viewModel.realtimeSyncState.collectAsState()
    var orphanedCacheStats by remember { mutableStateOf(0 to 0L) }
    LaunchedEffect(Unit) {
        orphanedCacheStats = viewModel.getOrphanedReceiptsStats(context)
    }

    var showPersonaDialog by remember { mutableStateOf(false) }
    var showAiEngineDialog by remember { mutableStateOf(false) }

    var savedApiKey by remember { mutableStateOf(prefs.getString("custom_api_key", "") ?: "") }
    var savedModelName by remember { mutableStateOf(prefs.getString("custom_model_name", "") ?: "") }
    var isListenerGranted by remember {
        mutableStateOf(NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName))
    }
    var showEventModules by remember {
        mutableStateOf(
            prefs.getBoolean("show_event_modules", false) ||
                prefs.getBoolean(NotificationListener.KEY_DONUT_MODE, false)
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isListenerGranted = NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)
                showEventModules = prefs.getBoolean("show_event_modules", false) ||
                    prefs.getBoolean(NotificationListener.KEY_DONUT_MODE, false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isVip = VipUtils.isUserVip(context)
    val maxFreeQuota = com.example.aiexpensetracker.utils.VipConfig.freeDailyQuota(context)
    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val lastUsageDate = prefs.getString("last_ai_usage_date", "")
    val currentUsage = if (todayStr == lastUsageDate) prefs.getInt("daily_ai_usage", 0) else 0
    val remainingQuota = maxOf(0, maxFreeQuota - currentUsage)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // VIP Membership Card (Restrained Champagne Titanium)
        item {
            FinoraCard(
                containerColor = semantics.champagneContainer,
                borderColor = semantics.champagne.copy(alpha = 0.4f),
                onClick = { onNavigate(AppScreen.Premium) },
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(semantics.champagne.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.WorkspacePremium, null, tint = semantics.champagne, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isVip) stringResource(R.string.vip_activated) else stringResource(R.string.premium_title1),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = semantics.champagne
                        )
                        Text(
                            text = if (isVip) stringResource(R.string.vip_unlimited)
                            else stringResource(R.string.vip_remaining_quota, remainingQuota, maxFreeQuota),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = semantics.champagne)
                }
            }
        }

        // AI & Intelligence
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FinoraSectionHeader(title = if (isZh) "AI 与智能助手" else "AI & Intelligence")
                FinoraCard(contentPadding = PaddingValues(0.dp)) {
                    val personaLabel = when (currentPersona) {
                        "STRICT" -> stringResource(R.string.persona_toxic)
                        "GENTLE" -> stringResource(R.string.persona_gentle)
                        else -> stringResource(R.string.persona_neutral)
                    }
                    SettingsNavRow(
                        icon = Icons.Outlined.AutoAwesome,
                        title = stringResource(R.string.settings_persona),
                        subtitle = personaLabel,
                        onClick = { showPersonaDialog = true }
                    )
                    HorizontalDivider(color = semantics.hairline)
                    val engineSummary = buildString {
                        append(savedModelName.ifBlank { "gemini-3.5-flash-lite" })
                        append(" · ")
                        append(
                            if (savedApiKey.isNotBlank()) (if (isZh) "自定义 Key 已启用" else "Custom Key Active")
                            else (if (isZh) "默认通道" else "Default Key")
                        )
                    }
                    SettingsNavRow(
                        icon = Icons.Outlined.Tune,
                        title = stringResource(R.string.settings_ai_config_title),
                        subtitle = engineSummary,
                        onClick = { showAiEngineDialog = true }
                    )
                    HorizontalDivider(color = semantics.hairline)
                    SettingsNavRow(
                        icon = Icons.Outlined.Psychology,
                        title = stringResource(R.string.settings_memory),
                        subtitle = if (isZh) "自动学习的商户与分类规则" else "Learned merchant & category rules",
                        onClick = { onNavigate(AppScreen.Learning) }
                    )
                    HorizontalDivider(color = semantics.hairline)
                    SettingsNavRow(
                        icon = Icons.Outlined.VisibilityOff,
                        title = stringResource(R.string.settings_ignored),
                        subtitle = if (isZh) "查看或手动恢复被过滤的通知" else "Review or recover filtered notifications",
                        onClick = { onNavigate(AppScreen.Logs) }
                    )
                }
            }
        }

        // Tracking & Automation
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FinoraSectionHeader(title = if (isZh) "自动记账与规则" else "Tracking & Automation")
                FinoraCard(contentPadding = PaddingValues(0.dp)) {
                    SettingsNavRow(
                        icon = Icons.Outlined.CheckCircle,
                        title = stringResource(R.string.whitelist_menu_title),
                        subtitle = stringResource(R.string.whitelist_menu_subtitle),
                        onClick = { onNavigate(AppScreen.Whitelist) }
                    )
                    HorizontalDivider(color = semantics.hairline)
                    SettingsNavRow(
                        icon = Icons.Outlined.Repeat,
                        title = stringResource(R.string.settings_subscriptions),
                        subtitle = if (isZh) "管理每月固定订阅与扣款日期" else "Manage recurring subscriptions & billing days",
                        onClick = { onNavigate(AppScreen.Subscriptions) }
                    )
                    HorizontalDivider(color = semantics.hairline)
                    SettingsNavRow(
                        icon = Icons.Outlined.Notifications,
                        title = stringResource(R.string.settings_fix),
                        subtitle = if (isListenerGranted) {
                            if (isZh) "通知读取权限已授权" else "Notification listener permission active"
                        } else {
                            if (isZh) "未授权，点击前往系统开启" else "Permission needed · Tap to enable"
                        },
                        subtitleColor = if (isListenerGranted) semantics.income else semantics.warning,
                        onClick = {
                            try {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            } catch (_: Exception) {}
                        }
                    )
                    if (showEventModules) {
                        HorizontalDivider(color = semantics.hairline)
                        SettingsNavRow(
                            icon = Icons.Outlined.Storefront,
                            title = "Donutties",
                            subtitle = "Order payment matching & tracking",
                            onClick = { onNavigate(AppScreen.Donut) }
                        )
                    }
                }
            }
        }

        // Preferences & Security
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FinoraSectionHeader(title = stringResource(R.string.general))
                FinoraCard(contentPadding = PaddingValues(0.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.settings_dark_mode), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(checked = isDarkTheme, onCheckedChange = onToggleTheme)
                    }
                    HorizontalDivider(color = semantics.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isZh) "生物识别应用锁" else "Biometric App Lock", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = if (isZh) "打开 Finora 时验证指纹或设备锁" else "Require device authentication on launch",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = appLockEnabled,
                            onCheckedChange = { enabled ->
                                appLockEnabled = enabled
                                prefs.edit().putBoolean("app_lock_enabled", enabled).apply()
                            }
                        )
                    }
                    HorizontalDivider(color = semantics.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isZh) "隐私防窥屏" else "Privacy Screen Shield", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = if (isZh) "隐藏多任务后台缩略图并阻止截屏录屏" else "Blur app switcher preview & block screenshots",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = privacyScreenEnabled,
                            onCheckedChange = { enabled ->
                                privacyScreenEnabled = enabled
                                prefs.edit().putBoolean("privacy_screen_enabled", enabled).apply()
                            }
                        )
                    }
                    HorizontalDivider(color = semantics.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isZh) "订阅扣款本地提醒" else "Upcoming Bill Reminders", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = if (isZh) "每日检查今日/明日即将自动扣款的订阅并推送" else "Daily check for subscriptions due today or tomorrow",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = billReminderEnabled,
                            onCheckedChange = { enabled ->
                                billReminderEnabled = enabled
                                prefs.edit().putBoolean(SubscriptionReminderReceiver.KEY_BILL_REMINDER_ENABLED, enabled).apply()
                                if (enabled) {
                                    SubscriptionReminderReceiver.scheduleDailyReminder(context)
                                } else {
                                    SubscriptionReminderReceiver.cancelDailyReminder(context)
                                }
                            }
                        )
                    }
                    HorizontalDivider(color = semantics.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf("zh" to "中文", "en" to "EN").forEach { (code, label) ->
                                val selected = (code == "en" && isEnglish) || (code == "zh" && !isEnglish)
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { if (!selected) onLanguageChange(code) }
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Cloud & Data
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FinoraSectionHeader(title = stringResource(R.string.cloud_title))
                FinoraCard(contentPadding = PaddingValues(16.dp)) {
                    val isRealtimeActive = realtimeSyncState == RealtimeSyncState.ACTIVE
                    if (viewModel.driveServiceHelper == null && !isRealtimeActive) {
                        OutlinedButton(
                            onClick = onConnectGoogleDrive,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, semantics.hairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.AccountCircle, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.cloud_connect_btn))
                        }
                    } else {
                        val syncStatusLabel = remember(lastCloudSyncAt, isCloudSyncing, realtimeSyncState, isZh) {
                            when {
                                isCloudSyncing -> if (isZh) "正在双向同步..." else "Syncing across devices..."
                                realtimeSyncState == RealtimeSyncState.ACTIVE -> {
                                    val timeSuffix = if (lastCloudSyncAt > 0L) {
                                        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                                        if (isZh) " · 最近 ${fmt.format(Date(lastCloudSyncAt))}" else " · ${fmt.format(Date(lastCloudSyncAt))}"
                                    } else ""
                                    if (isZh) "⚡ 毫秒级实时推送已开启$timeSuffix" else "⚡ Real-time WebSocket sync active$timeSuffix"
                                }
                                realtimeSyncState == RealtimeSyncState.RULES_NEEDED -> {
                                    if (isZh) "☁️ Drive 自动同步中（在 Firebase Console 更新 rules 可解锁 <1s 实时推送）"
                                    else "☁️ Drive auto-sync active (update Firebase rules for <1s live push)"
                                }
                                lastCloudSyncAt > 0L -> {
                                    val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                                    if (isZh) "最近同步 ${fmt.format(Date(lastCloudSyncAt))} · 后台与前台自动同步"
                                    else "Last synced ${fmt.format(Date(lastCloudSyncAt))} · Auto-syncs continuously"
                                }
                                else -> if (isZh) "已启用自动双向同步" else "Auto bidirectional sync enabled"
                            }
                        }
                        val statusColor = when (realtimeSyncState) {
                            RealtimeSyncState.ACTIVE -> semantics.income
                            RealtimeSyncState.RULES_NEEDED -> semantics.champagne
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isCloudSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Outlined.CloudDone, null, tint = semantics.income, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(stringResource(R.string.cloud_connected_msg), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    (googleAccount?.email ?: com.example.aiexpensetracker.utils.VipSync.linkedEmail())?.let { email ->
                                        Text(email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        syncStatusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { viewModel.syncCloudNow(context) },
                            enabled = !isCloudSyncing,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Sync, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isZh) "立即双向同步" else "Sync Now")
                        }
                        if (viewModel.driveServiceHelper == null) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onConnectGoogleDrive,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, semantics.hairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.AccountCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isZh) "授权 Drive（同步收据原图）" else "Link Drive for Receipt Photos")
                            }
                        } else {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.performCloudBackup(context, showToast = true) },
                                    enabled = !isCloudSyncing,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, semantics.hairline),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.ArrowUpward, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.cloud_backup_short))
                                }
                                OutlinedButton(
                                    onClick = { viewModel.performCloudRestore(context) },
                                    enabled = !isCloudSyncing,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, semantics.hairline),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.ArrowDownward, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.cloud_restore_short))
                                }
                            }
                        }
                    }
                }

                FinoraCard(contentPadding = PaddingValues(0.dp)) {
                    SettingsNavRow(
                        icon = Icons.Outlined.Share,
                        title = stringResource(R.string.settings_export),
                        subtitle = if (isZh) "支持选择月份区间，含汇总与分类明细" else "Custom month range with summary & ledger",
                        onClick = onExportCsv
                    )
                    HorizontalDivider(color = semantics.hairline)
                    SettingsNavRow(
                        icon = Icons.Outlined.Description,
                        title = if (isZh) "导出月度账单（网页，可分享）" else "Export Monthly Statement (HTML)",
                        subtitle = if (isZh) "按月份查看，饼图 + 点击查看每笔明细，浏览器直接打开" else "Per-month pie chart; tap any category or bill for details",
                        onClick = onExportPdf
                    )
                    HorizontalDivider(color = semantics.hairline)
                    SettingsNavRow(
                        icon = Icons.Outlined.Save,
                        title = stringResource(R.string.settings_backup),
                        onClick = onBackupLocal
                    )
                    HorizontalDivider(color = semantics.hairline)
                    SettingsNavRow(
                        icon = Icons.Outlined.FolderOpen,
                        title = if (isZh) "从本地文件恢复数据" else "Restore from Local File",
                        onClick = onRestoreLocal
                    )
                    HorizontalDivider(color = semantics.hairline)
                    var showRestorePoints by remember { mutableStateOf(false) }
                    var restorePointToApply by remember { mutableStateOf<com.example.aiexpensetracker.utils.RestorePoints.Point?>(null) }
                    SettingsNavRow(
                        icon = Icons.Outlined.Save,
                        title = if (isZh) "找回误删账单（恢复点）" else "Recover Deleted Bills (Restore Points)",
                        subtitle = if (isZh) "每次删除前自动保存本机副本，可找回几分钟前的账单" else "A copy is saved on this phone before every delete",
                        onClick = { showRestorePoints = true }
                    )
                    if (showRestorePoints) {
                        val points = remember { viewModel.listRestorePoints(context) }
                        val fmt = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }
                        AlertDialog(
                            onDismissRequest = { showRestorePoints = false },
                            title = { Text(if (isZh) "选择恢复点" else "Choose a restore point") },
                            text = {
                                if (points.isEmpty()) {
                                    Text(if (isZh) "还没有恢复点。删除账单或同步后会自动生成。" else "No restore points yet. They are created automatically.")
                                } else {
                                    androidx.compose.foundation.layout.Column(
                                        modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
                                    ) {
                                        points.forEach { pt ->
                                            TextButton(
                                                onClick = { restorePointToApply = pt; showRestorePoints = false },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    fmt.format(java.util.Date(pt.createdAt)) +
                                                        if (isZh) "  ·  ${pt.billCount} 笔账单" else "  ·  ${pt.billCount} bills"
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { showRestorePoints = false }) { Text(stringResource(R.string.btn_cancel)) }
                            }
                        )
                    }
                    restorePointToApply?.let { pt ->
                        AlertDialog(
                            onDismissRequest = { restorePointToApply = null },
                            title = { Text(if (isZh) "找回缺少的账单？" else "Recover missing bills?") },
                            text = {
                                Text(
                                    if (isZh) "只会把当时存在、现在不见了的账单加回来，不会删除或修改现有账单。"
                                    else "Only bills that existed then and are missing now are added back. Nothing existing is changed or removed."
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    restorePointToApply = null
                                    viewModel.restoreFromRestorePoint(context, pt)
                                }) { Text(if (isZh) "找回" else "Recover") }
                            },
                            dismissButton = {
                                TextButton(onClick = { restorePointToApply = null }) { Text(stringResource(R.string.btn_cancel)) }
                            }
                        )
                    }
                    HorizontalDivider(color = semantics.hairline)
                    val (orphanedCount, orphanedBytes) = orphanedCacheStats
                    val orphanedMb = String.format(Locale.US, "%.2f", orphanedBytes / (1024.0 * 1024.0))
                    SettingsNavRow(
                        icon = Icons.Outlined.CleaningServices,
                        title = if (isZh) "清理无效收据缓存" else "Clean Orphaned Receipt Cache",
                        subtitle = if (orphanedCount == 0) {
                            if (isZh) "空间已清洁 · 0 个残留附件" else "Clean · No orphaned attachments"
                        } else {
                            if (isZh) "发现 $orphanedCount 个未关联收据 · 可释放 $orphanedMb MB" else "$orphanedCount unlinked receipts · $orphanedMb MB reclaimable"
                        },
                        onClick = {
                            viewModel.cleanupOrphanedReceipts(context) { _, _ ->
                                orphanedCacheStats = 0 to 0L
                            }
                        }
                    )
                }
            }
        }

        // Support & About
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FinoraSectionHeader(title = "Finora")
                FinoraCard(contentPadding = PaddingValues(0.dp)) {
                    SettingsNavRow(
                        icon = Icons.Outlined.BugReport,
                        title = stringResource(R.string.settings_feedback),
                        onClick = { onNavigate(AppScreen.Feedback) }
                    )
                    HorizontalDivider(color = semantics.hairline)
                    SettingsNavRow(
                        icon = Icons.Outlined.SystemUpdate,
                        title = stringResource(R.string.update),
                        onClick = { viewModel.checkForUpdates(context, showToastIfLatest = true) }
                    )
                    HorizontalDivider(color = semantics.hairline)
                    SettingsNavRow(
                        icon = Icons.Outlined.Info,
                        title = stringResource(R.string.settings_about),
                        onClick = { onNavigate(AppScreen.About) }
                    )
                }
            }
        }
    }

    if (showPersonaDialog) {
        val options = listOf(
            Triple(
                "NEUTRAL",
                stringResource(R.string.persona_neutral),
                if (isZh) "专业客观、简洁精炼的个人财务分析师" else "Clear, objective, data-backed financial analyst"
            ),
            Triple(
                "GENTLE",
                stringResource(R.string.persona_gentle),
                if (isZh) "温和鼓励，循序渐进给出实用建议" else "Warm, encouraging coach with realistic tips"
            ),
            Triple(
                "STRICT",
                stringResource(R.string.persona_toxic),
                if (isZh) "直接犀利，一眼点破超支与漏洞" else "Candid, disciplined CFO style that flags overspending"
            )
        )
        AlertDialog(
            onDismissRequest = { showPersonaDialog = false },
            title = { Text(stringResource(R.string.settings_persona)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (key, title, desc) ->
                        val isSel = currentPersona == key
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else semantics.hairline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    currentPersona = key
                                    viewModel.setAiPersona(context, key)
                                    showPersonaDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (isSel) {
                                    Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPersonaDialog = false }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }

    if (showAiEngineDialog) {
        var keyDraft by remember(showAiEngineDialog) { mutableStateOf(savedApiKey) }
        var modelDraft by remember(showAiEngineDialog) { mutableStateOf(savedModelName) }
        var isKeyVisible by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAiEngineDialog = false },
            title = { Text(stringResource(R.string.settings_ai_config_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.settings_ai_leave_blank),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        label = { Text(stringResource(R.string.settings_custom_api_key)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = semantics.hairline),
                        visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                                Icon(
                                    imageVector = if (isKeyVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                    contentDescription = if (isKeyVisible) stringResource(R.string.desc_hide_key) else stringResource(R.string.desc_show_key)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = modelDraft,
                        onValueChange = { modelDraft = it },
                        label = { Text(stringResource(R.string.settings_custom_model)) },
                        placeholder = { Text(stringResource(R.string.settings_custom_model_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = semantics.hairline),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("gemini-3.5-flash-lite", "gemini-2.5-flash-lite").forEach { preset ->
                            val selected = modelDraft.trim() == preset
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else semantics.hairline),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { modelDraft = preset }
                            ) {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanKey = keyDraft.trim()
                    val cleanModel = modelDraft.trim()
                    prefs.edit()
                        .putString("custom_api_key", cleanKey)
                        .putString("custom_model_name", cleanModel)
                        .apply()
                    savedApiKey = cleanKey
                    savedModelName = cleanModel
                    Toast.makeText(context, context.getString(R.string.toast_ai_config_saved), Toast.LENGTH_SHORT).show()
                    focusManager.clearFocus()
                    showAiEngineDialog = false
                }) {
                    Text(stringResource(R.string.btn_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiEngineDialog = false }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = subtitleColor)
            }
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
