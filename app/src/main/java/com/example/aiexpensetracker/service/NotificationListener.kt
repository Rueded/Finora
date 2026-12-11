package com.example.aiexpensetracker.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.aiexpensetracker.MainActivity
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.database.AccountEntity
import com.example.aiexpensetracker.database.AppDatabase
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.database.IgnoredEntity
import com.example.aiexpensetracker.database.PendingNotificationEntity
import com.example.aiexpensetracker.network.AiProcessor
import com.example.aiexpensetracker.network.TransactionResult
import com.example.aiexpensetracker.service.NotificationParserEngine.FilterStatus
import com.example.aiexpensetracker.utils.CurrencyConverter
import com.example.aiexpensetracker.utils.MonitoredAppsUtils
import com.example.aiexpensetracker.utils.VipUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

class NotificationListener : NotificationListenerService() {

    companion object {
        private const val TAG = "AiListener"
        const val ACTION_STOP_SERVICE = "com.example.aiexpensetracker.STOP_SERVICE"
        const val ACTION_RESUME_SERVICE = "com.example.aiexpensetracker.RESUME_SERVICE"
        private const val PREFS_NAME = "ai_tracker_prefs"
        private const val KEY_TRACKING_ENABLED = "tracking_enabled"
        const val KEY_DONUT_MODE = "donut_mode"
        const val KEY_IS_RECEIVER_DEVICE = "is_receiver_device"

        private const val MATCH_WINDOW_MS = 2 * 60 * 1000L
        private const val NOTIFICATION_ID = 1001
        private const val AI_CALL_TIMEOUT_MS = 12_000L

        private val dbMutex = Mutex()
        private val quotaMutex = Mutex()

        fun applyTrackingToggle(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_TRACKING_ENABLED, enabled).apply()
            val action = if (enabled) ACTION_RESUME_SERVICE else ACTION_STOP_SERVICE
            context.sendBroadcast(Intent(action).apply { setPackage(context.packageName) })
            if (enabled) {
                try {
                    requestRebind(android.content.ComponentName(context, NotificationListener::class.java))
                } catch (_: Exception) {}
                try {
                    ContextCompat.startForegroundService(
                        context,
                        Intent(context, NotificationListener::class.java).setAction(ACTION_RESUME_SERVICE)
                    )
                } catch (_: Exception) {}
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dedupTracker = NotificationParserEngine.DedupTracker()

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_STOP_SERVICE -> {
                    context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        ?.edit()?.putBoolean(KEY_TRACKING_ENABLED, false)?.apply()
                    showToast(getString(R.string.service_paused_desc))
                    updateNotification(isPaused = true)
                }
                ACTION_RESUME_SERVICE -> {
                    context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        ?.edit()?.putBoolean(KEY_TRACKING_ENABLED, true)?.apply()
                    updateNotification(isPaused = false)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        when (intent?.action) {
            ACTION_STOP_SERVICE -> prefs.edit().putBoolean(KEY_TRACKING_ENABLED, false).apply()
            ACTION_RESUME_SERVICE -> prefs.edit().putBoolean(KEY_TRACKING_ENABLED, true).apply()
        }
        val isEnabled = prefs.getBoolean(KEY_TRACKING_ENABLED, true)
        updateNotification(isPaused = !isEnabled)
        return Service.START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val restartServiceIntent = Intent(applicationContext, NotificationListener::class.java).also {
            it.setPackage(packageName)
        }
        val restartServicePendingIntent = PendingIntent.getService(
            applicationContext, 1, restartServiceIntent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmService = applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmService.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 1000, restartServicePendingIntent)
        super.onTaskRemoved(rootIntent)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        showToast(getString(R.string.service_started_toast))
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        updateNotification(isPaused = !prefs.getBoolean(KEY_TRACKING_ENABLED, true))
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(ACTION_STOP_SERVICE)
            addAction(ACTION_RESUME_SERVICE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.registerReceiver(this, stateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(stateReceiver, filter)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(stateReceiver) } catch (_: Exception) {}
        serviceScope.cancel()
    }

    private fun updateNotification(isPaused: Boolean) {
        val channelId = "expense_service_v5"
        val channelName = getString(R.string.service_channel_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val stopIntent = Intent(ACTION_STOP_SERVICE).apply { setPackage(packageName) }
        val stopPendingIntent = PendingIntent.getBroadcast(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)
        val resumeIntent = Intent(ACTION_RESUME_SERVICE).apply { setPackage(packageName) }
        val resumePendingIntent = PendingIntent.getBroadcast(this, 1, resumeIntent, PendingIntent.FLAG_IMMUTABLE)
        val contentText = if (isPaused) getString(R.string.service_paused_desc) else getString(R.string.service_listening)

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.service_title))
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_notif_finora)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .apply {
                if (isPaused) {
                    addAction(android.R.drawable.ic_media_play, getString(R.string.service_btn_resume), resumePendingIntent)
                } else {
                    addAction(android.R.drawable.ic_media_pause, getString(R.string.service_btn_pause), stopPendingIntent)
                }
            }
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Cannot start foreground service: ${e.message}")
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_TRACKING_ENABLED, true)) return
        if (sbn == null) return

        val packageName = sbn.packageName
        val monitoredPackages = MonitoredAppsUtils.getMonitoredPackages(applicationContext)
        if (!monitoredPackages.contains(packageName)) return

        // Skip Android group-summary wrapper notifications (child notifications carry the real payload)
        if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
            Log.d(TAG, "Skipping group summary notification from $packageName")
            return
        }

        val extras = sbn.notification.extras
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: ""

        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString() }

        val text = NotificationParserEngine.selectBestBody(
            extraText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            extraBigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            extraSummaryText = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString(),
            extraSubText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            textLines = textLines,
            tickerText = sbn.notification.tickerText?.toString()
        )

        if (rawTitle.isBlank() && text.isBlank()) return

        val detectedAccount = NotificationParserEngine.detectAccountName(packageName)
        val title = rawTitle.ifBlank { detectedAccount }
        val normalizedContent = "$title $text".uppercase().replace("\\s+".toRegex(), "")
        val currentPostTime = sbn.postTime
        val currentTime = System.currentTimeMillis()

        if (dedupTracker.shouldDrop(packageName, sbn.key, normalizedContent, currentPostTime)) {
            Log.d(TAG, "Deduped notification from $packageName")
            return
        }

        // Donutties mode interception
        var donutHandled = false
        if (prefs.getBoolean(KEY_DONUT_MODE, false)) {
            val donutEvent = com.example.aiexpensetracker.donut.DonutSettings.parse(applicationContext, title, text)
            if (donutEvent != null) {
                donutHandled = true
                serviceScope.launch {
                    com.example.aiexpensetracker.donut.DonutPaymentProcessor.handle(applicationContext, title, text, currentTime)
                }
                return
            }
        }

        // VIP Receiver Device mode
        val isReceiverDevice = prefs.getBoolean(KEY_IS_RECEIVER_DEVICE, false)
        if (isReceiverDevice && !donutHandled) {
            val amountRegex = Regex("RM\\s*(\\d+(\\.\\d{1,2})?)")
            val amountMatch = amountRegex.find(normalizedContent)
            val earnedAmount = amountMatch?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
            val isVipPrice = com.example.aiexpensetracker.utils.VipOrderMatcher.looksLikeVipAmount(applicationContext, earnedAmount)
            val isIncoming = normalizedContent.containsAny("RECEIVED", "TOYOU", "CREDITED", "FROM", "收款", "入账", "收到")
            val isOutgoing = normalizedContent.containsAny("YOU'VETRANSFERRED", "PAID", "SPENT", "PAYMENTTO", "付款", "转出", "支付")

            if (isVipPrice && isIncoming && !isOutgoing) {
                // Match against pending orders and grant the entitlement server-side (raw notification text is never uploaded).
                com.example.aiexpensetracker.utils.VipOrderMatcher.handleIncomingPayment(applicationContext, normalizedContent, earnedAmount)

                serviceScope.launch {
                    try {
                        val db = AppDatabase.getDatabase(applicationContext)
                        val vipIncome = ExpenseEntity(
                            amount = earnedAmount,
                            type = "INCOME",
                            merchant = "VIP Subscription",
                            category = getString(R.string.category_business_income),
                            timestamp = currentTime,
                            originalText = "Auto-detected VIP Payment: $normalizedContent",
                            note = getString(R.string.note_auto_vip_income),
                            accountName = detectedAccount
                        )
                        dbMutex.withLock { db.expenseDao().insert(vipIncome) }
                    } catch (e: Exception) {
                        Log.e("AutoDelivery", "VIP income insert failed", e)
                    }
                }
                return
            }
        }

        // Pre-filter evaluation
        val verdict = NotificationParserEngine.evaluate(title, text)
        when (verdict.status) {
            FilterStatus.SENSITIVE_OTP -> {
                Log.d(TAG, "Filtered OTP/login alert from $packageName")
                return
            }
            FilterStatus.DROP_NO_CURRENCY,
            FilterStatus.DROP_FAILED_TX,
            FilterStatus.DROP_PROMO -> {
                Log.d(TAG, "Ignored ($packageName): ${verdict.reason}")
                saveIgnoredLog(packageName, title, text, verdict.reason)
                return
            }
            FilterStatus.EXACT_MATCH -> {
                val exact = verdict.exactMatch!!
                Log.d(TAG, "Fast-path exact match: ${exact.currency} ${exact.amount} -> ${exact.merchant} (${exact.type})")
                serviceScope.launch {
                    persistConfirmedTransaction(
                        amount = exact.amount,
                        currency = exact.currency,
                        merchant = exact.merchant,
                        aiCategory = exact.categoryHint,
                        type = exact.type,
                        originalText = text,
                        detectedAccount = detectedAccount,
                        timestamp = currentTime,
                        recordSource = "REGEX"
                    )
                }
                return
            }
            FilterStatus.SEND_TO_AI -> {
                // Proceed to AI extraction below
            }
        }

        serviceScope.launch {
            try {
                val db = AppDatabase.getDatabase(applicationContext)
                val knownMerchants = db.merchantLearningDao().getAllLearnings().firstOrNull()
                    ?.map { it.merchant }
                    ?.distinct()
                    .orEmpty()

                val fullText = "App: $packageName ($detectedAccount). Title: $title. Message: $text"
                val aiConfig = getAiConfigAndCheckQuota(applicationContext)

                if (!aiConfig.isAllowed) {
                    val guessed = localRegexAmount(title, text)
                    queuePendingNotification(
                        packageName = packageName,
                        accountName = detectedAccount,
                        title = title,
                        text = text,
                        timestamp = currentTime,
                        guessedAmount = guessed,
                        guessedType = NotificationParserEngine.determineType("$title $text"),
                        reason = "Daily AI quota reached"
                    )
                    sendQuotaExceededNotification()
                    return@launch
                }

                val result = retryAiExtraction(fullText, aiConfig, knownMerchants, maxRetries = 2)

                if (result != null && !result.valid) {
                    saveIgnoredLog(packageName, title, text, "AI identified as non-transaction")
                    return@launch
                }

                val aiAmount = result?.amount ?: 0.0
                if (result != null && aiAmount > 0.0) {
                    persistConfirmedTransaction(
                        amount = aiAmount,
                        currency = result.currency,
                        merchant = result.merchant ?: "Unknown",
                        aiCategory = result.category ?: NotificationParserEngine.inferLocalCategory(result.merchant ?: "", text, result.type ?: "EXPENSE"),
                        type = result.type ?: NotificationParserEngine.determineType("$title $text"),
                        originalText = text,
                        detectedAccount = detectedAccount,
                        timestamp = currentTime,
                        recordSource = "AI"
                    )
                } else {
                    // AI failed (network/timeout/bad response): queue for Smart Inbox retry/confirm instead of losing or writing "Unknown"
                    val guessed = localRegexAmount(title, text)
                    queuePendingNotification(
                        packageName = packageName,
                        accountName = detectedAccount,
                        title = title,
                        text = text,
                        timestamp = currentTime,
                        guessedAmount = guessed,
                        guessedType = NotificationParserEngine.determineType("$title $text"),
                        reason = "AI unavailable (offline or timeout)"
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing notification: ${e.message}", e)
            }
        }
    }

    private suspend fun persistConfirmedTransaction(
        amount: Double,
        currency: String = "MYR",
        merchant: String,
        aiCategory: String,
        type: String,
        originalText: String,
        detectedAccount: String,
        timestamp: Long,
        recordSource: String = "AI"
    ) {
        val normCurrency = CurrencyConverter.normalizeCurrency(currency)
        val rates = CurrencyConverter.getCachedRates(applicationContext)
        val myrAmount = if (normCurrency != "MYR") CurrencyConverter.convertToMyr(amount, normCurrency, rates) else amount
        val origAmount = if (normCurrency != "MYR") amount else null

        dbMutex.withLock {
            val db = AppDatabase.getDatabase(applicationContext)
            val learningDao = db.merchantLearningDao()
            val expenseDao = db.expenseDao()
            val accountDao = db.accountDao()

            if (accountDao.exists(detectedAccount) == 0) {
                accountDao.insert(AccountEntity(name = detectedAccount))
            }

            val timeSlot = getTimeSlot(timestamp)
            val cleanMerchant = NotificationParserEngine.cleanMerchantName(merchant).ifBlank { "Unknown" }
            val memory = if (cleanMerchant != "Unknown") learningDao.getLearning(cleanMerchant, timeSlot) else null

            val finalCategory = memory?.category ?: aiCategory.ifBlank { "Other" }
            var currentNote = memory?.note ?: ""
            var currentType = type
            var currentTarget: String? = null

            val startTime = timestamp - MATCH_WINDOW_MS
            val endTime = timestamp + MATCH_WINDOW_MS

            var isMerged = false
            var transferId = 0

            if (currentType == "INCOME") {
                val match = expenseDao.findMatchingTransaction(myrAmount, "EXPENSE", startTime, endTime)
                if (match != null && match.accountName != detectedAccount) {
                    expenseDao.convertToTransfer(match.id, detectedAccount)
                    expenseDao.getById(match.id)?.let { updated ->
                        com.example.aiexpensetracker.utils.CloudSyncCoordinator.notifyExpenseSaved(applicationContext, updated)
                    }
                    isMerged = true
                    transferId = match.id
                }
            } else if (currentType == "EXPENSE") {
                val match = expenseDao.findMatchingTransaction(myrAmount, "INCOME", startTime, endTime)
                if (match != null &&
                    match.merchant != "VIP Subscription" &&
                    match.accountName != detectedAccount
                ) {
                    expenseDao.delete(match)
                    com.example.aiexpensetracker.utils.CloudSyncCoordinator.notifyExpensesDeleted(applicationContext, listOf(match))
                    currentType = "TRANSFER"
                    currentTarget = match.accountName
                    if (currentNote.isBlank()) currentNote = getString(R.string.note_auto_merged_transfer)
                }
            }

            if (isMerged) {
                val msg = getString(R.string.notif_saved_title, "Transfer RM ${String.format("%.2f", myrAmount)}")
                showToast(msg)
                sendInputRequiredNotification(transferId, myrAmount, "Transfer", getString(R.string.note_auto_merged))
            } else {
                val newRecord = ExpenseEntity(
                    amount = myrAmount,
                    type = currentType,
                    merchant = cleanMerchant,
                    category = if (currentType == "TRANSFER") "Transfer" else finalCategory,
                    timestamp = timestamp,
                    originalText = originalText,
                    note = currentNote,
                    accountName = detectedAccount,
                    targetAccountName = currentTarget,
                    currency = normCurrency,
                    originalAmount = origAmount,
                    recordSource = recordSource
                )
                val id = expenseDao.insert(newRecord)
                com.example.aiexpensetracker.utils.CloudSyncCoordinator.notifyExpenseSaved(
                    applicationContext,
                    newRecord.copy(id = id.toInt())
                )
                val displayAmt = if (normCurrency != "MYR") "$normCurrency ${String.format("%.2f", amount)} (≈ RM ${String.format("%.2f", myrAmount)})" else "RM ${String.format("%.2f", myrAmount)}"
                val savedMsg = getString(R.string.notif_saved_title, displayAmt)
                showToast(savedMsg)
                sendInputRequiredNotification(id.toInt(), newRecord.amount, newRecord.merchant, currentNote)
            }
        }
    }

    private suspend fun queuePendingNotification(
        packageName: String,
        accountName: String,
        title: String,
        text: String,
        timestamp: Long,
        guessedAmount: Double?,
        guessedType: String,
        reason: String
    ) {
        try {
            val db = AppDatabase.getDatabase(applicationContext)
            db.pendingNotificationDao().insert(
                PendingNotificationEntity(
                    packageName = packageName,
                    accountName = accountName,
                    title = title,
                    text = text,
                    timestamp = timestamp,
                    guessedAmount = guessedAmount,
                    guessedType = guessedType,
                    failureReason = reason
                )
            )
            if (guessedAmount != null && guessedAmount > 0) {
                showToast(getString(R.string.toast_pending_review, String.format("%.2f", guessedAmount)))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to queue pending notification: ${e.message}")
        }
    }

    private suspend fun retryAiExtraction(
        fullText: String,
        aiConfig: AiConfig,
        knownMerchants: List<String>,
        maxRetries: Int = 2
    ): TransactionResult? {
        repeat(maxRetries) { attempt ->
            try {
                val result = withTimeoutOrNull(AI_CALL_TIMEOUT_MS) {
                    AiProcessor.analyze(fullText, aiConfig.customKey, aiConfig.customModel, knownMerchants)
                }
                if (result != null) return result
                if (attempt < maxRetries - 1) delay(1200L)
            } catch (e: Exception) {
                Log.e(TAG, "AI attempt ${attempt + 1} threw: ${e.message}")
                if (attempt < maxRetries - 1) delay(1200L)
            }
        }
        return null
    }

    private fun localRegexAmount(title: String, text: String): Double? {
        val combined = "$title $text"
        val amountRegex = Regex("""(?:RM|MYR|SGD|USD|S\$|US\$|\$)\s*(\d{1,6}(?:,\d{3})*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
        val amountStr = amountRegex.find(combined)?.groupValues?.get(1)?.replace(",", "") ?: return null
        return amountStr.toDoubleOrNull()?.takeIf { it > 0 }
    }

    private fun String.containsAny(vararg keywords: String) = keywords.any { this.contains(it, ignoreCase = true) }

    private fun saveIgnoredLog(pkg: String, title: String, text: String, reason: String) {
        serviceScope.launch {
            try {
                val db = AppDatabase.getDatabase(applicationContext)
                db.ignoredDao().insert(IgnoredEntity(packageName = pkg, title = title, text = text, reason = reason))
                db.ignoredDao().trimToLatest(150)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save ignored log: ${e.message}")
            }
        }
    }

    private fun getTimeSlot(timestamp: Long): String {
        val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
        return when (calendar.get(Calendar.HOUR_OF_DAY)) {
            in 5..10 -> "breakfast"
            in 11..14 -> "lunch"
            in 17..21 -> "dinner"
            in 22..23, in 0..4 -> "supper"
            else -> "other"
        }
    }

    private fun sendInputRequiredNotification(expenseId: Int, amount: Double, merchant: String, autoNote: String) {
        val channelId = "expense_input_channel"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, getString(R.string.notif_channel_transaction_name), NotificationManager.IMPORTANCE_DEFAULT)
            manager.createNotificationChannel(channel)
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("EDIT_EXPENSE_ID", expenseId)
        }
        val pendingIntent = PendingIntent.getActivity(
            this, expenseId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isAutoMatched = autoNote.isNotBlank() && merchant != "Unknown"
        val titleText = getString(R.string.notif_saved_title, "RM ${String.format("%.2f", amount)}")
        val contentText = if (isAutoMatched) "$merchant · $autoNote" else "$merchant · ${getString(R.string.notif_tap_to_confirm)}"

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notif_finora)
            .setContentTitle(titleText)
            .setContentText(contentText)
            .setPriority(if (isAutoMatched) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(expenseId, notification)
    }

    private fun showToast(msg: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    data class AiConfig(val isAllowed: Boolean, val customKey: String?, val customModel: String?)

    private suspend fun getAiConfigAndCheckQuota(context: Context): AiConfig = quotaMutex.withLock {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isVip = VipUtils.isUserVip(context)
        val customKey = prefs.getString("custom_api_key", "") ?: ""
        val customModel = prefs.getString("custom_model_name", "") ?: ""

        if (isVip || (customKey.isNotBlank() && customModel.isNotBlank())) {
            return@withLock AiConfig(true, customKey.takeIf { it.isNotBlank() }, customModel.takeIf { it.isNotBlank() })
        }

        val today = AiProcessor.getNetworkDate()
        val lastDate = prefs.getString("last_ai_usage_date", "")
        var usage = prefs.getInt("daily_ai_usage", 0)

        if (today != lastDate) {
            usage = 0
            prefs.edit().putString("last_ai_usage_date", today).apply()
        }

        return@withLock if (usage >= com.example.aiexpensetracker.utils.VipConfig.freeDailyQuota(applicationContext)) {
            AiConfig(false, null, null)
        } else {
            prefs.edit().putInt("daily_ai_usage", usage + 1).apply()
            AiConfig(true, null, null)
        }
    }

    private fun sendQuotaExceededNotification() {
        val channelId = "expense_input_channel"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 999, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notif_finora)
            .setContentTitle(getString(R.string.notif_quota_title))
            .setContentText(getString(R.string.notif_quota_desc))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(999, notification)
    }
}
