package com.example.aiexpensetracker.utils

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import java.security.MessageDigest

/**
 * Server-verified redeem codes.
 *
 * Nothing secret ships in the APK any more: the app only knows how to hash what the user types and
 * look up `redeem_codes/<sha256>` in Firebase. The plan (lifetime / N days) lives on the server, a code
 * can only be claimed once (atomic transaction + database rules), and the code list cannot be listed
 * by clients because only the hashed child is readable. Generate codes with `tools/redeem-code-generator.html`.
 */
object RedeemManager {

    sealed class Result {
        object Lifetime : Result()
        data class Days(val days: Long) : Result()
        object Invalid : Result()
        object AlreadyUsed : Result()
        object Unavailable : Result()   // auth / network / rules problem
    }

    private const val DB_URL = "https://ai-expense-tracker-0-default-rtdb.asia-southeast1.firebasedatabase.app/"
    private const val HASH_SALT = "finora-redeem-v1:"

    /** Upper-cases and strips spaces / dashes so "abcd-1234 efgh" == "ABCD1234EFGH". */
    fun normalize(raw: String): String =
        raw.trim().uppercase().replace(Regex("[\\s\\-_]"), "")

    fun hashCode(normalized: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest((HASH_SALT + normalized).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** Callback always runs on the main thread. */
    fun redeem(context: Context, rawCode: String, onResult: (Result) -> Unit) {
        val code = normalize(rawCode)
        if (code.length < 8) { onResult(Result.Invalid); return }
        val appContext = context.applicationContext

        val auth = FirebaseAuth.getInstance()
        val proceed: (String) -> Unit = { uid -> lookupAndClaim(appContext, code, uid, onResult) }
        val existing = auth.currentUser
        if (existing != null) {
            proceed(existing.uid)
        } else {
            auth.signInAnonymously()
                .addOnSuccessListener { r -> r.user?.uid?.let(proceed) ?: onResult(Result.Unavailable) }
                .addOnFailureListener { onResult(Result.Unavailable) }
        }
    }

    private fun lookupAndClaim(context: Context, code: String, uid: String, onResult: (Result) -> Unit) {
        val hash = hashCode(code)
        val ref = FirebaseDatabase.getInstance(DB_URL).getReference("redeem_codes/$hash")
        ref.get()
            .addOnSuccessListener { snap ->
                if (!snap.exists()) { onResult(Result.Invalid); return@addOnSuccessListener }
                val plan = snap.child("plan").getValue(String::class.java) ?: ""
                val days = (snap.child("days").value as? Number)?.toLong() ?: 0L
                if (plan != "LIFETIME" && !(plan == "DAYS" && days > 0L)) { onResult(Result.Invalid); return@addOnSuccessListener }
                val claimedBy = snap.child("claimedBy").getValue(String::class.java)

                // Finish a previous attempt that claimed the code but lost the network before writing the grant.
                if (claimedBy != null) {
                    if (claimedBy == uid) grantAndFinish(context, uid, hash, plan, days, onResult)
                    else onResult(Result.AlreadyUsed)
                    return@addOnSuccessListener
                }

                ref.child("claimedBy").runTransaction(object : Transaction.Handler {
                    override fun doTransaction(currentData: MutableData): Transaction.Result {
                        if (currentData.value != null) return Transaction.abort()
                        currentData.value = uid
                        return Transaction.success(currentData)
                    }

                    override fun onComplete(error: DatabaseError?, committed: Boolean, currentData: DataSnapshot?) {
                        when {
                            error != null -> onResult(Result.Unavailable)
                            !committed -> onResult(Result.AlreadyUsed)
                            else -> grantAndFinish(context, uid, hash, plan, days, onResult)
                        }
                    }
                })
            }
            .addOnFailureListener { onResult(Result.Unavailable) }
    }

    /** Records the entitlement on the server (so it follows the account), then mirrors it locally. */
    private fun grantAndFinish(
        context: Context, uid: String, hash: String, plan: String, days: Long, onResult: (Result) -> Unit
    ) {
        VipSync.writeCodeGrant(uid, hash, plan, days) { ok ->
            if (!ok) { onResult(Result.Unavailable); return@writeCodeGrant }
            VipSync.refresh(context) {
                if (plan == "LIFETIME") onResult(Result.Lifetime) else onResult(Result.Days(days))
            }
        }
    }
}
