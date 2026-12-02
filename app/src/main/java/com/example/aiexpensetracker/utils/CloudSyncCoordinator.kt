package com.example.aiexpensetracker.utils

import android.content.Context
import android.util.Log
import com.example.aiexpensetracker.database.AccountEntity
import com.example.aiexpensetracker.database.AppDatabase
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.database.SubscriptionEntity
import com.example.aiexpensetracker.network.DriveServiceHelper
import com.example.aiexpensetracker.network.RealtimeSyncManager
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Collections

/**
 * Application-wide cloud sync coordinator callable from BOTH foreground ViewModel actions and background
 * services (such as [com.example.aiexpensetracker.service.NotificationListener]) so tracked transactions
 * sync across devices immediately without waiting for the UI to open.
 */
object CloudSyncCoordinator {

    private const val TAG = "CloudSyncCoordinator"
    private const val PREFS_NAME = "ai_tracker_prefs"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var fallbackDriveJob: Job? = null
    private var foregroundDriveBackupHandler: (() -> Unit)? = null

    fun setForegroundDriveBackupHandler(handler: (() -> Unit)?) {
        foregroundDriveBackupHandler = handler
    }

    fun notifyExpenseSaved(context: Context, expense: ExpenseEntity) {
        val appCtx = context.applicationContext
        if (isDemoMode(appCtx)) return
        RealtimeSyncManager.pushExpense(appCtx, expense)
        triggerDriveBackup(appCtx)
    }

    fun notifyExpensesDeleted(context: Context, expenses: List<ExpenseEntity>) {
        val appCtx = context.applicationContext
        if (isDemoMode(appCtx) || expenses.isEmpty()) return
        RealtimeSyncManager.pushDeletions(appCtx, expenses)
        triggerDriveBackup(appCtx)
    }

    fun notifyAccountSaved(context: Context, account: AccountEntity) {
        val appCtx = context.applicationContext
        if (isDemoMode(appCtx)) return
        RealtimeSyncManager.pushAccount(appCtx, account)
        triggerDriveBackup(appCtx)
    }

    fun notifySubscriptionSaved(context: Context, sub: SubscriptionEntity) {
        val appCtx = context.applicationContext
        if (isDemoMode(appCtx)) return
        RealtimeSyncManager.pushSubscription(appCtx, sub)
        triggerDriveBackup(appCtx)
    }

    fun triggerDriveBackup(context: Context) {
        val appCtx = context.applicationContext
        if (isDemoMode(appCtx)) return
        val fgHandler = foregroundDriveBackupHandler
        if (fgHandler != null) {
            fgHandler.invoke()
            return
        }
        // Background fallback when NotificationListener runs while MainActivity/HomeViewModel is closed
        @Suppress("DEPRECATION")
        val account = GoogleSignIn.getLastSignedInAccount(appCtx) ?: return
        fallbackDriveJob?.cancel()
        fallbackDriveJob = scope.launch {
            delay(800L)
            try {
                val credential = GoogleAccountCredential.usingOAuth2(
                    appCtx,
                    Collections.singleton(DriveScopes.DRIVE_APPDATA)
                ).apply { selectedAccount = account.account }
                val driveService = Drive.Builder(
                    NetHttpTransport(),
                    GsonFactory.getDefaultInstance(),
                    credential
                ).setApplicationName("Finora").build()
                val helper = DriveServiceHelper(driveService)
                uploadLightSnapshot(appCtx, helper)
            } catch (e: Exception) {
                Log.w(TAG, "Background Drive upload failed: ${e.message}")
            }
        }
    }

    private suspend fun uploadLightSnapshot(context: Context, helper: DriveServiceHelper) {
        val db = AppDatabase.getDatabase(context)
        val expenses = db.expenseDao().getAllExpenses().first()
        val learnings = db.merchantLearningDao().getAllLearnings().first()
        val accounts = db.accountDao().getAllAccounts().first()
        val subscriptions = db.subscriptionDao().getAllSubscriptions().first()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val root = JSONObject()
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
            if (it.targetAccountName != null) o.put("targetAccountName", it.targetAccountName)
            if (it.imagePath != null) o.put("imagePath", it.imagePath)
            o.put("currency", it.currency)
            if (it.originalAmount != null) o.put("originalAmount", it.originalAmount)
            o.put("claimStatus", it.claimStatus)
            o.put("recordSource", it.recordSource)
            expArray.put(o)
        }
        root.put("expenses", expArray)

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

        val accArray = JSONArray()
        accounts.forEach {
            val o = JSONObject()
            o.put("name", it.name)
            o.put("initialBalance", it.initialBalance)
            accArray.put(o)
        }
        root.put("accounts", accArray)

        val prefObj = JSONObject()
        prefObj.put("monthly_budget", prefs.getFloat("monthly_budget", 0f).toDouble())
        listOf("custom_cat_expense", "custom_cat_income", "deleted_default_exp", "deleted_default_inc").forEach { key ->
            val setVal = prefs.getStringSet(key, emptySet()) ?: emptySet()
            prefObj.put(key, JSONArray(setVal))
        }
        prefObj.put("app_lock_enabled", prefs.getBoolean("app_lock_enabled", true))
        prefObj.put("is_lifetime_vip", prefs.getBoolean("is_lifetime_vip", false))
        prefObj.put("vip_expiry_time", prefs.getLong("vip_expiry_time", 0L))
        prefObj.put("custom_api_key", prefs.getString("custom_api_key", ""))
        prefObj.put("custom_model_name", prefs.getString("custom_model_name", ""))
        prefs.all.forEach { (k, v) ->
            if (k.startsWith("budget_cat_") && v is Float) {
                prefObj.put(k, v.toDouble())
            }
        }
        root.put("preferences", prefObj)

        val tombstones = HomeViewModel.parseTombstoneMap(prefs.getString("deleted_tx_tombstones_json", null))
        val tombstonesObj = JSONObject()
        tombstones.forEach { (sig, deletedAt) -> tombstonesObj.put(sig, deletedAt) }
        root.put("deleted_signatures", tombstonesObj)

        val encrypted = EncryptionHelper.encrypt(root.toString())
        val remoteFiles = helper.listAppDataFiles()
        val imagePaths = expenses.mapNotNull { it.imagePath }.distinct()
        val imagesForZip = if (remoteFiles != null) {
            var allOk = true
            imagePaths.forEach { p ->
                val f = File(p)
                if (f.exists() && f.name !in remoteFiles) {
                    if (helper.uploadMediaFile(f) == null) allOk = false
                }
            }
            if (allOk) emptyList() else imagePaths
        } else {
            imagePaths
        }
        val zipFile = File(context.cacheDir, "bg_backup.zip")
        try {
            ZipUtils.zipData(context, encrypted, imagesForZip, zipFile)
            val uploadedId = helper.uploadZipFile(zipFile)
            if (uploadedId != null) {
                val edit = prefs.edit().putLong("last_cloud_sync_ms", System.currentTimeMillis())
                helper.lastUploadedModifiedMs?.let { edit.putLong("last_drive_modified_ms", it) }
                edit.apply()
            }
        } finally {
            if (zipFile.exists()) zipFile.delete()
        }
    }

    private fun isDemoMode(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean("demo_mode_enabled", false)
}
