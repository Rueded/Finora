package com.example.aiexpensetracker.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.app.DownloadManager
import android.os.Environment
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.database.AccountEntity
import com.example.aiexpensetracker.database.AnalysisReportEntity
import com.example.aiexpensetracker.database.AppDatabase
import com.example.aiexpensetracker.database.ChatDao
import com.example.aiexpensetracker.database.ChatMessageEntity
import com.example.aiexpensetracker.database.ExpenseEntity
// 🟢 1. 必须导入这个，否则 'IgnoredEntity' 报红
import com.example.aiexpensetracker.database.IgnoredEntity
import com.example.aiexpensetracker.database.MerchantLearningEntity
import com.example.aiexpensetracker.database.PendingNotificationEntity
import com.example.aiexpensetracker.database.SubscriptionEntity
import com.example.aiexpensetracker.network.AiProcessor
import com.example.aiexpensetracker.network.NoteItemsResult
import com.example.aiexpensetracker.service.NotificationParserEngine
import com.example.aiexpensetracker.widget.FinoraWidgetProvider
import com.example.aiexpensetracker.utils.CloudSyncCoordinator
import com.example.aiexpensetracker.utils.CurrencyConverter
import com.example.aiexpensetracker.utils.DemoDataProvider
import com.example.aiexpensetracker.utils.EncryptionHelper
import com.example.aiexpensetracker.utils.ImageUtils
import com.example.aiexpensetracker.utils.ReportExporter
import com.example.aiexpensetracker.utils.RestorePoints
import com.example.aiexpensetracker.utils.ZipUtils
import com.example.aiexpensetracker.utils.VipConfig
import com.example.aiexpensetracker.utils.VipSync
import com.example.aiexpensetracker.utils.VipUtils
import com.example.aiexpensetracker.network.RealtimeSyncManager
import com.example.aiexpensetracker.network.RealtimeSyncState
import com.example.aiexpensetracker.network.ReceiptAnalysis
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.example.aiexpensetracker.network.DriveServiceHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.Collections

data class CategoryStat(val category: String, val totalAmount: Double, val percentage: Float)
data class MerchantStat(val merchant: String, val totalAmount: Double, val count: Int)
data class DailySpend(val day: Int, val totalAmount: Double)
data class AccountBalance(val name: String, val balance: Double)
data class SubscriptionSuggestion(
    val expense: ExpenseEntity,
    val predictedBillingDate: Int
)
data class MonthlyTrend(
    val monthLabel: String, // 例如 "Jan", "Feb"
    val totalAmount: Float
)

data class NetCashflowMonth(
    val monthLabel: String,
    val income: Double,
    val expense: Double,
    val net: Double
)

data class BreakdownItem(
    val name: String,
    val price: String,
    val isChecked: Boolean = true,
    val qty: Int = 1
)

data class AppUpdateInfo(
    val versionCode: Int = 0,
    val versionName: String = "",
    val changelog: String = "",
    val downloadUrl: String = "",
    /** Installed builds older than this are locked out until updated (0 = no forced update). */
    val minVersionCode: Int = 0,
    /** When true, [versionCode] itself is mandatory. */
    val force: Boolean = false
)

const val TYPE_ADJUST = "ADJUST"

/** Volatile chat store used by Demo Mode so demo conversations never reach the real chat history. */
class InMemoryChatDao : ChatDao {
    private val state = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
    private var nextId = 1
    override fun getAllMessages(): Flow<List<ChatMessageEntity>> = state
    override suspend fun insert(message: ChatMessageEntity): Long {
        val id = if (message.id != 0) message.id else nextId++
        state.update { cur -> cur.filterNot { it.id == id } + message.copy(id = id) }
        return id.toLong()
    }
    override suspend fun clearAll() { state.value = emptyList() }
    override suspend fun trimToLatest(keepCount: Int) { state.update { it.takeLast(keepCount) } }
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    private val expenseDao = database.expenseDao()
    private val learningDao = database.merchantLearningDao()
    private val accountDao = database.accountDao()
    private val subscriptionDao = database.subscriptionDao()
    private val ignoredDao = database.ignoredDao()
    private val analysisDao = database.analysisReportDao()
    private val pendingDao = database.pendingNotificationDao()

    private val _isDemoMode = MutableStateFlow(
        application.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            .getBoolean("demo_mode_enabled", false)
    )
    val isDemoMode = _isDemoMode.asStateFlow()

    private val _demoExpenses = MutableStateFlow<List<ExpenseEntity>?>(
        if (_isDemoMode.value) DemoDataProvider.getDemoExpenses() else null
    )

    // Demo sandbox: accounts / subscriptions / pending items live in memory so every action
    // (calibrate, dismiss, add, delete) works in Demo Mode without ever touching the real database.
    private val _demoAccounts = MutableStateFlow<List<AccountEntity>?>(
        if (_isDemoMode.value) DemoDataProvider.getDemoAccounts() else null
    )
    private val _demoSubscriptions = MutableStateFlow<List<SubscriptionEntity>?>(
        if (_isDemoMode.value) DemoDataProvider.getDemoSubscriptions() else null
    )
    private val _demoPending = MutableStateFlow<List<PendingNotificationEntity>?>(
        if (_isDemoMode.value) DemoDataProvider.getDemoPending() else null
    )
    val demoChatDao: ChatDao = InMemoryChatDao()

    fun setDemoMode(enabled: Boolean) {
        getApplication<Application>().getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("demo_mode_enabled", enabled).apply()
        _demoExpenses.value = if (enabled) DemoDataProvider.getDemoExpenses() else null
        _demoAccounts.value = if (enabled) DemoDataProvider.getDemoAccounts() else null
        _demoSubscriptions.value = if (enabled) DemoDataProvider.getDemoSubscriptions() else null
        _demoPending.value = if (enabled) DemoDataProvider.getDemoPending() else null
        if (enabled) viewModelScope.launch { demoChatDao.clearAll() }
        _monthlyReport.value = null
        _isDemoMode.value = enabled
        refreshBudgets()
        startListeningToReport()
        FinoraWidgetProvider.requestUpdate(getApplication())
    }

    private val realExpensesFlow = expenseDao.getAllExpenses()
    private val realAccountsFlow = accountDao.getAllAccounts()
    private val realSubscriptionsFlow = subscriptionDao.getAllSubscriptions()
    private val realPendingFlow = pendingDao.getAllPending()

    // Bills the user just deleted: hidden at once, but only really deleted after the undo window closes.
    private val _pendingDeleteIds = MutableStateFlow<Set<Int>>(emptySet())

    private val _rawExpenses = combine(realExpensesFlow, _isDemoMode, _demoExpenses, _pendingDeleteIds) { real, demo, demoList, pending ->
        val base = if (demo) demoList ?: DemoDataProvider.getDemoExpenses() else real
        if (pending.isEmpty()) base else base.filterNot { it.id in pending }
    }
    /** The ledger the UI is currently looking at (demo sandbox or the real database). */
    val ledgerExpenses: Flow<List<ExpenseEntity>> get() = _rawExpenses
    private val _accounts = combine(realAccountsFlow, _isDemoMode, _demoAccounts) { real, demo, demoList ->
        if (demo) demoList ?: DemoDataProvider.getDemoAccounts() else real
    }
    val accounts = _accounts
    val subscriptions = combine(realSubscriptionsFlow, _isDemoMode, _demoSubscriptions) { real, demo, demoList ->
        if (demo) demoList ?: DemoDataProvider.getDemoSubscriptions() else real
    }
    val ignoredLogs = ignoredDao.getRecentLogs()
    val allLearnedHabits = learningDao.getAllLearnings()
    val pendingNotifications = combine(realPendingFlow, _isDemoMode, _demoPending) { real, demo, demoList ->
        if (demo) demoList ?: DemoDataProvider.getDemoPending() else real
    }

    private val _currentMonth = MutableStateFlow(System.currentTimeMillis())
    val currentMonth: StateFlow<Long> = _currentMonth

    private val _statsType = MutableStateFlow("EXPENSE")
    val statsType = _statsType.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _editRequest = MutableStateFlow<Int?>(null)
    val editRequest = _editRequest.asStateFlow()

    private val _widgetAction = MutableStateFlow<String?>(null)
    val widgetAction = _widgetAction.asStateFlow()

    fun triggerWidgetAction(action: String) { _widgetAction.value = action }
    fun clearWidgetAction() { _widgetAction.value = null }

    private val backupMutex = Mutex()
    private var autoBackupJob: Job? = null
    private val checkedSubExpenseIds = mutableSetOf<Int>()

    private val _isCloudSyncing = MutableStateFlow(false)
    val isCloudSyncing = _isCloudSyncing.asStateFlow()

    val realtimeSyncState: StateFlow<RealtimeSyncState> = RealtimeSyncManager.state

    private val _lastCloudSyncAt = MutableStateFlow(
        application.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            .getLong("last_cloud_sync_ms", 0L)
    )
    val lastCloudSyncAt = _lastCloudSyncAt.asStateFlow()

    private fun markCloudSynced(context: Context) {
        val now = System.currentTimeMillis()
        _lastCloudSyncAt.value = now
        context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            .edit()
            .putLong("last_cloud_sync_ms", now)
            .apply()
    }

    private fun getTombstones(context: Context): MutableMap<String, Long> {
        val raw = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            .getString("deleted_tx_tombstones_json", null)
        return parseTombstoneMap(raw)
    }

    private fun saveTombstones(context: Context, map: Map<String, Long>) {
        context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("deleted_tx_tombstones_json", serializeTombstoneMap(map))
            .apply()
    }

    private fun recordDeletedTombstones(context: Context, expenses: List<ExpenseEntity>) {
        if (expenses.isEmpty()) return
        val now = System.currentTimeMillis()
        val map = getTombstones(context)
        expenses.forEach { map[expenseSignature(it.timestamp, it.amount, it.merchant)] = now }
        saveTombstones(context, map)
    }

    private fun removeDeletedTombstone(context: Context, expense: ExpenseEntity) {
        val sig = expenseSignature(expense.timestamp, expense.amount, expense.merchant)
        val map = getTombstones(context)
        if (map.remove(sig) != null) {
            saveTombstones(context, map)
            markRestored(context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE), sig)
        }
    }

    private val _currencyRates = MutableStateFlow(CurrencyConverter.getCachedRates(application))
    val currencyRates = _currencyRates.asStateFlow()

    val pendingClaimsCount = _rawExpenses.map { list -> list.count { it.claimStatus == 1 } }
    val pendingClaimsTotal = _rawExpenses.map { list -> list.filter { it.claimStatus == 1 }.sumOf { it.amount } }

    private val _monthlyBudget = MutableStateFlow(0.0)
    val monthlyBudget = _monthlyBudget.asStateFlow()

    private val _categoryBudgets = MutableStateFlow<Map<String, Double>>(emptyMap())
    val categoryBudgets = _categoryBudgets.asStateFlow()

    // 🟢 1. 新增：用于在流水页面按分类或账户筛选的变量
    private val _categoryFilter = MutableStateFlow<String?>(null)
    val categoryFilter = _categoryFilter.asStateFlow()

    private val _accountFilter = MutableStateFlow<String?>(null)
    val accountFilter = _accountFilter.asStateFlow()

    fun setCategoryFilter(category: String?) {
        _categoryFilter.value = category
    }

    fun setAccountFilter(account: String?) {
        _accountFilter.value = account
    }

    private val _subscriptionSuggestions = MutableStateFlow<List<SubscriptionSuggestion>>(emptyList())

    val subscriptionSuggestions: StateFlow<List<SubscriptionSuggestion>> = _subscriptionSuggestions

    // 🟢 1. 新增：存放云糯的智能预测
    private val _smartPrediction = MutableStateFlow<ExpenseEntity?>(null)
    val smartPrediction: StateFlow<ExpenseEntity?> = _smartPrediction.asStateFlow()

    // 🟢 AI 报告状态
    private val _monthlyReport = MutableStateFlow<AnalysisReportEntity?>(null)
    val monthlyReport = _monthlyReport.asStateFlow()

    private var reportListeningJob: Job? = null

    private val _isGeneratingReport = MutableStateFlow(false)
    val isGeneratingReport = _isGeneratingReport.asStateFlow()

    private val _monthlyTrend = MutableStateFlow<List<MonthlyTrend>>(emptyList())
    val monthlyTrend: StateFlow<List<MonthlyTrend>> = _monthlyTrend

    val netCashflowTrend: Flow<List<NetCashflowMonth>> = _rawExpenses.map { list ->
        computeNetCashflowTrend(list, System.currentTimeMillis())
    }

    var driveServiceHelper: DriveServiceHelper? = null

    var scannedExpense by mutableStateOf<ExpenseEntity?>(null)
        private set

    fun clearScannedExpense() { scannedExpense = null }

    private val _scannedReceipt = MutableStateFlow<ReceiptAnalysis?>(null)
    val scannedReceipt: StateFlow<ReceiptAnalysis?> = _scannedReceipt

    // 🟢 新增 2: 临时保存当前扫描图片的 URI
    var currentScannedUri: Uri? = null

    // 🟢 控制付费墙弹窗的变量
    private val _showPaywall = MutableStateFlow(false)
    val showPaywall = _showPaywall.asStateFlow()

    // 🟢 存储更新信息的 State
    private val _updateInfo = kotlinx.coroutines.flow.MutableStateFlow<AppUpdateInfo?>(null)
    val updateInfo: kotlinx.coroutines.flow.StateFlow<AppUpdateInfo?> = _updateInfo

    private val _forceUpdate = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** True while this build is below the server's minimum version: the UI must block everything but update/exit. */
    val forceUpdate: kotlinx.coroutines.flow.StateFlow<Boolean> = _forceUpdate

    // 关闭更新弹窗（强制更新时不可关闭）
    fun dismissUpdateDialog() {
        if (_forceUpdate.value) return
        _updateInfo.value = null
    }

    private fun currentVersionCode(context: android.content.Context): Int {
        val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) pInfo.longVersionCode.toInt()
        else @Suppress("DEPRECATION") pInfo.versionCode
    }

    /**
     * Re-applies the last known forced-update requirement without network, so going offline does not unlock an
     * outdated build. Called on startup before the server answers.
     */
    fun applyCachedForceUpdate(context: android.content.Context) {
        try {
            val sp = context.getSharedPreferences("ai_tracker_prefs", android.content.Context.MODE_PRIVATE)
            val required = sp.getInt("force_min_version_code", 0)
            if (required > currentVersionCode(context)) {
                _updateInfo.value = AppUpdateInfo(
                    versionCode = required,
                    versionName = sp.getString("force_version_name", "") ?: "",
                    changelog = sp.getString("force_changelog", "") ?: "",
                    downloadUrl = sp.getString("force_download_url", "") ?: "",
                    minVersionCode = required, force = true
                )
                _forceUpdate.value = true
            }
        } catch (_: Exception) {}
    }

    // 🟢 检查更新的核心逻辑
    fun checkForUpdates(context: android.content.Context, showToastIfLatest: Boolean = false) {
        if (showToastIfLatest) {
            android.widget.Toast.makeText(context, "Checking for updates...", android.widget.Toast.LENGTH_SHORT).show()
        }

        val database = com.google.firebase.database.FirebaseDatabase.getInstance(
            "https://ai-expense-tracker-0-default-rtdb.asia-southeast1.firebasedatabase.app/"
        )
        val updateRef = database.getReference("app_updates/latest")

        updateRef.get().addOnSuccessListener { snapshot ->
            val info = snapshot.getValue(AppUpdateInfo::class.java)
            if (info != null) {
                try {
                    // 获取当前手机上 App 的 Version Code
                    val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                    val currentVersionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        pInfo.longVersionCode.toInt()
                    } else {
                        pInfo.versionCode
                    }

                    // 强制更新：当前版本低于 minVersionCode，或 force=true 且有更新版本
                    val mustUpdate = info.minVersionCode > currentVersionCode ||
                        (info.force && info.versionCode > currentVersionCode)
                    val sp = context.getSharedPreferences("ai_tracker_prefs", android.content.Context.MODE_PRIVATE)
                    if (mustUpdate) {
                        sp.edit()
                            .putInt("force_min_version_code", maxOf(info.minVersionCode, info.versionCode))
                            .putString("force_version_name", info.versionName)
                            .putString("force_changelog", info.changelog)
                            .putString("force_download_url", info.downloadUrl)
                            .apply()
                        _forceUpdate.value = true
                        _updateInfo.value = info
                    } else {
                        sp.edit().remove("force_min_version_code").apply()
                        _forceUpdate.value = false
                        // 比较版本：如果云端版本 > 当前版本，弹出可选更新
                        if (info.versionCode > currentVersionCode) {
                            _updateInfo.value = info
                        } else if (showToastIfLatest) {
                            android.widget.Toast.makeText(context, "You are on the latest version! 🎉", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }.addOnFailureListener {
            if (showToastIfLatest) {
                android.widget.Toast.makeText(context, "Failed to check update.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun downloadUpdate(context: Context, url: String, versionName: String) {
        try {
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(context.getString(R.string.app_name) + " " + versionName)
                .setDescription(context.getString(R.string.update_downloading, 0))
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Finora_$versionName.apk")
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)

            val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            downloadManager.enqueue(request)

            Toast.makeText(context, context.getString(R.string.update_download_start), Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, context.getString(R.string.update_download_failed), Toast.LENGTH_SHORT).show()
        }
    }

    fun dismissPaywall() {
        _showPaywall.value = false
    }

    // 🟢 2. 修正后的扫描函数
    fun scanReceipt(context: Context, uri: Uri, onResult: () -> Unit) {
        // 先过收费站！
        checkAiQuotaAndProceed(
            context = context,
            onLimitReached = { _showPaywall.value = true }, // 拦截，弹窗！
            onProceed = { customKey, customModel ->
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        val bitmap = uriToBitmap(context, uri)
                        val scaledBitmap = scaleBitmapDown(bitmap, 896)

                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                context,
                                if (Locale.getDefault().language == "zh") "正在极速识别小票..." else "Scanning receipt...",
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                        // 🟢 呼叫 AI，传入自定义 Key 和 Model
                        val analysisResult = AiProcessor.analyzeReceiptImage(scaledBitmap, customKey, customModel)

                        withContext(Dispatchers.Main) {
                            if (analysisResult != null) {
                                currentScannedUri = uri
                                _scannedReceipt.value = analysisResult
                                onResult()
                            } else {
                                Toast.makeText(context, "AI couldn't read the receipt. Try again.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Scan Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )
    }

    fun clearScannedReceipt() {
        _scannedReceipt.value = null
        currentScannedUri = null
    }

    fun calculateMonthlyTrend() {
        viewModelScope.launch(Dispatchers.IO) {
            val allExpenses = _rawExpenses.first()
            _monthlyTrend.value = computeMonthlyTrend(allExpenses, System.currentTimeMillis())
        }
    }

    // 🟢 3. 修复 Bitmap 相关的辅助函数
    private fun uriToBitmap(context: Context, uri: Uri): Bitmap {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val originalWidth = bitmap.width // 👈 现在这里不会报错了
        val originalHeight = bitmap.height

        if (originalWidth <= maxDimension && originalHeight <= maxDimension) return bitmap

        val aspectRatio = originalWidth.toFloat() / originalHeight.toFloat()
        val width: Int
        val height: Int

        if (originalWidth > originalHeight) {
            width = maxDimension
            height = (maxDimension / aspectRatio).toInt()
        } else {
            height = maxDimension
            width = (maxDimension * aspectRatio).toInt()
        }

        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    // 🟢 发送反馈到 Discord 的功能
    // 🟢 升级：支持多图发送到 Discord
    fun sendFeedbackToDiscord(
        context: Context,
        feedbackText: String,
        imageUris: List<android.net.Uri>, // 👈 变成了 List
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // ⚠️ 记得填你的 Discord Webhook URL！
                val webhookUrl = "https://discord.com/api/webhooks/1476117181086302335/UzzBY2CpAcg1NGhP8lT_iGcM2fVzrvFzXJPF3ZiAUNQeOV3hm4HO8TSjxihrOD2iF0fD"

                val client = OkHttpClient()
                val builder = MultipartBody.Builder().setType(MultipartBody.FORM)

                builder.addFormDataPart("content", "**📢 收到新反馈 (AI Tracker)**\n> $feedbackText")

                // 🟢 循环遍历所有图片，Discord 接受 file0, file1, file2 这样的命名
                imageUris.forEachIndexed { index, uri ->
                    val inputStream = context.contentResolver.openInputStream(uri)
                    val bytes = inputStream?.readBytes()
                    inputStream?.close()

                    if (bytes != null) {
                        val requestBody = bytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
                        // 名字必须是 file0, file1 这种格式
                        builder.addFormDataPart("file$index", "screenshot_$index.jpg", requestBody)
                    }
                }

                val request = Request.Builder().url(webhookUrl).post(builder.build()).build()

                client.newCall(request).execute().use { response ->
                    withContext(Dispatchers.Main) {
                        if (response.isSuccessful) onSuccess() else onError("Failed: ${response.code}")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onError("Error: ${e.localizedMessage}") }
            }
        }
    }

    // 🟢 终极防作弊版：三级分流权限检查器 (使用网络真实时间)
    fun checkAiQuotaAndProceed(context: Context, onLimitReached: () -> Unit, onProceed: (customKey: String?, customModel: String?) -> Unit) {
        // 开启 IO 协程进行网络请求
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            val isVip = VipUtils.isUserVip(context)
            val customKey = prefs.getString("custom_api_key", "") ?: ""
            val customModel = prefs.getString("custom_model_name", "") ?: ""

            // 级别 1 & 2：VIP 或 极客自带 Key，无需查时间，直接放行！
            if (isVip || (customKey.isNotBlank() && customModel.isNotBlank())) {
                withContext(Dispatchers.Main) {
                    onProceed(customKey.takeIf { it.isNotBlank() }, customModel.takeIf { it.isNotBlank() })
                }
                return@launch
            }

            // 级别 3：普通用户，去网络获取真实的吉隆坡时间 🕵️‍♂️
            val today = AiProcessor.getNetworkDate()
            val lastDate = prefs.getString("last_ai_usage_date", "")
            var usage = prefs.getInt("daily_ai_usage", 0)

            // 如果真实网络时间跨天了，才重置额度
            if (today != lastDate) {
                usage = 0
                prefs.edit().putString("last_ai_usage_date", today).apply()
            }

            // 切回主线程更新 UI 状态
            withContext(Dispatchers.Main) {
                if (usage >= VipConfig.freeDailyQuota(getApplication())) {
                    onLimitReached() // ❌ 没额度了，拦截！
                } else {
                    prefs.edit().putInt("daily_ai_usage", usage + 1).apply()
                    onProceed(null, null) // ✅ 扣除额度，放行！
                }
            }
        }
    }

    // 检查用户是否已经登录
    fun checkGoogleLogin(context: Context) {
        val account = GoogleSignIn.getLastSignedInAccount(context)
        if (account != null) {
            initializeDriveHelper(context, account)
        } else {
            RealtimeSyncManager.startListening(context)
        }
    }

    // 初始化 Drive Helper，并同步激活 Firebase 实时监听通道
    fun initializeDriveHelper(context: Context, account: GoogleSignInAccount) {
        try {
            // 1. 创建 Google 凭证，指定权限为 "只能访问 App 自己的文件夹" (DRIVE_APPFOLDER)
            val credential = GoogleAccountCredential.usingOAuth2(
                context,
                Collections.singleton(DriveScopes.DRIVE_APPDATA)
            )
            // 2. 绑定当前登录的账户
            credential.selectedAccount = account.account

            // 3. 构建 Google Drive API 客户端
            val googleDriveService = Drive.Builder(
                NetHttpTransport(),
                GsonFactory.getDefaultInstance(),
                credential
            ).setApplicationName("Finora").build()

            // 4. 初始化我们的 Helper
            driveServiceHelper = DriveServiceHelper(googleDriveService)

            // 5. 若自带 idToken 且 Firebase 尚未绑定谷歌账号，自动绑定以打通毫秒级实时同步
            val idToken = account.idToken
            if (!idToken.isNullOrBlank() && !VipSync.isGoogleLinked()) {
                val firebaseCred = GoogleAuthProvider.getCredential(idToken, null)
                val auth = FirebaseAuth.getInstance()
                val cur = auth.currentUser
                val onSignedIn = {
                    RealtimeSyncManager.startListening(context)
                    RealtimeSyncManager.pushFullSnapshot(context)
                }
                if (cur != null && cur.isAnonymous) {
                    cur.linkWithCredential(firebaseCred)
                        .addOnSuccessListener { onSignedIn() }
                        .addOnFailureListener {
                            auth.signInWithCredential(firebaseCred).addOnSuccessListener { onSignedIn() }
                        }
                } else {
                    auth.signInWithCredential(firebaseCred).addOnSuccessListener { onSignedIn() }
                }
            } else {
                RealtimeSyncManager.startListening(context)
            }

            Log.d("Drive", "Helper initialized successfully")
            autoRestoreOnOpen(context)

        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Drive Init Failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun scheduleAutoBackup() {
        if (_isDemoMode.value) return
        if (driveServiceHelper == null) {
            // Background coordinator still attempts Drive/RTDB sync if account is available
            return
        }
        autoBackupJob?.cancel()
        autoBackupJob = viewModelScope.launch(Dispatchers.IO) {
            delay(800L)
            performCloudBackup(getApplication(), showToast = false)
        }
    }

    /**
     * Pulls and merges the remote Drive backup under [backupMutex].
     * When [skipIfUnchanged] is true, runs a ~150ms metadata check first and skips downloading if modifiedTime matches.
     * Returns newly added expense count (>= 0), -1 if no remote backup exists, or -2 on error.
     */
    private suspend fun pullAndMergeFromCloudLocked(
        context: Context,
        restoreVip: Boolean,
        restorePrefs: Boolean,
        showProgressToast: Boolean = false,
        skipIfUnchanged: Boolean = false
    ): Int {
        val helper = driveServiceHelper ?: return -2
        val meta = helper.searchFileWithMeta("expense_backup.zip") ?: return -1
        val (fileId, remoteModifiedMs) = meta
        val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
        val localModifiedMs = prefs.getLong("last_drive_modified_ms", 0L)
        if (skipIfUnchanged && remoteModifiedMs > 0L && remoteModifiedMs == localModifiedMs) {
            markCloudSynced(context)
            return 0
        }
        val tempZip = java.io.File(context.cacheDir, "restore_temp.zip")
        return try {
            val success = helper.downloadZipFile(tempZip, fileId)
            if (success != true) {
                -2
            } else {
                if (showProgressToast) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "📦 Unzipping & Restoring...", Toast.LENGTH_SHORT).show()
                    }
                }
                val encryptedJson = ZipUtils.unzipData(context, tempZip)
                if (encryptedJson.isNullOrEmpty()) {
                    -2
                } else {
                    val plainJson = EncryptionHelper.decrypt(encryptedJson)
                    if (plainJson.isNotEmpty() && plainJson.trim().startsWith("{")) {
                        val added = restoreFromJsonString(
                            plainJson,
                            context,
                            restoreVip = restoreVip,
                            restorePrefs = restorePrefs
                        )
                        // Download any missing receipt images stored incrementally on Drive
                        val missingLocalImages = realExpensesFlow.first()
                            .mapNotNull { it.imagePath }
                            .map { java.io.File(context.filesDir, java.io.File(it).name) }
                            .distinctBy { it.name }
                            .filter { !it.exists() }
                        if (missingLocalImages.isNotEmpty()) {
                            val remoteFiles = helper.listAppDataFiles()
                            if (remoteFiles != null) {
                                missingLocalImages.forEach { target ->
                                    remoteFiles[target.name]?.let { remoteId ->
                                        helper.downloadZipFile(target, remoteId)
                                    }
                                }
                            }
                        }
                        if (remoteModifiedMs > 0L) {
                            prefs.edit().putLong("last_drive_modified_ms", remoteModifiedMs).apply()
                        }
                        markCloudSynced(context)
                        added
                    } else {
                        -3
                    }
                }
            }
        } finally {
            if (tempZip.exists()) tempZip.delete()
        }
    }

    /** Generates encrypted zip backup and incrementally uploads only new receipt images + JSON index. */
    private suspend fun pushBackupToCloudLocked(context: Context): String? {
        val helper = driveServiceHelper ?: return null
        val plainJson = generateBackupJsonString(context)
        val encryptedJson = EncryptionHelper.encrypt(plainJson)
        val allExpenses = realExpensesFlow.first()
        val imagePaths = allExpenses.mapNotNull { it.imagePath }.distinct()
        val zipFile = java.io.File(context.cacheDir, "temp_backup.zip")
        return try {
            val remoteFiles = helper.listAppDataFiles()
            val imagesForZip = if (remoteFiles != null) {
                var allImagesUploaded = true
                for (path in imagePaths) {
                    val file = java.io.File(path)
                    if (file.exists() && file.name !in remoteFiles) {
                        if (helper.uploadMediaFile(file) == null) {
                            allImagesUploaded = false
                        }
                    }
                }
                if (allImagesUploaded) emptyList() else imagePaths
            } else {
                imagePaths
            }
            ZipUtils.zipData(context, encryptedJson, imagesForZip, zipFile)
            val uploadedFileId = helper.uploadZipFile(zipFile)
            if (uploadedFileId != null) {
                helper.lastUploadedModifiedMs?.let { modMs ->
                    context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
                        .edit()
                        .putLong("last_drive_modified_ms", modMs)
                        .apply()
                }
                markCloudSynced(context)
            }
            uploadedFileId
        } finally {
            if (zipFile.exists()) zipFile.delete()
        }
    }

    suspend fun getOrphanedReceiptsStats(context: Context): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val dirFiles = context.filesDir.listFiles()?.toList() ?: emptyList()
        val referenced = realExpensesFlow.first().map { it.imagePath }
        val orphanedNames = findOrphanedReceiptFileNames(dirFiles.map { it.name }, referenced).toSet()
        val targets = dirFiles.filter { it.name in orphanedNames }
        targets.size to targets.sumOf { it.length() }
    }

    fun cleanupOrphanedReceipts(context: Context, onComplete: (Int, Long) -> Unit = { _, _ -> }) {
        viewModelScope.launch(Dispatchers.IO) {
            val dirFiles = context.filesDir.listFiles()?.toList() ?: emptyList()
            val referenced = realExpensesFlow.first().map { it.imagePath }
            val orphanedNames = findOrphanedReceiptFileNames(dirFiles.map { it.name }, referenced).toSet()
            var removedCount = 0
            var freedBytes = 0L
            dirFiles.filter { it.name in orphanedNames }.forEach { f ->
                val len = f.length()
                if (f.delete()) {
                    removedCount++
                    freedBytes += len
                }
            }
            withContext(Dispatchers.Main) {
                val isZh = Locale.getDefault().language == "zh"
                val mb = String.format(Locale.US, "%.2f", freedBytes / (1024.0 * 1024.0))
                val msg = if (removedCount == 0) {
                    if (isZh) "暂无孤儿收据附件需要清理" else "No orphaned receipt attachments found"
                } else {
                    if (isZh) "已清理 $removedCount 个无效收据，释放 $mb MB" else "Cleaned $removedCount attachments ($mb MB freed)"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                onComplete(removedCount, freedBytes)
            }
        }
    }

    // 🟢 1. 云端备份 (Pull-Merge-Push：先合并远端新账单与删除记录再上传，防双设备互相覆盖)
    fun performCloudBackup(context: Context, showToast: Boolean = false) {
        if (_isDemoMode.value) return
        viewModelScope.launch(Dispatchers.IO) {
            if (driveServiceHelper == null) {
                if (showToast) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Google Drive not connected!", Toast.LENGTH_LONG).show()
                    }
                }
                return@launch
            }

            backupMutex.withLock {
                _isCloudSyncing.value = true
                try {
                    // Pull remote changes first so Device B never clobbers Device A's newer records
                    pullAndMergeFromCloudLocked(
                        context = context,
                        restoreVip = false,
                        restorePrefs = false
                    )
                    val uploadedFileId = pushBackupToCloudLocked(context)
                    if (uploadedFileId == null) {
                        withContext(Dispatchers.Main) {
                            val reason = driveServiceHelper?.lastError ?: "Unknown"
                            Log.e("Drive", "ZIP Backup FAILED: $reason")
                            if (showToast) {
                                Toast.makeText(context, context.getString(R.string.backup_upload_failed, reason), Toast.LENGTH_LONG).show()
                            }
                        }
                        return@withLock
                    }

                    withContext(Dispatchers.Main) {
                        Log.d("Drive", "ZIP Backup success")
                        if (showToast) {
                            Toast.makeText(context, "Cloud Backup Success", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    withContext(Dispatchers.Main) {
                        if (showToast) {
                            Toast.makeText(context, "Backup Failed: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                } finally {
                    _isCloudSyncing.value = false
                }
            }
        }
    }

    // 🟢 2. 云端恢复 (ZIP 版：解压图片 + 解密数据 + 智能合并)
    fun performCloudRestore(context: Context, silent: Boolean = false) {
        if (_isDemoMode.value) return
        viewModelScope.launch(Dispatchers.IO) {
            if (driveServiceHelper == null) {
                if (!silent) withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Google Drive not connected", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            // Held for the whole restore so an auto-backup can never upload stale local data in the middle of it.
            backupMutex.withLock {
                _isCloudSyncing.value = true
                try {
                    if (!silent) withContext(Dispatchers.Main) {
                        Toast.makeText(context, "🔍 Searching backup...", Toast.LENGTH_SHORT).show()
                    }

                    when (val result = pullAndMergeFromCloudLocked(
                        context = context,
                        restoreVip = !silent,
                        restorePrefs = !silent,
                        showProgressToast = !silent,
                        skipIfUnchanged = silent
                    )) {
                        -1 -> {
                            val err = driveServiceHelper?.lastError
                            if (!silent) withContext(Dispatchers.Main) {
                                val msg = if (err != null) {
                                    context.getString(R.string.restore_search_failed, err)
                                } else {
                                    context.getString(R.string.restore_no_backup_found)
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                        -2 -> if (!silent) withContext(Dispatchers.Main) {
                            val reason = driveServiceHelper?.lastError
                            Toast.makeText(
                                context,
                                if (reason != null) context.getString(R.string.restore_download_failed, reason)
                                else "❌ Download Failed.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        -3 -> if (!silent) withContext(Dispatchers.Main) {
                            Toast.makeText(context, "❌ Decryption Failed.", Toast.LENGTH_LONG).show()
                        }
                        else -> withContext(Dispatchers.Main) {
                            refreshBudgets()
                            if (!silent) {
                                Toast.makeText(context, "✅ Full Restore Complete!", Toast.LENGTH_LONG).show()
                            } else if (result > 0) {
                                val isZh = Locale.getDefault().language == "zh"
                                Toast.makeText(
                                    context,
                                    if (isZh) "已同步远端 +$result 笔新账单" else "Synced +$result new transaction(s)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    if (!silent) withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Restore Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                } finally {
                    _isCloudSyncing.value = false
                }
            } // backupMutex
        }
    }

    /** Manual bidirectional sync: pulls remote changes first, merges locally, then pushes latest snapshot. */
    fun syncCloudNow(context: Context) {
        if (_isDemoMode.value) return
        RealtimeSyncManager.startListening(context)
        RealtimeSyncManager.pushFullSnapshot(context)
        viewModelScope.launch(Dispatchers.IO) {
            if (driveServiceHelper == null) {
                withContext(Dispatchers.Main) {
                    val isZh = Locale.getDefault().language == "zh"
                    val msg = if (RealtimeSyncManager.state.value == RealtimeSyncState.ACTIVE) {
                        if (isZh) "已触发实时云端同步" else "Real-time cloud sync triggered"
                    } else {
                        "Google Drive not connected!"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
                return@launch
            }
            backupMutex.withLock {
                _isCloudSyncing.value = true
                try {
                    val pulled = pullAndMergeFromCloudLocked(
                        context = context,
                        restoreVip = false,
                        restorePrefs = false,
                        skipIfUnchanged = false
                    )
                    val uploaded = pushBackupToCloudLocked(context)
                    withContext(Dispatchers.Main) {
                        refreshBudgets()
                        val isZh = Locale.getDefault().language == "zh"
                        val msg = when {
                            uploaded == null -> context.getString(
                                R.string.backup_upload_failed,
                                driveServiceHelper?.lastError ?: "Unknown"
                            )
                            pulled > 0 -> if (isZh) "双端同步完成：拉取 +$pulled 笔新账单" else "Synced: pulled +$pulled new, backup updated"
                            else -> if (isZh) "云端同步完成，已是最新" else "Cloud sync complete, up to date"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Sync Error: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                } finally {
                    _isCloudSyncing.value = false
                }
            }
        }
    }

    private var lastAutoRestoreAt = 0L

    /**
     * Pulls new transactions (and tombstones) made on your other device. Runs on app start and resume
     * (at most once every 2 seconds), and ensures the Firebase RTDB real-time listener is attached.
     */
    fun autoRestoreOnOpen(context: Context) {
        if (_isDemoMode.value) return
        RealtimeSyncManager.startListening(context)
        if (driveServiceHelper == null) return
        val now = System.currentTimeMillis()
        if (now - lastAutoRestoreAt < 2_000L) return
        lastAutoRestoreAt = now
        performCloudRestore(context, silent = true)
    }

    // 🟢 核心逻辑 1：从数据库读取数据 -> 生成 JSON 字符串
    private suspend fun generateBackupJsonString(context: Context): String {
        val expenses = realExpensesFlow.first()
        val learnings = learningDao.getAllLearnings().first()
        val accounts = realAccountsFlow.first()
        val subscriptions = realSubscriptionsFlow.first()
        val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)

        val root = JSONObject()

        // 1. 账目数据 (Expenses)
        val expArray = JSONArray()
        expenses.forEach {
            val o = JSONObject()
            o.put("amount", it.amount)
            o.put("type", it.type)
            o.put("merchant", it.merchant)
            o.put("category", it.category)
            o.put("timestamp", it.timestamp)
            o.put("originalText", it.originalText)
            o.put("note", it.note)
            o.put("accountName", it.accountName)
            o.put("targetAccountName", it.targetAccountName)
            o.put("imagePath", it.imagePath) // 保存图片路径
            o.put("currency", it.currency)
            if (it.originalAmount != null) o.put("originalAmount", it.originalAmount)
            o.put("claimStatus", it.claimStatus)
            o.put("recordSource", it.recordSource)
            expArray.put(o)
        }
        root.put("expenses", expArray)

        // 2. AI 记忆 (Learnings)
        val learnArray = JSONArray()
        learnings.forEach {
            val o = JSONObject()
            o.put("merchant", it.merchant)
            o.put("timeSlot", it.timeSlot)
            o.put("category", it.category)
            o.put("note", it.note)
            o.put("useCount", it.useCount)
            learnArray.put(o)
        }
        root.put("memories", learnArray)

        // 3. 订阅数据 (Subscriptions)
        val subArray = JSONArray()
        subscriptions.forEach {
            val o = JSONObject()
            o.put("merchant", it.merchant)
            o.put("amount", it.amount)
            o.put("category", it.category)
            o.put("billingDate", it.billingDate)
            o.put("accountName", it.accountName)
            o.put("isActive", it.isActive)
            subArray.put(o)
        }
        root.put("subscriptions", subArray)

        // 4. 账户列表 (Accounts)
        val accArray = JSONArray()
        accounts.forEach {
            val o = JSONObject()
            o.put("name", it.name)
            o.put("initialBalance", it.initialBalance)
            accArray.put(o)
        }
        root.put("accounts", accArray)

        // 5. 偏好设置、VIP 身份及 AI 配置 (Preferences & VIP)
        val prefObj = JSONObject()

        // 基础预算
        prefObj.put("monthly_budget", prefs.getFloat("monthly_budget", 0f).toDouble())

        // 自定义分类与设置
        listOf("custom_cat_expense", "custom_cat_income", "deleted_default_exp", "deleted_default_inc").forEach { key ->
            val setVal = prefs.getStringSet(key, emptySet()) ?: emptySet()
            prefObj.put(key, JSONArray(setVal))
        }
        prefObj.put("app_lock_enabled", prefs.getBoolean("app_lock_enabled", true))

        // 🔴 关键：VIP 状态同步
        prefObj.put("is_lifetime_vip", prefs.getBoolean("is_lifetime_vip", false))
        prefObj.put("vip_expiry_time", prefs.getLong("vip_expiry_time", 0L))

        // 🔴 关键：AI 自定义配置同步
        prefObj.put("custom_api_key", prefs.getString("custom_api_key", ""))
        prefObj.put("custom_model_name", prefs.getString("custom_model_name", ""))

        // 分类预算 (budget_cat_...)
        prefs.all.forEach { (k, v) ->
            if (k.startsWith("budget_cat_") && v is Float) {
                prefObj.put(k, v.toDouble())
            }
        }
        root.put("preferences", prefObj)

        // 6. 删除墓碑记录 (30天内删除过的交易签名，用于双端同步防复活)
        val tombstonesObj = JSONObject()
        getTombstones(context).forEach { (sig, deletedAt) ->
            tombstonesObj.put(sig, deletedAt)
        }
        root.put("deleted_signatures", tombstonesObj)

        return root.toString(4) // 格式化导出
    }

    // 🟢 核心逻辑 2：解析 JSON 字符串 -> 写入数据库
    // 🟢 智能恢复：防止重复数据 (Smart Merge)
    /**
     * [restoreVip] is false for user-supplied backup *files*: those are encrypted with a key that lives in the
     * APK (and legacy plaintext is accepted), so anyone could hand-craft one containing `is_lifetime_vip=true`.
     * VIP is therefore only restored from the Drive appDataFolder copy; files never grant entitlements.
     */
    private suspend fun restoreFromJsonString(
        jsonString: String,
        context: Context,
        restoreVip: Boolean = false,
        restorePrefs: Boolean = true,
        resurrectDeleted: Boolean = false
    ): Int {
        val root = JSONObject(jsonString)

        // 1. 恢复偏好设置、VIP 身份及 AI 配置
        if (restorePrefs && root.has("preferences")) {
            val prefObj = root.getJSONObject("preferences")
            val editor = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE).edit()

            // 🔴 恢复 VIP 权限（仅限 Drive 私有空间备份；本地文件备份可被伪造，不授予 VIP）
            if (restoreVip && prefObj.has("is_lifetime_vip")) {
                editor.putBoolean("is_lifetime_vip", prefObj.getBoolean("is_lifetime_vip"))
            }
            if (restoreVip && prefObj.has("vip_expiry_time")) {
                editor.putLong("vip_expiry_time", prefObj.getLong("vip_expiry_time"))
            }

            // 🔴 恢复 AI 配置
            if (prefObj.has("custom_api_key")) {
                editor.putString("custom_api_key", prefObj.getString("custom_api_key"))
            }
            if (prefObj.has("custom_model_name")) {
                editor.putString("custom_model_name", prefObj.getString("custom_model_name"))
            }

            // 恢复预算和自定义分类
            val keys = prefObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                when {
                    k in listOf("custom_cat_expense", "custom_cat_income", "deleted_default_exp", "deleted_default_inc") -> {
                        val arr = prefObj.getJSONArray(k)
                        val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) set.add(arr.getString(i))
                        editor.putStringSet(k, set)
                    }
                    k == "app_lock_enabled" -> {
                        editor.putBoolean(k, prefObj.optBoolean(k, true))
                    }
                    k == "monthly_budget" || k.startsWith("budget_cat_") -> {
                        editor.putFloat(k, prefObj.optDouble(k, 0.0).toFloat())
                    }
                }
            }
            editor.apply()
        }

        // 2. 恢复账户（并同步非零期初余额）
        if (root.has("accounts")) {
            val existingAccountsByName = realAccountsFlow.first().associateBy { it.name }
            val arr = root.getJSONArray("accounts")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val n = o.getString("name")
                val remoteInitBal = o.optDouble("initialBalance", 0.0)
                val existingAcc = existingAccountsByName[n]
                if (existingAcc == null) {
                    accountDao.insert(AccountEntity(name = n, initialBalance = remoteInitBal))
                } else if (existingAcc.initialBalance == 0.0 && remoteInitBal != 0.0) {
                    accountDao.updateInitialBalance(n, remoteInitBal)
                }
            }
        }

        // 2.5 合并双端删除墓碑：远端删除的账单在本地也同步移除，并避免合并时被重新插入
        val localTombstones = getTombstones(context)
        val statePrefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
        val remoteTombstones: Map<String, Long> = if (!resurrectDeleted && root.has("deleted_signatures")) {
            dropSupersededTombstones(
                statePrefs,
                parseTombstoneMap(root.optJSONObject("deleted_signatures")?.toString())
            )
        } else {
            emptyMap()
        }
        if (resurrectDeleted && root.has("expenses")) {
            // The user picked this file on purpose: bills inside it come back even if they were deleted later.
            val backupArr = root.getJSONArray("expenses")
            for (i in 0 until backupArr.length()) {
                val o = backupArr.getJSONObject(i)
                val sig = expenseSignature(o.getLong("timestamp"), o.getDouble("amount"), o.getString("merchant"))
                if (localTombstones.remove(sig) != null) markRestored(statePrefs, sig)
            }
        }
        val mergedTombstones = mergeTombstoneMaps(localTombstones, remoteTombstones)
        saveTombstones(context, mergedTombstones)

        var addedCount = 0

        // 3. 恢复账目 (含图片路径修正、去重、墓碑删除与报销状态合并)
        if (root.has("expenses")) {
            val arr = root.getJSONArray("expenses")
            val currentExpenses = realExpensesFlow.first()
            if (remoteTombstones.isNotEmpty()) {
                if (currentExpenses.any { expenseSignature(it.timestamp, it.amount, it.merchant) in remoteTombstones }) {
                    RestorePoints.save(context, 60_000L)
                }
                currentExpenses.forEach { localExp ->
                    val sig = expenseSignature(localExp.timestamp, localExp.amount, localExp.merchant)
                    if (sig in remoteTombstones) {
                        expenseDao.delete(localExp)
                    }
                }
            }
            val existingBySignature = currentExpenses
                .filterNot { expenseSignature(it.timestamp, it.amount, it.merchant) in mergedTombstones }
                .associateBy { expenseSignature(it.timestamp, it.amount, it.merchant) }
                .toMutableMap()

            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val ts = o.getLong("timestamp")
                val amt = o.getDouble("amount")
                val merch = o.getString("merchant")
                val signature = expenseSignature(ts, amt, merch)
                if (signature in mergedTombstones) continue

                val remoteClaimStatus = o.optInt("claimStatus", 0)
                val existing = existingBySignature[signature]
                if (existing == null) {
                    val acc = o.getString("accountName")
                    if (accountDao.exists(acc) == 0) accountDao.insert(AccountEntity(name = acc))

                    // 🔴 路径修正：确保新旧手机图片目录一致
                    var imgPath = if (o.has("imagePath") && !o.isNull("imagePath")) o.getString("imagePath") else null
                    if (imgPath != null) {
                        val fileName = java.io.File(imgPath).name
                        imgPath = java.io.File(context.filesDir, fileName).absolutePath
                    }

                    val origAmt = if (o.has("originalAmount") && !o.isNull("originalAmount")) o.optDouble("originalAmount") else null
                    val entity = ExpenseEntity(
                        amount = amt,
                        type = o.getString("type"),
                        merchant = merch,
                        category = o.getString("category"),
                        timestamp = ts,
                        originalText = o.optString("originalText", "Manual"),
                        note = o.optString("note", ""),
                        accountName = acc,
                        targetAccountName = if (o.has("targetAccountName") && !o.isNull("targetAccountName")) o.getString("targetAccountName") else null,
                        imagePath = imgPath,
                        currency = o.optString("currency", "MYR").ifBlank { "MYR" },
                        originalAmount = origAmt,
                        claimStatus = remoteClaimStatus,
                        recordSource = o.optString("recordSource", "IMPORT").ifBlank { "IMPORT" }
                    )
                    expenseDao.insert(entity)
                    existingBySignature[signature] = entity
                    addedCount++
                } else if (remoteClaimStatus > existing.claimStatus) {
                    val updated = existing.copy(claimStatus = remoteClaimStatus)
                    expenseDao.update(updated)
                    existingBySignature[signature] = updated
                }
            }
        }

        // 4. 恢复 AI 记忆
        if (root.has("memories")) {
            val arr = root.getJSONArray("memories")
            val currentLearnings = learningDao.getAllLearnings().first()
            val existingMemories = currentLearnings.map { "${it.merchant}_${it.category}" }.toHashSet()

            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val merch = o.getString("merchant")
                val cat = o.getString("category")
                if (!existingMemories.contains("${merch}_${cat}")) {
                    learningDao.insert(MerchantLearningEntity(
                        merchant = merch,
                        timeSlot = o.optString("timeSlot", "Any"),
                        category = cat,
                        note = o.optString("note", ""),
                        useCount = o.optInt("useCount", 1)
                    ))
                }
            }
        }

        // 5. 恢复订阅
        if (root.has("subscriptions")) {
            val arr = root.getJSONArray("subscriptions")
            val currentSubs = subscriptionDao.getAllSubscriptions().first()
            val existingSubs = currentSubs.map { "${it.merchant}_${it.amount}" }.toHashSet()

            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val merch = o.getString("merchant")
                val amt = o.getDouble("amount")
                if (!existingSubs.contains("${merch}_${amt}")) {
                    subscriptionDao.insert(SubscriptionEntity(
                        merchant = merch,
                        amount = amt,
                        category = o.getString("category"),
                        billingDate = o.getInt("billingDate"),
                        accountName = o.getString("accountName"),
                        isActive = o.optBoolean("isActive", true)
                    ))
                }
            }
        }
        refreshBudgets()
        calculateMonthlyTrend()
        FinoraWidgetProvider.requestUpdate(context)
        return addedCount
    }

    init {
        // Remote pricing / free quota, and (only if this install already has an account) the server-side VIP entitlement.
        VipConfig.refresh(getApplication())
        VipSync.refresh(getApplication())

        // 🟢 2. 新增：App 启动时，让云糯分析并预测哥哥的消费习惯
        generateSmartPrediction()

        // 1. 初始化默认账户 + 刷新汇率 + 清理 30 天前的忽略日志
        viewModelScope.launch(Dispatchers.IO) {
            if (accountDao.getCount() == 0) {
                accountDao.insert(AccountEntity(name = "Cash", initialBalance = 0.0))
            }
            _currencyRates.value = CurrencyConverter.refreshRatesIfStale(getApplication())
            val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000L
            ignoredDao.deleteOlderThan(thirtyDaysAgo)
            ignoredDao.trimToLatest(150)
            // Transfers must not carry spending tags (Food / Shopping ...) from older versions.
            expenseDao.normalizeTransferCategories()
            // Rolling on-device safety copy of all bills (at most one per 10 minutes).
            RestorePoints.save(getApplication(), 10 * 60_000L)
        }

        // 2. 刷新预算 (保持不变)
        refreshBudgets()

        // 3. 监听 AI 分析报告 (保持不变)
        startListeningToReport()

        // 4. 实时同步与后台通知服务协同桥接
        CloudSyncCoordinator.setForegroundDriveBackupHandler { scheduleAutoBackup() }
        RealtimeSyncManager.setOnRemoteMergeCallback {
            refreshBudgets()
            calculateMonthlyTrend()
            _lastCloudSyncAt.value = System.currentTimeMillis()
        }
        RealtimeSyncManager.startListening(getApplication())

        // 🟢 4. 新增：自动计算趋势图数据
        // 只要 _rawExpenses (账单列表) 发生变化，就重新计算最近 6 个月的趋势
        viewModelScope.launch {
            _rawExpenses.collect { expenses ->
                // 这里调用我们在上一步写的计算函数
                calculateMonthlyTrend()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        CloudSyncCoordinator.setForegroundDriveBackupHandler(null)
        RealtimeSyncManager.setOnRemoteMergeCallback(null)
    }

    // 🟢 3. 新增核心算法：分析哥哥的消费习惯
    fun generateSmartPrediction() {
        viewModelScope.launch(Dispatchers.IO) {
            // 获取数据库里所有的流水
            val allExpenses = _rawExpenses.firstOrNull() ?: return@launch

            // 1. 获取当前时间的小时 (0-23)
            val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

            // 2. 定义当前时间段 (早:5-10, 中:11-14, 下午:15-17, 晚:18-23)
            val isMorning = currentHour in 5..10
            val isLunch = currentHour in 11..14
            val isAfternoon = currentHour in 15..17
            val isEvening = currentHour in 18..23

            // 3. 过滤出过去 30 天内的支出记录
            val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000L
            val recentExpenses = allExpenses.filter { it.type == "EXPENSE" && it.timestamp >= thirtyDaysAgo }

            // 4. 寻找在当前时间段发生最频繁的真实交易 (排除 Unknown 和系统修正)
            val slotExpenses = recentExpenses.filter { exp ->
                val cleanM = exp.merchant.trim()
                if (cleanM.equals("Unknown", true) || cleanM.equals("System Adjustment", true)) return@filter false
                val expHour = Calendar.getInstance().apply { timeInMillis = exp.timestamp }.get(Calendar.HOUR_OF_DAY)
                when {
                    isMorning -> expHour in 5..10
                    isLunch -> expHour in 11..14
                    isAfternoon -> expHour in 15..17
                    isEvening -> expHour in 18..23
                    else -> false
                }
            }

            val topGroup = slotExpenses
                .groupBy { "${it.merchant}_${it.amount}" }
                .maxByOrNull { it.value.size }

            val prediction = topGroup?.value?.firstOrNull()
            val frequency = topGroup?.value?.size ?: 0

            // 检查今天是否已经记过这笔账了（防止重复推荐）
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            }.timeInMillis

            val prefs = getApplication<Application>().getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val dismissedDate = prefs.getString("dismissed_prediction_date", null)
            val dismissedKey = prefs.getString("dismissed_prediction_key", null)
            val candidateKey = prediction?.let { "${it.merchant}_${it.amount}" }
            val wasDismissedToday = candidateKey != null && dismissedDate == todayStr && dismissedKey == candidateKey

            val alreadyTrackedToday = recentExpenses.any {
                it.timestamp >= todayStart && it.merchant == prediction?.merchant && it.amount == prediction?.amount
            }

            if (prediction != null && frequency >= 3 && !alreadyTrackedToday && !wasDismissedToday) {
                _smartPrediction.value = prediction
            } else {
                _smartPrediction.value = null
            }
        }
    }

    fun acceptPrediction(expense: ExpenseEntity) {
        dismissPrediction()
        val newExpense = expense.copy(
            id = 0,
            timestamp = System.currentTimeMillis(),
            originalText = "Smart Prediction",
            recordSource = "PREDICTION"
        )
        addExpense(newExpense)
    }

    fun dismissPrediction() {
        val current = _smartPrediction.value
        if (current != null) {
            val prefs = getApplication<Application>().getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            prefs.edit()
                .putString("dismissed_prediction_date", todayStr)
                .putString("dismissed_prediction_key", "${current.merchant}_${current.amount}")
                .apply()
        }
        _smartPrediction.value = null
    }

    // 🟢 手动管理 AI 报告监听
    private fun startListeningToReport() {
        reportListeningJob?.cancel()
        val currentMonthId = SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date(_currentMonth.value))
        reportListeningJob = viewModelScope.launch(Dispatchers.IO) {
            analysisDao.getReport(currentMonthId).collect { report ->
                // Demo reports are kept in memory only; never let the real report overwrite them.
                if (!_isDemoMode.value) _monthlyReport.value = report
            }
        }
    }

    fun isUserVip(context: Context): Boolean {
        val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
        val isLifetime = prefs.getBoolean("is_lifetime_vip", false)
        val expiryTime = prefs.getLong("vip_expiry_time", 0L)

        // 只要是永久会员，或者当前时间还没到期，就是 VIP！
        return isLifetime || System.currentTimeMillis() < expiryTime
    }

    fun deleteIgnoredLog(log: IgnoredEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            ignoredDao.delete(log)
        }
    }

    fun recoverIgnoredLog(log: IgnoredEntity, context: Context) {
        checkAiQuotaAndProceed(
            context = context,
            onLimitReached = { _showPaywall.value = true },
            onProceed = { customKey, customModel ->
                viewModelScope.launch(Dispatchers.IO) {
                    val fullText = "App: ${log.packageName}. Title: ${log.title}. Message: ${log.text}"

                    try {
                        // 🟢 改用专门的手动恢复提取方法：用户点"恢复"就是在确认这是真交易，
                        // 不再走 analyze() 里那套"判断真假"的逻辑，避免被 AI 用同一套标准二次否决
                        val result = AiProcessor.extractForManualRecovery(fullText, customKey, customModel)

                        if (result != null && (result.amount ?: 0.0) > 0.0) {
                            // 1. AI 验证成功，从垃圾桶删除
                            ignoredDao.delete(log)

                            // 🟢 2. 使用拦截时原本的真实时间！(不再用当前时间)
                            val originalTime = log.timestamp

                            // 🟢 3. 像正常监听一样，自动识别付款账户
                            val accountName = detectAccountName(log.packageName)
                            if (accountDao.exists(accountName) == 0) {
                                accountDao.insert(AccountEntity(name = accountName))
                            }

                            // 🟢 4. 像正常监听一样，加载 AI 记忆 (Merchant Learning)
                            val merchantName = result.merchant ?: "Unknown"
                            val timeSlot = getTimeSlot(originalTime)
                            val memory = if (merchantName != "Unknown") learningDao.getLearning(merchantName, timeSlot) else null

                            val finalCategory = memory?.category ?: result.category ?: "Uncategorized"
                            // 如果有记忆的 Note 就用记忆的，没有就标上 Recovered
                            val finalNote = if (memory?.note.isNullOrBlank()) "Recovered: ${log.title}" else memory!!.note

                            // 5. 存入账本，完美复原
                            val recovered = ExpenseEntity(
                                amount = result.amount ?: 0.0,
                                type = result.type ?: "EXPENSE",
                                merchant = merchantName,
                                category = finalCategory,
                                timestamp = originalTime, // 👈 关键：用回历史时间
                                originalText = log.text,
                                note = finalNote,
                                accountName = accountName
                            )
                            val newId = expenseDao.insert(recovered).toInt()
                            RealtimeSyncManager.pushExpense(getApplication(), recovered.copy(id = newId))
                            scheduleAutoBackup()

                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, context.getString(R.string.toast_recover_success), Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            // 失败的分支
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, context.getString(R.string.toast_recover_failed), Toast.LENGTH_SHORT).show()
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        )
    }

    private fun detectAccountName(pkg: String): String =
        NotificationParserEngine.detectAccountName(pkg)

    fun dismissPendingNotification(item: PendingNotificationEntity) {
        if (_isDemoMode.value) {
            _demoPending.update { cur -> (cur ?: DemoDataProvider.getDemoPending()).filterNot { it.id == item.id } }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            pendingDao.delete(item)
        }
    }

    fun retryPendingNotification(context: Context, item: PendingNotificationEntity) {
        if (_isDemoMode.value) {
            // Demo: no real AI call / quota. Simulate a successful recovery from the guessed values.
            confirmPendingAsExpense(
                item,
                ExpenseEntity(
                    amount = item.guessedAmount ?: 0.0,
                    type = item.guessedType,
                    merchant = "Kopitiam Classics",
                    category = "Food",
                    timestamp = item.timestamp,
                    originalText = item.text,
                    note = "",
                    accountName = item.accountName,
                    recordSource = "AI"
                )
            )
            Toast.makeText(context, context.getString(R.string.toast_recover_success), Toast.LENGTH_SHORT).show()
            return
        }
        checkAiQuotaAndProceed(
            context = context,
            onLimitReached = { _showPaywall.value = true },
            onProceed = { customKey, customModel ->
                viewModelScope.launch(Dispatchers.IO) {
                    val fullText = "App: ${item.packageName} (${item.accountName}). Title: ${item.title}. Message: ${item.text}"
                    val result = AiProcessor.analyze(fullText, customKey, customModel)
                    if (result != null && result.valid && (result.amount ?: 0.0) > 0.0) {
                        val account = item.accountName.ifBlank { NotificationParserEngine.detectAccountName(item.packageName) }
                        if (accountDao.exists(account) == 0) {
                            accountDao.insert(AccountEntity(name = account))
                        }
                        val merchant = NotificationParserEngine.cleanMerchantName(result.merchant ?: "Unknown").ifBlank { "Unknown" }
                        val timeSlot = getTimeSlot(item.timestamp)
                        val memory = if (merchant != "Unknown") learningDao.getLearning(merchant, timeSlot) else null
                        val recoveredPending = ExpenseEntity(
                            amount = result.amount ?: 0.0,
                            type = result.type ?: item.guessedType,
                            merchant = merchant,
                            category = memory?.category ?: result.category ?: "Other",
                            timestamp = item.timestamp,
                            originalText = item.text,
                            note = memory?.note ?: "",
                            accountName = account
                        )
                        val newPendingId = expenseDao.insert(recoveredPending).toInt()
                        pendingDao.delete(item)
                        RealtimeSyncManager.pushExpense(getApplication(), recoveredPending.copy(id = newPendingId))
                        scheduleAutoBackup()
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, context.getString(R.string.toast_recover_success), Toast.LENGTH_SHORT).show()
                        }
                    } else if (result != null && !result.valid) {
                        ignoredDao.insert(
                            IgnoredEntity(
                                packageName = item.packageName,
                                title = item.title,
                                text = item.text,
                                reason = "AI identified as non-transaction"
                            )
                        )
                        pendingDao.delete(item)
                    } else {
                        pendingDao.markRetryFailed(item.id, "Retry failed")
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, context.getString(R.string.toast_recover_failed), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )
    }

    fun confirmPendingAsExpense(item: PendingNotificationEntity, expense: ExpenseEntity) {
        if (_isDemoMode.value) {
            _demoPending.update { cur -> (cur ?: DemoDataProvider.getDemoPending()).filterNot { it.id == item.id } }
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                pendingDao.delete(item)
            }
        }
        addExpense(expense)
    }

    fun retryAllPendingNotifications(context: Context) {
        if (_isDemoMode.value) {
            (_demoPending.value ?: DemoDataProvider.getDemoPending()).forEach { retryPendingNotification(context, it) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val pendingItems = pendingDao.getAllPendingOnce()
            if (pendingItems.isEmpty()) return@launch
            for (item in pendingItems) {
                val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
                val isVip = VipUtils.isUserVip(context)
                val customKey = prefs.getString("custom_api_key", "") ?: ""
                val customModel = prefs.getString("custom_model_name", "") ?: ""
                val hasUnlimited = isVip || (customKey.isNotBlank() && customModel.isNotBlank())
                if (!hasUnlimited) {
                    val today = AiProcessor.getNetworkDate()
                    val lastDate = prefs.getString("last_ai_usage_date", "")
                    var usage = if (today == lastDate) prefs.getInt("daily_ai_usage", 0) else 0
                    if (usage >= VipConfig.freeDailyQuota(getApplication())) break
                    prefs.edit().putString("last_ai_usage_date", today).putInt("daily_ai_usage", usage + 1).apply()
                }
                val fullText = "App: ${item.packageName} (${item.accountName}). Title: ${item.title}. Message: ${item.text}"
                val result = AiProcessor.analyze(
                    fullText,
                    customKey.takeIf { it.isNotBlank() },
                    customModel.takeIf { it.isNotBlank() }
                )
                if (result != null && result.valid && (result.amount ?: 0.0) > 0.0) {
                    val account = item.accountName.ifBlank { NotificationParserEngine.detectAccountName(item.packageName) }
                    if (accountDao.exists(account) == 0) accountDao.insert(AccountEntity(name = account))
                    val merchant = NotificationParserEngine.cleanMerchantName(result.merchant ?: "Unknown").ifBlank { "Unknown" }
                    val memory = if (merchant != "Unknown") learningDao.getLearning(merchant, getTimeSlot(item.timestamp)) else null
                    val rawAmt = result.amount ?: 0.0
                    val code = CurrencyConverter.normalizeCurrency(result.currency)
                    val rates = CurrencyConverter.getCachedRates(getApplication())
                    val myrAmt = if (code != "MYR") CurrencyConverter.convertToMyr(rawAmt, code, rates) else rawAmt
                    val recoveredAll = ExpenseEntity(
                        amount = myrAmt,
                        type = result.type ?: item.guessedType,
                        merchant = merchant,
                        category = memory?.category ?: result.category ?: "Other",
                        timestamp = item.timestamp,
                        originalText = item.text,
                        note = memory?.note ?: "",
                        accountName = account,
                        currency = code,
                        originalAmount = if (code != "MYR") rawAmt else null,
                        recordSource = "AI"
                    )
                    val newId = expenseDao.insert(recoveredAll).toInt()
                    pendingDao.delete(item)
                    RealtimeSyncManager.pushExpense(getApplication(), recoveredAll.copy(id = newId))
                    scheduleAutoBackup()
                } else if (result != null && !result.valid) {
                    ignoredDao.insert(
                        IgnoredEntity(
                            packageName = item.packageName,
                            title = item.title,
                            text = item.text,
                            reason = "AI identified as non-transaction"
                        )
                    )
                    pendingDao.delete(item)
                } else {
                    pendingDao.markRetryFailed(item.id, "Retry failed")
                }
            }
            FinoraWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun prevMonth() {
        val c = Calendar.getInstance()
        c.timeInMillis = _currentMonth.value
        c.add(Calendar.MONTH, -1)
        _currentMonth.value = c.timeInMillis
        startListeningToReport()
    }

    fun nextMonth() {
        val c = Calendar.getInstance()
        c.timeInMillis = _currentMonth.value
        c.add(Calendar.MONTH, 1)
        _currentMonth.value = c.timeInMillis
        startListeningToReport()
    }

    fun jumpToMonth(timestampMillis: Long) {
        _currentMonth.value = timestampMillis
        startListeningToReport()
    }

    // 🟢 生成 AI 月度报告
    fun generateMonthlyReport(context: Context) {
        if (_isGeneratingReport.value) return

        checkAiQuotaAndProceed(
            context = context,
            onLimitReached = { _showPaywall.value = true }, // 拦截，弹窗！
            onProceed = { customKey, customModel ->
                viewModelScope.launch(Dispatchers.IO) {
                    _isGeneratingReport.value = true
                    try {
                        val currentMonthId = SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date(_currentMonth.value))
                        val expenses = filteredExpenses.first()

                        if (expenses.isEmpty()) {
                            withContext(Dispatchers.Main) { Toast.makeText(context, "No data this month!", Toast.LENGTH_SHORT).show() }
                            return@launch
                        }

                        val totalSpent = expenses.filter { it.type == "EXPENSE" }.sumOf { it.amount }
                        val totalIncome = expenses.filter { it.type == "INCOME" }.sumOf { it.amount }
                        val pendingClaims = expenses.filter { it.claimStatus == 1 }.sumOf { it.amount }
                        val grouped = expenses.filter { it.type == "EXPENSE" }
                            .groupBy { it.category }
                            .mapValues { it.value.sumOf { e -> e.amount } }
                            .entries
                            .sortedByDescending { it.value }
                        val topCatEntry = grouped.firstOrNull()
                        val topCategory = topCatEntry?.key ?: "None"
                        val topAmount = topCatEntry?.value ?: 0.0
                        val categoryBreakdown = grouped.take(3).joinToString(", ") {
                            "${it.key}: RM ${String.format(Locale.US, "%.0f", it.value)}"
                        }

                        val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
                        // Use the active budget (demo-aware) instead of reading raw prefs.
                        val budget = _monthlyBudget.value
                        val persona = prefs.getString("ai_persona", "NEUTRAL") ?: "NEUTRAL"
                        val currentLocale = androidx.core.os.LocaleListCompat.getAdjustedDefault()[0]
                        val lang = if (currentLocale?.language == "zh") "zh" else "en"

                        // 🟢 呼叫 AI，传入自定义 Key 和 Model
                        val insightText = AiProcessor.generateInsight(
                            totalSpent = totalSpent,
                            budget = budget,
                            topCategory = topCategory,
                            topCategoryAmount = topAmount,
                            persona = persona,
                            language = lang,
                            customApiKey = customKey,
                            customModelName = customModel,
                            totalIncome = totalIncome,
                            categoryBreakdown = categoryBreakdown,
                            pendingClaims = pendingClaims
                        )

                        val report = AnalysisReportEntity(
                            monthId = currentMonthId, totalSpent = totalSpent, summaryText = insightText, persona = persona
                        )
                        if (_isDemoMode.value) _monthlyReport.value = report else analysisDao.insert(report)

                    } catch (e: Exception) {
                        e.printStackTrace()
                        withContext(Dispatchers.Main) { Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show() }
                    } finally {
                        _isGeneratingReport.value = false
                    }
                }
            }
        )
    }

    fun setAiPersona(context: Context, persona: String) {
        context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            .edit().putString("ai_persona", persona).apply()
    }

    fun getAiPersona(context: Context): String {
        return context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            .getString("ai_persona", "NEUTRAL") ?: "NEUTRAL"
    }

    fun refreshBudgets() {
        if (_isDemoMode.value) {
            _monthlyBudget.value = 3500.0
            _categoryBudgets.value = mapOf(
                mapCategoryName(getApplication(), "Food") to 900.0,
                mapCategoryName(getApplication(), "Transport") to 450.0,
                mapCategoryName(getApplication(), "Shopping") to 700.0
            )
            return
        }
        val prefs = getApplication<Application>().getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
        _monthlyBudget.value = prefs.getFloat("monthly_budget", 3000f).toDouble()
        val allPrefs = prefs.all
        val catMap = mutableMapOf<String, Double>()
        allPrefs.forEach { (key, value) ->
            if (key.startsWith("budget_cat_")) {
                val rawKey = key.removePrefix("budget_cat_")
                val localizedKey = mapCategoryName(getApplication(), rawKey)
                val v = (value as? Float)?.toDouble() ?: 0.0
                if (v > 0.0 || !catMap.containsKey(localizedKey)) {
                    catMap[localizedKey] = v
                }
            }
        }
        _categoryBudgets.value = catMap
    }

    fun updateMonthlyBudget(newBudget: Double) {
        getApplication<Application>().getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            .edit().putFloat("monthly_budget", newBudget.toFloat()).apply()
        _monthlyBudget.value = newBudget
    }

    fun updateCategoryBudget(category: String, newBudget: Double) {
        val canonical = toCanonicalCategory(category)
        val prefs = getApplication<Application>().getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .remove("budget_cat_$category")
            .putFloat("budget_cat_$canonical", newBudget.toFloat())
            .apply()
        refreshBudgets()
    }

    suspend fun addExpenseReturningId(expense: ExpenseEntity): Int = withContext(Dispatchers.IO) {
        if (_isDemoMode.value) {
            val cur = (_demoExpenses.value ?: DemoDataProvider.getDemoExpenses()).toMutableList()
            val assignedId = if (expense.id != 0) expense.id else ((cur.maxOfOrNull { it.id } ?: 9000) + 1)
            val updated = expense.copy(id = assignedId)
            val idx = cur.indexOfFirst { it.id == assignedId }
            if (idx >= 0) cur[idx] = updated else cur.add(0, updated)
            _demoExpenses.value = cur.sortedByDescending { it.timestamp }
            return@withContext assignedId
        }
        var finalExpense = expense
        if (!expense.imagePath.isNullOrBlank() && expense.imagePath.startsWith("content://")) {
            val savedPath = ImageUtils.saveImageToInternalStorage(
                getApplication(),
                android.net.Uri.parse(expense.imagePath)
            )
            if (savedPath != null) {
                finalExpense = expense.copy(imagePath = savedPath)
            }
        }
        if (accountDao.exists(finalExpense.accountName) == 0) {
            accountDao.insert(AccountEntity(name = finalExpense.accountName))
        }
        finalExpense.targetAccountName?.let {
            if (accountDao.exists(it) == 0) accountDao.insert(AccountEntity(name = it))
        }
        val persistedId = if (finalExpense.id == 0) {
            removeDeletedTombstone(getApplication(), finalExpense)
            expenseDao.insert(finalExpense).toInt()
        } else {
            expenseDao.update(finalExpense)
            finalExpense.id
        }
        if (finalExpense.type == "EXPENSE") {
            if (finalExpense.merchant.isNotBlank()) learnUserHabit(finalExpense)
            checkLatestExpenseForSubscription(getApplication(), finalExpense.copy(id = persistedId))
        }
        refreshBudgets()
        generateSmartPrediction()
        FinoraWidgetProvider.requestUpdate(getApplication())
        RealtimeSyncManager.pushExpense(getApplication(), finalExpense.copy(id = persistedId))
        scheduleAutoBackup()
        persistedId
    }

    suspend fun hasDuplicateExpense(
        merchant: String,
        amount: Double,
        timestamp: Long,
        excludeId: Int = 0
    ): Boolean = withContext(Dispatchers.IO) {
        val windowMs = 5 * 60 * 1000L
        val cleanMerchant = merchant.trim()
        _rawExpenses.first().any {
            it.id != excludeId &&
                kotlin.math.abs(it.amount - amount) < 0.01 &&
                it.merchant.equals(cleanMerchant, ignoreCase = true) &&
                kotlin.math.abs(it.timestamp - timestamp) <= windowMs
        }
    }

    fun addExpense(expense: ExpenseEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            addExpenseReturningId(expense)
        }
    }

    private suspend fun learnUserHabit(expense: ExpenseEntity) {
        withContext(Dispatchers.IO) {
            val timeSlot = getTimeSlot(expense.timestamp)
            val existing = learningDao.getLearning(expense.merchant, timeSlot)
            if (existing != null)
                learningDao.updateLearning(existing.id, expense.category, expense.note)
            else
                learningDao.insert(MerchantLearningEntity(
                    merchant = expense.merchant,
                    timeSlot = timeSlot,
                    category = expense.category,
                    note = expense.note
                ))
        }
    }

    /** Step 1 of a delete: hide the bill. Nothing is deleted or synced yet, so Undo is perfectly safe. */
    fun hideForPendingDelete(expense: ExpenseEntity) {
        _pendingDeleteIds.value = _pendingDeleteIds.value + expense.id
    }

    /** Undo pressed (or the screen went away): the bill simply reappears. */
    fun cancelPendingDelete(expense: ExpenseEntity) {
        _pendingDeleteIds.value = _pendingDeleteIds.value - expense.id
    }

    /** Undo window closed: now really delete it. */
    fun commitPendingDelete(expense: ExpenseEntity) {
        deleteExpense(expense)
        // Keep hiding it until the database emits without it, so it can't flash back on screen.
        viewModelScope.launch {
            delay(1500L)
            _pendingDeleteIds.value = _pendingDeleteIds.value - expense.id
        }
    }

    fun deleteExpense(expense: ExpenseEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            if (_isDemoMode.value) {
                val cur = _demoExpenses.value ?: DemoDataProvider.getDemoExpenses()
                _demoExpenses.value = cur.filterNot { it.id == expense.id }
                return@launch
            }
            RestorePoints.save(getApplication(), 30_000L)
            recordDeletedTombstones(getApplication(), listOf(expense))
            expenseDao.delete(expense)
            refreshBudgets()
            generateSmartPrediction()
            FinoraWidgetProvider.requestUpdate(getApplication())
            RealtimeSyncManager.pushDeletions(getApplication(), listOf(expense))
            scheduleAutoBackup()
        }
    }

    fun batchDeleteExpenses(expenses: List<ExpenseEntity>) {
        if (expenses.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            if (_isDemoMode.value) {
                val ids = expenses.map { it.id }.toSet()
                val cur = _demoExpenses.value ?: DemoDataProvider.getDemoExpenses()
                _demoExpenses.value = cur.filterNot { it.id in ids }
                return@launch
            }
            RestorePoints.save(getApplication(), 30_000L)
            recordDeletedTombstones(getApplication(), expenses)
            expenses.forEach { expenseDao.delete(it) }
            refreshBudgets()
            generateSmartPrediction()
            FinoraWidgetProvider.requestUpdate(getApplication())
            RealtimeSyncManager.pushDeletions(getApplication(), expenses)
            scheduleAutoBackup()
        }
    }

    fun batchUpdateCategory(expenses: List<ExpenseEntity>, newCategory: String) {
        if (expenses.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            if (_isDemoMode.value) {
                val ids = expenses.map { it.id }.toSet()
                val cur = _demoExpenses.value ?: DemoDataProvider.getDemoExpenses()
                _demoExpenses.value = cur.map { if (it.id in ids) it.copy(category = newCategory) else it }
                return@launch
            }
            expenses.forEach { exp ->
                val updated = exp.copy(category = newCategory)
                expenseDao.update(updated)
                RealtimeSyncManager.pushExpense(getApplication(), updated)
            }
            refreshBudgets()
            FinoraWidgetProvider.requestUpdate(getApplication())
            scheduleAutoBackup()
        }
    }

    fun settleExpenseClaim(expense: ExpenseEntity, recordReimbursementIncome: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val nextStatus = if (expense.claimStatus == 2) 1 else 2
            val isZh = Locale.getDefault().language == "zh"
            val reimbursementEntry = if (nextStatus == 2 && recordReimbursementIncome && expense.amount > 0.0) {
                ExpenseEntity(
                    amount = expense.amount,
                    type = "INCOME",
                    merchant = if (isZh) "报销回款 · ${expense.merchant}" else "Reimbursement · ${expense.merchant}",
                    category = "Other",
                    timestamp = System.currentTimeMillis(),
                    originalText = "Claim Settlement",
                    note = if (isZh) "关联待报销账单 (${expense.merchant})" else "Settled claim (${expense.merchant})",
                    accountName = expense.accountName,
                    currency = expense.currency,
                    originalAmount = expense.originalAmount,
                    recordSource = "CLAIM_SETTLE"
                )
            } else null

            if (_isDemoMode.value) {
                val cur = _demoExpenses.value ?: DemoDataProvider.getDemoExpenses()
                val updated = cur.map { if (it.id == expense.id) it.copy(claimStatus = nextStatus) else it }
                _demoExpenses.value = if (reimbursementEntry != null) {
                    val nextId = (updated.maxOfOrNull { it.id } ?: 9000) + 1
                    listOf(reimbursementEntry.copy(id = nextId)) + updated
                } else {
                    updated
                }
                return@launch
            }
            val updatedClaim = expense.copy(claimStatus = nextStatus)
            expenseDao.update(updatedClaim)
            RealtimeSyncManager.pushExpense(getApplication(), updatedClaim)
            if (reimbursementEntry != null) {
                val recId = expenseDao.insert(reimbursementEntry).toInt()
                RealtimeSyncManager.pushExpense(getApplication(), reimbursementEntry.copy(id = recId))
            }
            refreshBudgets()
            FinoraWidgetProvider.requestUpdate(getApplication())
            scheduleAutoBackup()
        }
    }

    fun listRestorePoints(context: Context): List<RestorePoints.Point> = RestorePoints.list(context)

    fun restoreFromRestorePoint(context: Context, point: RestorePoints.Point) {
        viewModelScope.launch(Dispatchers.IO) {
            val n = try { RestorePoints.restoreMissing(context, point) } catch (e: Exception) { e.printStackTrace(); -1 }
            if (n > 0) {
                refreshBudgets()
                calculateMonthlyTrend()
                FinoraWidgetProvider.requestUpdate(context)
                scheduleAutoBackup()
            }
            withContext(Dispatchers.Main) {
                val zh = Locale.getDefault().language == "zh"
                val msg = when {
                    n < 0 -> if (zh) "恢复失败" else "Restore failed"
                    n == 0 -> if (zh) "没有缺少的账单，无需恢复" else "Nothing missing - all bills are already here"
                    else -> if (zh) "已找回 $n 笔账单" else "Recovered $n bills"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun restoreDeletedExpense(expense: ExpenseEntity) {
        addExpense(expense.copy(id = 0))
    }

    suspend fun getExpenseById(id: Int): ExpenseEntity? =
        withContext(Dispatchers.IO) { _rawExpenses.first().find { it.id == id } }

    fun checkLatestExpenseForSubscription(context: Context, expense: ExpenseEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            if (expense.id != 0 && !checkedSubExpenseIds.add(expense.id)) return@launch
            if (_isDemoMode.value) return@launch
            if (subscriptionDao.countActiveByMerchant(expense.merchant) > 0) return@launch
            val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            val ignoredIds = prefs.getStringSet("ignored_expense_ids", emptySet()) ?: emptySet()
            if (ignoredIds.contains(expense.id.toString())) return@launch
            val ignoredMerchants = prefs.getStringSet("ignored_sub_merchants", emptySet()) ?: emptySet()
            if (ignoredMerchants.contains(expense.merchant)) return@launch

            val strictCategories = listOf("Digital Services", "Communication")
            val isCategoryMatch = strictCategories.any { expense.category.contains(it, true) }
            val strongKeywords = listOf("subscription", "premium", "会员", "月", "年", "vip", "舰长", "包月", "连续包")
            val isKeywordMatch = strongKeywords.any { expense.merchant.contains(it, true) || expense.originalText.contains(it, true) || expense.note.contains(it, true) }
            val knownSubMerchants = listOf("spotify", "netflix", "youtube", "yt", "apple", "google", "icloud", "bilibili", "bili", "哔哩", "iqiyi", "爱奇艺", "disney", "patreon", "tencent", "腾讯", "youku", "优酷", "netease", "网易", "taobao", "淘宝", "baidu", "百度", "astro", "unifi", "maxis", "celcom", "digi", "umobile", "yes")
            val isKnownMerchant = knownSubMerchants.any { expense.merchant.contains(it, true) }

            val maybeSub = isCategoryMatch || isKeywordMatch || isKnownMerchant

            if (maybeSub) {
                // 必须切回主线程去检查额度，因为检查逻辑可能会操作 SharedPreferences 和状态
                withContext(Dispatchers.Main) {
                    checkAiQuotaAndProceed(
                        context = context,
                        onLimitReached = {
                            // 🤫 关键：这里是后台自动检查，额度用完时千万别弹窗，默默放过就好！
                        },
                        onProceed = { customKey, customModel ->
                            viewModelScope.launch(Dispatchers.IO) {
                                // 🟢 呼叫 AI，传入自定义 Key 和 Model
                                val isRealSub = AiProcessor.checkIfSubscription(expense.merchant, expense.category, expense.note, customKey, customModel)
                                if (isRealSub) {
                                    val suggestion = SubscriptionSuggestion(
                                        expense,
                                        Calendar.getInstance().apply { timeInMillis = expense.timestamp }.get(Calendar.DAY_OF_MONTH)
                                    )
                                    _subscriptionSuggestions.update { currentList ->
                                        if (currentList.any { it.expense.id == expense.id }) currentList else currentList + suggestion
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    // 🟢 升级 1：分级忽略 (修复点两次才关的 Bug)
    fun dismissSuggestion(context: Context, suggestion: SubscriptionSuggestion, ignoreMerchantForever: Boolean) {
        val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
        if (ignoreMerchantForever) {
            val set = prefs.getStringSet("ignored_sub_merchants", emptySet())?.toMutableSet() ?: mutableSetOf()
            set.add(suggestion.expense.merchant)
            prefs.edit().putStringSet("ignored_sub_merchants", set).apply()

            // 🟢 修复点 2：永久拉黑后，一键清空队列里【所有这个商家】的检测项
            _subscriptionSuggestions.update { list ->
                list.filter { it.expense.merchant != suggestion.expense.merchant }
            }
        } else {
            val set = prefs.getStringSet("ignored_expense_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
            set.add(suggestion.expense.id.toString())
            prefs.edit().putStringSet("ignored_expense_ids", set).apply()

            // 仅忽略当前这笔账单
            _subscriptionSuggestions.update { list ->
                list.filter { it.expense.id != suggestion.expense.id }
            }
        }
    }

    // 🟢 升级 3：确认保存 (修复一直弹新窗口的 Bug)
    fun confirmSubscription(suggestion: SubscriptionSuggestion, finalDate: Int, finalAmount: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            if (_isDemoMode.value) {
                _demoSubscriptions.update { cur ->
                    val list = cur ?: DemoDataProvider.getDemoSubscriptions()
                    list + SubscriptionEntity(
                        id = (list.maxOfOrNull { it.id } ?: 9000) + 1,
                        merchant = suggestion.expense.merchant, amount = finalAmount,
                        category = suggestion.expense.category, billingDate = finalDate,
                        accountName = suggestion.expense.accountName
                    )
                }
            } else {
                val sub = SubscriptionEntity(
                    merchant = suggestion.expense.merchant,
                    amount = finalAmount,
                    category = suggestion.expense.category,
                    billingDate = finalDate,
                    accountName = suggestion.expense.accountName
                )
                subscriptionDao.insert(sub)
                RealtimeSyncManager.pushSubscription(getApplication(), sub)
                scheduleAutoBackup()
            }

            // 🟢 修复点 3：既然已经把这个商家加入订阅了，就一键清空队列里【所有这个商家】的检测项，不再烦你
            _subscriptionSuggestions.update { list ->
                list.filter { it.expense.merchant != suggestion.expense.merchant }
            }
        }
    }

    // 🟢 升级 1 附带：获取和移出黑名单
    fun getIgnoredMerchants(context: Context): List<String> {
        return context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
            .getStringSet("ignored_sub_merchants", emptySet())?.toList()?.sorted() ?: emptyList()
    }

    fun removeIgnoredMerchant(context: Context, merchant: String) {
        val prefs = context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
        val set = prefs.getStringSet("ignored_sub_merchants", emptySet())?.toMutableSet() ?: mutableSetOf()
        set.remove(merchant)
        prefs.edit().putStringSet("ignored_sub_merchants", set).apply()
    }

    fun deleteSubscription(sub: SubscriptionEntity) {
        if (_isDemoMode.value) {
            _demoSubscriptions.update { cur -> (cur ?: DemoDataProvider.getDemoSubscriptions()).filterNot { it.id == sub.id } }
            return
        }
        viewModelScope.launch(Dispatchers.IO) { subscriptionDao.delete(sub) }
    }

    fun addManualSubscription(
        merchant: String,
        amount: Double,
        category: String,
        billingDate: Int,
        accountName: String
    ) {
        if (_isDemoMode.value) {
            _demoSubscriptions.update { cur ->
                val list = cur ?: DemoDataProvider.getDemoSubscriptions()
                list + SubscriptionEntity(
                    id = (list.maxOfOrNull { it.id } ?: 9000) + 1,
                    merchant = merchant.trim(), amount = amount, category = category,
                    billingDate = billingDate.coerceIn(1, 31), accountName = accountName
                )
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (accountDao.exists(accountName) == 0) {
                accountDao.insert(AccountEntity(name = accountName))
            }
            val newSub = SubscriptionEntity(
                merchant = merchant.trim(),
                amount = amount,
                category = category,
                billingDate = billingDate.coerceIn(1, 31),
                accountName = accountName
            )
            subscriptionDao.insert(newSub)
            RealtimeSyncManager.pushSubscription(getApplication(), newSub)
            scheduleAutoBackup()
        }
    }

    fun manualRecoverIgnoredLog(log: IgnoredEntity, expense: ExpenseEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            ignoredDao.delete(log)
        }
        addExpense(expense)
    }

    /** AI-first note -> items parsing. Calls onDone(null) when AI is unavailable / over quota so the UI can fall back. */
    fun parseNoteItems(context: Context, note: String, onDone: (NoteItemsResult?) -> Unit) {
        checkAiQuotaAndProceed(
            context = context,
            onLimitReached = { onDone(null) },
            onProceed = { customKey, customModel ->
                viewModelScope.launch(Dispatchers.IO) {
                    val res = AiProcessor.parseNoteToItems(note, customKey, customModel)
                    withContext(Dispatchers.Main) { onDone(res) }
                }
            }
        )
    }

    suspend fun inferCategoryForMerchant(merchant: String, type: String): String {
        val clean = merchant.trim()
        if (clean.isBlank()) return mapCategoryName(getApplication(), "Other")
        val timeSlot = getTimeSlot(System.currentTimeMillis())
        val learned = withContext(Dispatchers.IO) {
            learningDao.getLearning(clean, timeSlot)?.category
        }
        val raw = learned ?: NotificationParserEngine.inferLocalCategory(clean, clean, type)
        return mapCategoryName(getApplication(), raw)
    }
    fun deleteLearning(id: Int) {
        viewModelScope.launch(Dispatchers.IO) { learningDao.deleteById(id) }
    }
    fun clearIgnoredLogs() {
        viewModelScope.launch(Dispatchers.IO) { ignoredDao.clearAll() }
    }
    fun addNewAccount(name: String) {
        if (_isDemoMode.value) {
            if (name.isNotBlank()) _demoAccounts.update { cur ->
                val list = cur ?: DemoDataProvider.getDemoAccounts()
                if (list.any { it.name == name }) list else list + AccountEntity(id = (list.maxOfOrNull { it.id } ?: 0) + 1, name = name)
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (name.isNotBlank() && accountDao.exists(name) == 0) {
                val acc = AccountEntity(name = name)
                accountDao.insert(acc)
                RealtimeSyncManager.pushAccount(getApplication(), acc)
                scheduleAutoBackup()
            }
        }
    }
    fun deleteAccount(name: String) {
        if (_isDemoMode.value) {
            if (name != "Cash") _demoAccounts.update { cur -> (cur ?: DemoDataProvider.getDemoAccounts()).filterNot { it.name == name } }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (name != "Cash") {
                accountDao.deleteByName(name)
                scheduleAutoBackup()
            }
        }
    }

    /**
     * Balance calibration. Instead of silently rewriting the account's initial balance, we now book a
     * visible "Balance Adjustment" entry (type ADJUST, signed amount) so the ledger stays auditable:
     * the account balance matches reality, the entry shows up in the transaction list, and it never
     * counts as income or expense in monthly stats / budgets.
     */
    fun adjustAccountBalance(accountName: String, actualBalance: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            val currentCalcBalance = accountBalances.first().find { it.name == accountName }?.balance ?: return@launch
            val diff = Math.round((actualBalance - currentCalcBalance) * 100.0) / 100.0
            if (kotlin.math.abs(diff) < 0.005) return@launch
            addExpenseReturningId(
                ExpenseEntity(
                    amount = diff,
                    type = TYPE_ADJUST,
                    merchant = getApplication<Application>().getString(R.string.text_manual_correction),
                    category = "Adjustment",
                    timestamp = System.currentTimeMillis(),
                    originalText = "Balance calibration: RM ${String.format(Locale.US, "%.2f", currentCalcBalance)} -> RM ${String.format(Locale.US, "%.2f", actualBalance)}",
                    note = "",
                    accountName = accountName,
                    recordSource = "MANUAL"
                )
            )
            FinoraWidgetProvider.requestUpdate(getApplication())
        }
    }

    val accountBalances = combine(_accounts, _rawExpenses) { accounts, expenses ->
        accounts.map { acc ->
            var bal = acc.initialBalance
            expenses.forEach { exp ->
                when (exp.type) {
                    "INCOME" -> if (exp.accountName == acc.name) bal += exp.amount
                    "EXPENSE" -> if (exp.accountName == acc.name) bal -= exp.amount
                    TYPE_ADJUST -> if (exp.accountName == acc.name) bal += exp.amount
                    "TRANSFER" -> {
                        if (exp.accountName == acc.name) bal -= exp.amount
                        if (exp.targetAccountName == acc.name) bal += exp.amount
                    }
                }
            }
            AccountBalance(acc.name, bal)
        }
    }

    val totalNetBalance = accountBalances.map { list -> list.sumOf { it.balance } }

    val filteredExpenses = combine(_rawExpenses, _currentMonth, _searchQuery, _accountFilter) { expenses, monthTime, query, accFilter ->
        val localizedExpenses = expenses.map { expense ->
            expense.copy(category = mapCategoryName(getApplication(), expense.category))
        }
        val baseList = if (query.isBlank()) {
            val (start, end) = getMonthRange(monthTime)
            localizedExpenses.filter { it.timestamp in start..end }
        } else {
            localizedExpenses.filter {
                it.merchant.contains(query, true) ||
                    it.category.contains(query, true) ||
                    it.note.contains(query, true) ||
                    it.accountName.contains(query, true) ||
                    String.format(Locale.US, "%.2f", it.amount).contains(query)
            }
        }
        if (accFilter == null) baseList
        else baseList.filter { it.accountName == accFilter || it.targetAccountName == accFilter }
    }

    val expenseStats = combine(filteredExpenses, _statsType) { list, type ->
        val filteredList = list.filter { it.type == type }
        val totalAmount = filteredList.sumOf { it.amount }
        filteredList.groupBy { it.category }.map { (category, items) ->
            CategoryStat(
                category,
                items.sumOf { it.amount },
                if (totalAmount > 0) (items.sumOf { it.amount } / totalAmount).toFloat() else 0f
            )
        }.sortedByDescending { it.totalAmount }
    }

    val topMerchants = combine(filteredExpenses, _statsType) { list, type ->
        list.filter { it.type == type && !it.merchant.equals("Unknown", true) && it.merchant.isNotBlank() }
            .groupBy { it.merchant }
            .map { (merchant, items) ->
                MerchantStat(merchant, items.sumOf { it.amount }, items.size)
            }
            .sortedByDescending { it.totalAmount }
            .take(5)
    }

    val dailyRhythm = combine(filteredExpenses, _statsType, _currentMonth) { list, type, monthMillis ->
        val cal = Calendar.getInstance().apply { timeInMillis = monthMillis }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dayMap = DoubleArray(daysInMonth + 1)
        val expCal = Calendar.getInstance()
        list.filter { it.type == type }.forEach { exp ->
            expCal.timeInMillis = exp.timestamp
            val day = expCal.get(Calendar.DAY_OF_MONTH)
            if (day in 1..daysInMonth) dayMap[day] += exp.amount
        }
        (1..daysInMonth).map { day -> DailySpend(day, dayMap[day]) }
    }

    val momDeltaPercent = combine(_rawExpenses, _currentMonth, _statsType) { allExpenses, monthMillis, statsType ->
        computeMomDeltaPercent(allExpenses, monthMillis, statsType)
    }

    fun onSearchQueryChanged(query: String) { _searchQuery.value = query }
    fun setStatsType(type: String) { _statsType.value = type }
    fun triggerEditFromNotification(id: Int) { _editRequest.value = id }
    fun clearEditRequest() { _editRequest.value = null }

    private fun toCanonicalCategory(rawName: String): String = when (rawName) {
        "饮食", "Food" -> "Food"
        "交通", "Transport" -> "Transport"
        "购物", "Shopping" -> "Shopping"
        "娱乐", "Entertainment" -> "Entertainment"
        "居家", "Home" -> "Home"
        "医疗", "Medical" -> "Medical"
        "其他", "Other" -> "Other"
        "薪水", "Salary" -> "Salary"
        "奖金", "Bonus" -> "Bonus"
        "津贴", "Allowance" -> "Allowance"
        "投资", "Investment" -> "Investment"
        "红包", "Red Packet" -> "Red Packet"
        else -> rawName
    }

    private fun mapCategoryName(context: Context, rawName: String): String {
        return when (rawName) {
            "饮食", "Food" -> context.getString(R.string.cat_food)
            "交通", "Transport" -> context.getString(R.string.cat_transport)
            "购物", "Shopping" -> context.getString(R.string.cat_shopping)
            "娱乐", "Entertainment" -> context.getString(R.string.cat_entertainment)
            "居家", "Home" -> context.getString(R.string.cat_home)
            "医疗", "Medical" -> context.getString(R.string.cat_medical)
            "其他", "Other" -> context.getString(R.string.cat_other)
            "薪水", "Salary" -> context.getString(R.string.cat_salary)
            "奖金", "Bonus" -> context.getString(R.string.cat_bonus)
            "津贴", "Allowance" -> context.getString(R.string.cat_allowance)
            "投资", "Investment" -> context.getString(R.string.cat_investment)
            "红包", "Red Packet" -> context.getString(R.string.cat_red_packet)
            else -> rawName
        }
    }

    private fun getMonthRange(timeInMillis: Long): Pair<Long, Long> {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = timeInMillis
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val start = calendar.timeInMillis
        calendar.add(Calendar.MONTH, 1)
        val end = calendar.timeInMillis - 1
        return Pair(start, end)
    }

    companion object {
        fun getTimeSlot(timestamp: Long): String {
            val h = Calendar.getInstance().apply { timeInMillis = timestamp }.get(Calendar.HOUR_OF_DAY)
            return when (h) {
                in 5..10 -> "breakfast"
                in 11..14 -> "lunch"
                in 17..21 -> "dinner"
                in 22..23, in 0..4 -> "supper"
                else -> "other"
            }
        }

        fun computeMonthlyTrend(allExpenses: List<ExpenseEntity>, nowMillis: Long): List<MonthlyTrend> {
            val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
            val labelFmt = SimpleDateFormat("MMM", Locale.getDefault())
            val bucketKeys = ArrayList<String>(6)
            val bucketLabels = linkedMapOf<String, String>()
            val bucketTotals = linkedMapOf<String, Float>()

            for (i in 5 downTo 0) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, -i)
                }
                val key = keyFmt.format(cal.time)
                bucketKeys.add(key)
                bucketLabels[key] = labelFmt.format(cal.time)
                bucketTotals[key] = 0f
            }

            allExpenses.forEach { expense ->
                if (expense.type == "EXPENSE") {
                    val key = keyFmt.format(Date(expense.timestamp))
                    if (bucketTotals.containsKey(key)) {
                        bucketTotals[key] = bucketTotals[key]!! + expense.amount.toFloat()
                    }
                }
            }

            return bucketKeys.map { key ->
                MonthlyTrend(bucketLabels[key] ?: key, bucketTotals[key] ?: 0f)
            }
        }

        fun computeNetCashflowTrend(allExpenses: List<ExpenseEntity>, nowMillis: Long): List<NetCashflowMonth> {
            val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
            val labelFmt = SimpleDateFormat("MMM", Locale.getDefault())
            val bucketKeys = ArrayList<String>(6)
            val bucketLabels = linkedMapOf<String, String>()
            val incomeTotals = linkedMapOf<String, Double>()
            val expenseTotals = linkedMapOf<String, Double>()

            for (i in 5 downTo 0) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, -i)
                }
                val key = keyFmt.format(cal.time)
                bucketKeys.add(key)
                bucketLabels[key] = labelFmt.format(cal.time)
                incomeTotals[key] = 0.0
                expenseTotals[key] = 0.0
            }

            allExpenses.forEach { exp ->
                val key = keyFmt.format(Date(exp.timestamp))
                if (incomeTotals.containsKey(key)) {
                    when (exp.type) {
                        "INCOME" -> incomeTotals[key] = (incomeTotals[key] ?: 0.0) + exp.amount
                        "EXPENSE" -> expenseTotals[key] = (expenseTotals[key] ?: 0.0) + exp.amount
                    }
                }
            }

            return bucketKeys.map { key ->
                val inc = incomeTotals[key] ?: 0.0
                val exp = expenseTotals[key] ?: 0.0
                NetCashflowMonth(
                    monthLabel = bucketLabels[key] ?: key,
                    income = inc,
                    expense = exp,
                    net = inc - exp
                )
            }
        }

        fun computeMomDeltaPercent(
            allExpenses: List<ExpenseEntity>,
            monthMillis: Long,
            type: String = "EXPENSE"
        ): Double? {
            val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
            val curCal = Calendar.getInstance().apply { timeInMillis = monthMillis; set(Calendar.DAY_OF_MONTH, 1) }
            val prevCal = Calendar.getInstance().apply { timeInMillis = curCal.timeInMillis; add(Calendar.MONTH, -1) }
            val curKey = fmt.format(curCal.time)
            val prevKey = fmt.format(prevCal.time)

            var curTotal = 0.0
            var prevTotal = 0.0
            allExpenses.forEach { exp ->
                if (exp.type == type) {
                    when (fmt.format(Date(exp.timestamp))) {
                        curKey -> curTotal += exp.amount
                        prevKey -> prevTotal += exp.amount
                    }
                }
            }
            if (prevTotal <= 0.0) return null
            return ((curTotal - prevTotal) / prevTotal) * 100.0
        }

        const val TOMBSTONE_RETENTION_MS = 30L * 24 * 60 * 60 * 1000L
        const val KEY_RESTORED = "restored_tx_json"

        /** Remember that a bill was deliberately brought back, so an older delete mark can't kill it again. */
        fun markRestored(prefs: android.content.SharedPreferences, sig: String, nowMs: Long = System.currentTimeMillis()) {
            val map = parseTombstoneMap(prefs.getString(KEY_RESTORED, null), nowMs)
            map[sig] = nowMs
            prefs.edit().putString(KEY_RESTORED, serializeTombstoneMap(map, nowMs)).apply()
        }

        /** Drops incoming delete marks that are older than the moment the user restored that bill. */
        fun dropSupersededTombstones(
            prefs: android.content.SharedPreferences,
            incoming: Map<String, Long>
        ): MutableMap<String, Long> {
            val restored = parseTombstoneMap(prefs.getString(KEY_RESTORED, null))
            val out = mutableMapOf<String, Long>()
            incoming.forEach { (sig, deletedAt) ->
                if (deletedAt > (restored[sig] ?: 0L)) out[sig] = deletedAt
            }
            return out
        }

        fun expenseSignature(timestamp: Long, amount: Double, merchant: String): String =
            "${timestamp}_${amount}_${merchant}"

        fun parseTombstoneMap(json: String?, nowMs: Long = System.currentTimeMillis()): MutableMap<String, Long> {
            val result = mutableMapOf<String, Long>()
            if (json.isNullOrBlank()) return result
            val cutoff = nowMs - TOMBSTONE_RETENTION_MS
            try {
                val obj = JSONObject(json)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val deletedAt = obj.optLong(key, 0L)
                    if (key.isNotBlank() && deletedAt >= cutoff) {
                        result[key] = deletedAt
                    }
                }
            } catch (_: Exception) {
            }
            return result
        }

        fun serializeTombstoneMap(map: Map<String, Long>, nowMs: Long = System.currentTimeMillis()): String {
            val cutoff = nowMs - TOMBSTONE_RETENTION_MS
            val obj = JSONObject()
            map.forEach { (sig, deletedAt) ->
                if (sig.isNotBlank() && deletedAt >= cutoff) {
                    obj.put(sig, deletedAt)
                }
            }
            return obj.toString()
        }

        fun mergeTombstoneMaps(
            local: Map<String, Long>,
            remote: Map<String, Long>,
            nowMs: Long = System.currentTimeMillis()
        ): Map<String, Long> {
            val cutoff = nowMs - TOMBSTONE_RETENTION_MS
            val merged = mutableMapOf<String, Long>()
            (local.entries + remote.entries).forEach { (sig, deletedAt) ->
                if (sig.isNotBlank() && deletedAt >= cutoff) {
                    val prev = merged[sig]
                    if (prev == null || deletedAt > prev) {
                        merged[sig] = deletedAt
                    }
                }
            }
            return merged
        }

        data class UpcomingSubscriptionItem(
            val subscription: SubscriptionEntity,
            val daysUntilDue: Int
        )

        /** Computes active subscriptions whose billing day falls within [0..windowDays] from [todayDayOfMonth]. */
        fun computeUpcomingSubscriptions(
            subscriptions: List<SubscriptionEntity>,
            todayDayOfMonth: Int,
            daysInCurrentMonth: Int,
            windowDays: Int = 7
        ): List<UpcomingSubscriptionItem> {
            if (daysInCurrentMonth <= 0) return emptyList()
            return subscriptions.asSequence()
                .filter { it.isActive }
                .mapNotNull { sub ->
                    val clampedTarget = sub.billingDate.coerceIn(1, daysInCurrentMonth)
                    val delta = if (clampedTarget >= todayDayOfMonth) {
                        clampedTarget - todayDayOfMonth
                    } else {
                        (daysInCurrentMonth - todayDayOfMonth) + clampedTarget
                    }
                    if (delta in 0..windowDays) UpcomingSubscriptionItem(sub, delta) else null
                }
                .sortedWith(compareBy<UpcomingSubscriptionItem> { it.daysUntilDue }.thenByDescending { it.subscription.amount })
                .toList()
        }

        /** Finds orphaned local `receipt_*` files in filesDir that are no longer referenced by any expense row. */
        fun findOrphanedReceiptFileNames(
            filesDirNames: List<String>,
            referencedImagePaths: List<String?>
        ): List<String> {
            val activeNames = referencedImagePaths.asSequence()
                .filterNotNull()
                .filter { it.isNotBlank() }
                .map { java.io.File(it).name }
                .toHashSet()
            return filesDirNames.filter { name ->
                name.startsWith("receipt_") && name !in activeNames
            }
        }
    }

    fun exportCsvRange(
        context: Context,
        uri: Uri,
        startMillis: Long?,
        endMillis: Long?,
        rangeLabel: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val allExpenses = _rawExpenses.first().map {
                    it.copy(category = mapCategoryName(context, it.category))
                }
                val ranged = ReportExporter.filterExpensesByRange(allExpenses, startMillis, endMillis)
                val balances = accountBalances.first()
                ReportExporter.exportCsvReport(context, uri, ranged, balances, rangeLabel)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, context.getString(R.string.toast_export_success), Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun exportPdfRange(
        context: Context,
        uri: Uri,
        startMillis: Long?,
        endMillis: Long?,
        rangeLabel: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val allExpenses = _rawExpenses.first().map {
                    it.copy(category = mapCategoryName(context, it.category))
                }
                val ranged = ReportExporter.filterExpensesByRange(allExpenses, startMillis, endMillis)
                val balances = accountBalances.first()
                val zh = Locale.getDefault().language == "zh"
                ReportExporter.exportHtmlReport(context, uri, ranged, rangeLabel, zh, balances)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        if (zh) "月度账单已导出，用浏览器打开即可" else "Statement exported - open it in any browser",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun exportCsvForExcel(context: Context, uri: Uri) {
        exportCsvRange(context, uri, null, null, "All Time")
    }

    // 本地备份 (导出加密文件)
    fun backupData(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // 1. 生成原始 JSON 字符串
                val jsonString = generateBackupJsonString(context)

                // 🟢 2. 加密 (Encrypt)
                // 将明文 JSON 变成乱码
                val encryptedData = EncryptionHelper.encrypt(jsonString)

                // 🟢 3. 写入文件 (写入的是加密后的乱码)
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(encryptedData.toByteArray())
                }

                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Encrypted Backup Saved! 🔒", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // 本地恢复 (读取加密文件)
    fun restoreData(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // 1. 读取文件内容 (此时可能是乱码，也可能是旧版的明文)
                val fileContent = context.contentResolver.openInputStream(uri)?.bufferedReader().use { it?.readText() } ?: return@launch

                // 🟢 2. 尝试解密 (Decrypt)
                var finalJson = EncryptionHelper.decrypt(fileContent)

                // 🟢 3. 兼容性处理 (Legacy Support)
                // 如果解密结果为空(失败)，但文件内容看起来像是合法的 JSON (以 "{" 开头)，
                // 说明用户可能在恢复旧版本的明文备份，直接使用原内容。
                if (finalJson.isEmpty() && fileContent.trim().startsWith("{")) {
                    finalJson = fileContent
                }

                // 4. 执行恢复
                if (finalJson.isNotEmpty() && finalJson.trim().startsWith("{")) {
                    RestorePoints.save(context, 0L)
                    restoreFromJsonString(finalJson, context, restoreVip = false, resurrectDeleted = true) // 去重 + 手动选择的文件可找回已删除账单

                    withContext(Dispatchers.Main) {
                        refreshBudgets()
                        Toast.makeText(context, "Restored Successfully! 🎉", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    // 既解密失败，又不是明文 JSON，说明文件损坏或密钥错误
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Restore Failed: Invalid File or Key 🚫", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}