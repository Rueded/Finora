package com.example.aiexpensetracker.network

import android.content.Context
import android.util.Log
import com.example.aiexpensetracker.database.AccountEntity
import com.example.aiexpensetracker.database.AppDatabase
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.database.SubscriptionEntity
import com.example.aiexpensetracker.utils.EncryptionHelper
import com.example.aiexpensetracker.utils.VipSync
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import com.example.aiexpensetracker.widget.FinoraWidgetProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

enum class RealtimeSyncState {
    DISCONNECTED,
    CONNECTING,
    ACTIVE,
    RULES_NEEDED,
    ERROR
}

/**
 * End-to-end encrypted real-time cloud sync over Firebase Realtime Database (`ledger_sync/<uid>`).
 * Every financial entry is AES-v2 encrypted on-device before leaving the phone. When the user is signed
 * into the same Google account on Phone A and Phone B, Firebase pushes updates in <1s over WebSockets
 * even while both phones stay open. Falls back cleanly to Drive sync if RTDB rules are not deployed yet.
 */
object RealtimeSyncManager {

    private const val TAG = "RealtimeSync"
    private const val DB_URL = "https://ai-expense-tracker-0-default-rtdb.asia-southeast1.firebasedatabase.app/"
    private const val PREFS_NAME = "ai_tracker_prefs"
    private const val KEY_TOMBSTONES = "deleted_tx_tombstones_json"
    private const val KEY_LAST_CLOUD_SYNC = "last_cloud_sync_ms"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mergeMutex = Mutex()

    private val _state = MutableStateFlow(RealtimeSyncState.DISCONNECTED)
    val state: StateFlow<RealtimeSyncState> = _state.asStateFlow()

    private val _lastSyncAt = MutableStateFlow(0L)
    val lastSyncAt: StateFlow<Long> = _lastSyncAt.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var activeUid: String? = null
    private var activeListener: ValueEventListener? = null
    private var onRemoteMergeCallback: ((Int) -> Unit)? = null

    fun setOnRemoteMergeCallback(callback: ((Int) -> Unit)?) {
        onRemoteMergeCallback = callback
    }

    private fun db(): FirebaseDatabase = FirebaseDatabase.getInstance(DB_URL)

    private fun linkedUid(): String? {
        val user = FirebaseAuth.getInstance().currentUser ?: return null
        if (!VipSync.isGoogleLinked()) return null
        return user.uid
    }

    fun startListening(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean("demo_mode_enabled", false)) {
            stopListening()
            return
        }
        val uid = linkedUid()
        if (uid == null) {
            stopListening()
            return
        }
        if (activeUid == uid && activeListener != null) return

        stopListening()
        _state.value = RealtimeSyncState.CONNECTING
        _lastError.value = null
        activeUid = uid

        val ref = db().getReference("ledger_sync").child(uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                scope.launch {
                    applyRemoteSnapshot(appCtx, snapshot)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "RTDB listener cancelled: ${error.code} ${error.message}")
                _lastError.value = error.message
                _state.value = if (error.code == DatabaseError.PERMISSION_DENIED) {
                    RealtimeSyncState.RULES_NEEDED
                } else {
                    RealtimeSyncState.ERROR
                }
                activeListener = null
                activeUid = null
            }
        }
        activeListener = listener
        ref.addValueEventListener(listener)
    }

    fun stopListening() {
        val uid = activeUid
        val listener = activeListener
        if (uid != null && listener != null) {
            runCatching { db().getReference("ledger_sync").child(uid).removeEventListener(listener) }
        }
        activeListener = null
        activeUid = null
        if (_state.value != RealtimeSyncState.RULES_NEEDED) {
            _state.value = RealtimeSyncState.DISCONNECTED
        }
    }

    private suspend fun applyRemoteSnapshot(context: Context, snapshot: DataSnapshot) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean("demo_mode_enabled", false)) return

        mergeMutex.withLock {
            try {
                val database = AppDatabase.getDatabase(context)
                val expenseDao = database.expenseDao()
                val accountDao = database.accountDao()
                val subscriptionDao = database.subscriptionDao()

                // 1. Remote tombstones
                val nowMs = System.currentTimeMillis()
                val localTombstones = HomeViewModel.parseTombstoneMap(
                    prefs.getString(KEY_TOMBSTONES, null),
                    nowMs
                )
                val rawRemoteTombstones = mutableMapOf<String, Long>()
                snapshot.child("tombstones").children.forEach { child ->
                    val sig = child.child("sig").getValue(String::class.java)
                    val deletedAt = child.child("deletedAt").getValue(Long::class.java) ?: 0L
                    if (!sig.isNullOrBlank() && deletedAt >= nowMs - HomeViewModel.TOMBSTONE_RETENTION_MS) {
                        rawRemoteTombstones[sig] = deletedAt
                    }
                }
                // A stale delete mark must not kill a bill the user already restored (undo race).
                val remoteTombstones = HomeViewModel.dropSupersededTombstones(prefs, rawRemoteTombstones)
                val mergedTombstones = HomeViewModel.mergeTombstoneMaps(localTombstones, remoteTombstones, nowMs)
                prefs.edit().putString(KEY_TOMBSTONES, HomeViewModel.serializeTombstoneMap(mergedTombstones, nowMs)).apply()

                // 2. Accounts
                val existingAccountsByName = accountDao.getAllAccounts().first().associateBy { it.name }
                snapshot.child("accounts").children.forEach { child ->
                    val payload = child.child("payload").getValue(String::class.java) ?: return@forEach
                    val plain = EncryptionHelper.decrypt(payload)
                    if (!plain.startsWith("{")) return@forEach
                    val obj = JSONObject(plain)
                    val name = obj.optString("name").trim()
                    if (name.isBlank()) return@forEach
                    val initBal = obj.optDouble("initialBalance", 0.0)
                    val existing = existingAccountsByName[name]
                    if (existing == null) {
                        accountDao.insert(AccountEntity(name = name, initialBalance = initBal))
                    } else if (existing.initialBalance == 0.0 && initBal != 0.0) {
                        accountDao.updateInitialBalance(name, initBal)
                    }
                }

                // 3. Delete any local expense in remote tombstones
                val currentExpenses = expenseDao.getAllExpenses().first()
                if (remoteTombstones.isNotEmpty()) {
                    val willDelete = currentExpenses.any {
                        HomeViewModel.expenseSignature(it.timestamp, it.amount, it.merchant) in remoteTombstones
                    }
                    // Keep a copy first, so a bill removed by sync can always be recovered.
                    if (willDelete) com.example.aiexpensetracker.utils.RestorePoints.save(context, 60_000L)
                    currentExpenses.forEach { localExp ->
                        val sig = HomeViewModel.expenseSignature(localExp.timestamp, localExp.amount, localExp.merchant)
                        if (sig in remoteTombstones) {
                            expenseDao.delete(localExp)
                        }
                    }
                }
                val existingBySig = expenseDao.getAllExpenses().first()
                    .filterNot { HomeViewModel.expenseSignature(it.timestamp, it.amount, it.merchant) in mergedTombstones }
                    .associateBy { HomeViewModel.expenseSignature(it.timestamp, it.amount, it.merchant) }
                    .toMutableMap()

                var addedCount = 0
                var updatedCount = 0
                snapshot.child("expenses").children.forEach { child ->
                    val payload = child.child("payload").getValue(String::class.java) ?: return@forEach
                    val plain = EncryptionHelper.decrypt(payload)
                    if (!plain.startsWith("{")) return@forEach
                    val o = JSONObject(plain)
                    val ts = o.optLong("timestamp", 0L)
                    val amt = o.optDouble("amount", 0.0)
                    val merch = o.optString("merchant", "")
                    if (ts <= 0L || merch.isBlank()) return@forEach

                    val sig = HomeViewModel.expenseSignature(ts, amt, merch)
                    if (sig in mergedTombstones) return@forEach

                    val acc = o.optString("accountName", "Cash").ifBlank { "Cash" }
                    val remoteClaimStatus = o.optInt("claimStatus", 0)
                    val remoteType = o.optString("type", "EXPENSE")
                    val remoteCategory = o.optString("category", "Other")
                    val remoteNote = o.optString("note", "")
                    val remoteTarget = if (o.has("targetAccountName") && !o.isNull("targetAccountName")) {
                        o.optString("targetAccountName").takeIf { it.isNotBlank() }
                    } else null

                    val existing = existingBySig[sig]
                    if (existing == null) {
                        if (accountDao.exists(acc) == 0) {
                            accountDao.insert(AccountEntity(name = acc))
                        }
                        var imgPath = if (o.has("imagePath") && !o.isNull("imagePath")) o.optString("imagePath") else null
                        if (!imgPath.isNullOrBlank()) {
                            imgPath = File(context.filesDir, File(imgPath).name).absolutePath
                        } else {
                            imgPath = null
                        }
                        val origAmt = if (o.has("originalAmount") && !o.isNull("originalAmount")) o.optDouble("originalAmount") else null
                        val inserted = ExpenseEntity(
                            amount = amt,
                            type = remoteType,
                            merchant = merch,
                            category = remoteCategory,
                            timestamp = ts,
                            originalText = o.optString("originalText", "Sync"),
                            note = remoteNote,
                            accountName = acc,
                            targetAccountName = remoteTarget,
                            imagePath = imgPath,
                            currency = o.optString("currency", "MYR").ifBlank { "MYR" },
                            originalAmount = origAmt,
                            claimStatus = remoteClaimStatus,
                            recordSource = o.optString("recordSource", "SYNC").ifBlank { "SYNC" }
                        )
                        expenseDao.insert(inserted)
                        existingBySig[sig] = inserted
                        addedCount++
                    } else if (
                        remoteClaimStatus > existing.claimStatus ||
                        (existing.category != remoteCategory && remoteCategory.isNotBlank()) ||
                        (existing.note != remoteNote && remoteNote.isNotBlank()) ||
                        existing.type != remoteType ||
                        existing.targetAccountName != remoteTarget
                    ) {
                        val merged = existing.copy(
                            claimStatus = maxOf(existing.claimStatus, remoteClaimStatus),
                            category = remoteCategory.ifBlank { existing.category },
                            note = if (remoteNote.isNotBlank()) remoteNote else existing.note,
                            type = remoteType,
                            targetAccountName = remoteTarget
                        )
                        expenseDao.update(merged)
                        existingBySig[sig] = merged
                        updatedCount++
                    }
                }

                // 4. Subscriptions
                val existingSubs = subscriptionDao.getAllSubscriptions().first()
                    .map { "${it.merchant}_${it.amount}" }
                    .toHashSet()
                snapshot.child("subscriptions").children.forEach { child ->
                    val payload = child.child("payload").getValue(String::class.java) ?: return@forEach
                    val plain = EncryptionHelper.decrypt(payload)
                    if (!plain.startsWith("{")) return@forEach
                    val o = JSONObject(plain)
                    val merch = o.optString("merchant").trim()
                    val amt = o.optDouble("amount", 0.0)
                    if (merch.isBlank() || amt <= 0.0) return@forEach
                    if ("${merch}_${amt}" !in existingSubs) {
                        subscriptionDao.insert(
                            SubscriptionEntity(
                                merchant = merch,
                                amount = amt,
                                category = o.optString("category", "Other"),
                                billingDate = o.optInt("billingDate", 1).coerceIn(1, 31),
                                accountName = o.optString("accountName", "Cash"),
                                isActive = o.optBoolean("isActive", true)
                            )
                        )
                        existingSubs.add("${merch}_${amt}")
                    }
                }

                val now = System.currentTimeMillis()
                _lastSyncAt.value = now
                prefs.edit().putLong(KEY_LAST_CLOUD_SYNC, now).apply()
                _state.value = RealtimeSyncState.ACTIVE

                if (addedCount > 0 || updatedCount > 0 || remoteTombstones.isNotEmpty()) {
                    FinoraWidgetProvider.requestUpdate(context)
                    onRemoteMergeCallback?.invoke(addedCount)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed merging remote snapshot: ${e.message}", e)
            }
        }
    }

    fun pushExpense(context: Context, expense: ExpenseEntity) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean("demo_mode_enabled", false)) return
        val uid = linkedUid() ?: return
        val sig = HomeViewModel.expenseSignature(expense.timestamp, expense.amount, expense.merchant)
        val key = keyForSignature(sig)
        val encrypted = EncryptionHelper.encrypt(expenseToJson(expense).toString())
        if (encrypted.isBlank()) return

        val ref = db().getReference("ledger_sync").child(uid)
        val updates = hashMapOf<String, Any?>(
            "expenses/$key" to mapOf(
                "payload" to encrypted,
                "updatedAt" to System.currentTimeMillis()
            ),
            "tombstones/$key" to null
        )
        ref.updateChildren(updates)
            .addOnSuccessListener {
                _state.value = RealtimeSyncState.ACTIVE
                _lastSyncAt.value = System.currentTimeMillis()
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "pushExpense failed: ${e.message}")
                if (e.message?.contains("Permission denied", ignoreCase = true) == true) {
                    _state.value = RealtimeSyncState.RULES_NEEDED
                }
            }
    }

    fun pushDeletions(context: Context, expenses: List<ExpenseEntity>) {
        if (expenses.isEmpty()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean("demo_mode_enabled", false)) return
        val uid = linkedUid() ?: return
        val now = System.currentTimeMillis()
        val updates = hashMapOf<String, Any?>()
        expenses.forEach { e ->
            val sig = HomeViewModel.expenseSignature(e.timestamp, e.amount, e.merchant)
            val key = keyForSignature(sig)
            updates["expenses/$key"] = null
            updates["tombstones/$key"] = mapOf(
                "sig" to sig,
                "deletedAt" to now
            )
        }
        db().getReference("ledger_sync").child(uid).updateChildren(updates)
            .addOnSuccessListener {
                _state.value = RealtimeSyncState.ACTIVE
                _lastSyncAt.value = now
            }
            .addOnFailureListener { e ->
                if (e.message?.contains("Permission denied", ignoreCase = true) == true) {
                    _state.value = RealtimeSyncState.RULES_NEEDED
                }
            }
    }

    fun pushAccount(context: Context, account: AccountEntity) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean("demo_mode_enabled", false)) return
        val uid = linkedUid() ?: return
        val key = keyForSignature("acc_${account.name}")
        val o = JSONObject().put("name", account.name).put("initialBalance", account.initialBalance)
        val encrypted = EncryptionHelper.encrypt(o.toString())
        if (encrypted.isBlank()) return
        db().getReference("ledger_sync").child(uid).child("accounts").child(key)
            .setValue(mapOf("payload" to encrypted))
    }

    fun pushSubscription(context: Context, sub: SubscriptionEntity) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean("demo_mode_enabled", false)) return
        val uid = linkedUid() ?: return
        val key = keyForSignature("sub_${sub.merchant}_${sub.amount}")
        val o = JSONObject()
            .put("merchant", sub.merchant)
            .put("amount", sub.amount)
            .put("category", sub.category)
            .put("billingDate", sub.billingDate)
            .put("accountName", sub.accountName)
            .put("isActive", sub.isActive)
        val encrypted = EncryptionHelper.encrypt(o.toString())
        if (encrypted.isBlank()) return
        db().getReference("ledger_sync").child(uid).child("subscriptions").child(key)
            .setValue(mapOf("payload" to encrypted))
    }

    fun pushFullSnapshot(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean("demo_mode_enabled", false)) return
        val uid = linkedUid() ?: return

        scope.launch {
            try {
                val database = AppDatabase.getDatabase(appCtx)
                val expenses = database.expenseDao().getAllExpenses().first()
                val accounts = database.accountDao().getAllAccounts().first()
                val subs = database.subscriptionDao().getAllSubscriptions().first()
                val tombstones = HomeViewModel.parseTombstoneMap(prefs.getString(KEY_TOMBSTONES, null))

                val updates = hashMapOf<String, Any?>()
                val now = System.currentTimeMillis()
                expenses.forEach { e ->
                    val sig = HomeViewModel.expenseSignature(e.timestamp, e.amount, e.merchant)
                    if (sig !in tombstones) {
                        val enc = EncryptionHelper.encrypt(expenseToJson(e).toString())
                        if (enc.isNotBlank()) {
                            updates["expenses/${keyForSignature(sig)}"] = mapOf(
                                "payload" to enc,
                                "updatedAt" to now
                            )
                        }
                    }
                }
                tombstones.forEach { (sig, deletedAt) ->
                    updates["tombstones/${keyForSignature(sig)}"] = mapOf(
                        "sig" to sig,
                        "deletedAt" to deletedAt
                    )
                }
                accounts.forEach { a ->
                    val enc = EncryptionHelper.encrypt(
                        JSONObject().put("name", a.name).put("initialBalance", a.initialBalance).toString()
                    )
                    if (enc.isNotBlank()) {
                        updates["accounts/${keyForSignature("acc_${a.name}")}"] = mapOf("payload" to enc)
                    }
                }
                subs.forEach { s ->
                    val enc = EncryptionHelper.encrypt(
                        JSONObject()
                            .put("merchant", s.merchant)
                            .put("amount", s.amount)
                            .put("category", s.category)
                            .put("billingDate", s.billingDate)
                            .put("accountName", s.accountName)
                            .put("isActive", s.isActive)
                            .toString()
                    )
                    if (enc.isNotBlank()) {
                        updates["subscriptions/${keyForSignature("sub_${s.merchant}_${s.amount}")}"] = mapOf("payload" to enc)
                    }
                }
                if (updates.isNotEmpty()) {
                    db().getReference("ledger_sync").child(uid).updateChildren(updates)
                        .addOnSuccessListener {
                            _state.value = RealtimeSyncState.ACTIVE
                            _lastSyncAt.value = System.currentTimeMillis()
                        }
                        .addOnFailureListener { e ->
                            if (e.message?.contains("Permission denied", ignoreCase = true) == true) {
                                _state.value = RealtimeSyncState.RULES_NEEDED
                            }
                        }
                }
            } catch (e: Exception) {
                Log.w(TAG, "pushFullSnapshot error: ${e.message}")
            }
        }
    }

    private fun expenseToJson(e: ExpenseEntity): JSONObject = JSONObject().apply {
        put("amount", e.amount)
        put("type", e.type)
        put("merchant", e.merchant)
        put("category", e.category)
        put("timestamp", e.timestamp)
        put("originalText", e.originalText)
        put("note", e.note)
        put("accountName", e.accountName)
        if (e.targetAccountName != null) put("targetAccountName", e.targetAccountName)
        if (e.imagePath != null) put("imagePath", File(e.imagePath).name)
        put("currency", e.currency)
        if (e.originalAmount != null) put("originalAmount", e.originalAmount)
        put("claimStatus", e.claimStatus)
        put("recordSource", e.recordSource)
    }

    /** Hashes an arbitrary signature into a 24-char hex string safe for Firebase RTDB node keys. */
    fun keyForSignature(signature: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(signature.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(24)
        for (i in 0 until 12) {
            sb.append(String.format("%02x", digest[i].toInt() and 0xFF))
        }
        return sb.toString()
    }

    fun isSafeRtdbKey(key: String): Boolean =
        key.isNotBlank() && !key.contains(Regex("[.#$\\[\\]/]"))
}
