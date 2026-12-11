package com.example.aiexpensetracker.utils

import android.content.Context
import com.example.aiexpensetracker.database.AccountEntity
import com.example.aiexpensetracker.database.AppDatabase
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.network.RealtimeSyncManager
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local rolling safety net.
 *
 * Cloud backup keeps only ONE file and is overwritten seconds after every change, and deletions are
 * remembered as "tombstones" that always win a merge. So a bill that was deleted (by mistake, or by a
 * sync race) could never come back. A restore point is a private, encrypted, on-device copy of all bills
 * taken before anything destructive happens, and restoring one brings back every bill that is missing
 * (and clears its tombstone so it will not be deleted again by sync).
 */
object RestorePoints {

    private const val DIR = "restore_points"
    private const val MAX_POINTS = 30
    private val mutex = Mutex()

    data class Point(val file: File, val createdAt: Long, val billCount: Int)

    private fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    private fun expenseToJson(e: ExpenseEntity): JSONObject = JSONObject().apply {
        put("amount", e.amount)
        put("type", e.type)
        put("merchant", e.merchant)
        put("category", e.category)
        put("timestamp", e.timestamp)
        put("originalText", e.originalText)
        put("note", e.note)
        put("accountName", e.accountName)
        put("targetAccountName", e.targetAccountName ?: JSONObject.NULL)
        put("imagePath", e.imagePath ?: JSONObject.NULL)
        put("currency", e.currency)
        put("originalAmount", e.originalAmount ?: JSONObject.NULL)
        put("claimStatus", e.claimStatus)
        put("recordSource", e.recordSource)
    }

    private fun expenseFromJson(o: JSONObject): ExpenseEntity = ExpenseEntity(
        amount = o.getDouble("amount"),
        type = o.getString("type"),
        merchant = o.getString("merchant"),
        category = o.getString("category"),
        timestamp = o.getLong("timestamp"),
        originalText = o.optString("originalText", ""),
        note = o.optString("note", ""),
        accountName = o.getString("accountName"),
        targetAccountName = if (o.isNull("targetAccountName")) null else o.getString("targetAccountName"),
        imagePath = if (o.isNull("imagePath")) null else o.getString("imagePath"),
        currency = o.optString("currency", "MYR").ifBlank { "MYR" },
        originalAmount = if (o.isNull("originalAmount")) null else o.getDouble("originalAmount"),
        claimStatus = o.optInt("claimStatus", 0),
        recordSource = o.optString("recordSource", "IMPORT").ifBlank { "IMPORT" }
    )

    /**
     * Saves a restore point of every bill currently on the device.
     * Skipped when an equally recent one exists (minIntervalMs) or when there are no bills at all
     * (an empty copy must never push a good one out of the rotation).
     */
    suspend fun save(context: Context, minIntervalMs: Long = 30_000L): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val appContext = context.applicationContext
                val now = System.currentTimeMillis()
                val newest = list(appContext).firstOrNull()
                if (newest != null && now - newest.createdAt < minIntervalMs) return@withLock false

                val expenses = AppDatabase.getDatabase(appContext).expenseDao().getAllExpenses().first()
                if (expenses.isEmpty()) return@withLock false

                val arr = JSONArray()
                expenses.forEach { arr.put(expenseToJson(it)) }
                val payload = JSONObject().put("version", 1).put("createdAt", now).put("expenses", arr).toString()
                val encrypted = EncryptionHelper.encrypt(payload)
                if (encrypted.isEmpty()) return@withLock false

                File(dir(appContext), "rp_${now}_${expenses.size}.bak").writeText(encrypted)

                list(appContext).drop(MAX_POINTS).forEach { it.file.delete() }
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
    }

    /** Newest first. */
    fun list(context: Context): List<Point> {
        val files = dir(context).listFiles { f -> f.name.startsWith("rp_") && f.name.endsWith(".bak") } ?: return emptyList()
        return files.mapNotNull { f ->
            val parts = f.name.removeSuffix(".bak").split("_")
            val ts = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            val count = parts.getOrNull(2)?.toIntOrNull() ?: 0
            Point(f, ts, count)
        }.sortedByDescending { it.createdAt }
    }

    /**
     * Brings back every bill that is in the restore point but missing now. Never deletes or edits
     * anything that exists today. Returns how many bills were put back.
     */
    suspend fun restoreMissing(context: Context, point: Point): Int = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        // Keep today's state too, so the restore itself can be undone.
        save(appContext, minIntervalMs = 0L)

        val plain = EncryptionHelper.decrypt(point.file.readText())
        if (!plain.startsWith("{")) return@withContext 0
        val arr = JSONObject(plain).getJSONArray("expenses")

        val db = AppDatabase.getDatabase(appContext)
        val expenseDao = db.expenseDao()
        val accountDao = db.accountDao()
        val prefs = appContext.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)

        val existingSigs = expenseDao.getAllExpenses().first()
            .map { HomeViewModel.expenseSignature(it.timestamp, it.amount, it.merchant) }
            .toHashSet()
        val knownAccounts = accountDao.getAllAccounts().first().map { it.name }.toHashSet()
        val tombstones = HomeViewModel.parseTombstoneMap(prefs.getString("deleted_tx_tombstones_json", null))

        var restored = 0
        for (i in 0 until arr.length()) {
            val e = expenseFromJson(arr.getJSONObject(i))
            val sig = HomeViewModel.expenseSignature(e.timestamp, e.amount, e.merchant)
            if (sig in existingSigs) continue

            if (e.accountName !in knownAccounts) {
                accountDao.insert(AccountEntity(name = e.accountName, initialBalance = 0.0))
                knownAccounts.add(e.accountName)
            }
            val newId = expenseDao.insert(e).toInt()
            tombstones.remove(sig)
            HomeViewModel.markRestored(prefs, sig)
            existingSigs.add(sig)
            val saved = e.copy(id = newId)
            RealtimeSyncManager.pushExpense(appContext, saved)
            CloudSyncCoordinator.notifyExpenseSaved(appContext, saved)
            restored++
        }
        prefs.edit()
            .putString("deleted_tx_tombstones_json", HomeViewModel.serializeTombstoneMap(tombstones))
            .apply()
        restored
    }
}
