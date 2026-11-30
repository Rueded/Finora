package com.example.aiexpensetracker.utils

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.example.aiexpensetracker.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Server-side VIP entitlements.
 *
 * Every purchase or redeemed code becomes an immutable "grant" under `entitlements/<uid>/grants/<id>`.
 * Grants can only be written by the admin receiver device (verified payment) or, for redeem codes, by rules that
 * check the code was really claimed by that uid. The app derives "am I VIP?" from the grants, so entitlements
 * survive reinstalls / new phones once the account is bound to Google.
 */
object VipSync {

    private const val DB_URL = "https://ai-expense-tracker-0-default-rtdb.asia-southeast1.firebasedatabase.app/"
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val ORDER_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    data class Grant(val id: String, val plan: String, val days: Long, val createdAt: Long)
    data class Entitlement(val lifetime: Boolean, val expiresAt: Long)
    data class Order(val id: String, val planId: String, val amountCents: Int) {
        val amountLabel: String get() = "RM " + String.format(java.util.Locale.US, "%.2f", amountCents / 100.0)
    }

    private fun db() = FirebaseDatabase.getInstance(DB_URL)

    // ---------------------------------------------------------------- pure logic (unit-testable)

    /** Folds grants in chronological order: each timed grant extends from the later of "now-ish" and the previous expiry. */
    fun compute(grants: List<Grant>): Entitlement {
        var expiry = 0L
        var lifetime = false
        grants.sortedBy { it.createdAt }.forEach { g ->
            if (g.plan == "LIFETIME") {
                lifetime = true
            } else if (g.days > 0) {
                expiry = maxOf(expiry, g.createdAt) + g.days * DAY_MS
            }
        }
        return Entitlement(lifetime, expiry)
    }

    fun normalizeSenderName(raw: String): String =
        raw.trim().uppercase().replace(Regex("\\s+"), "")

    // ---------------------------------------------------------------- auth

    fun currentUid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    fun isGoogleLinked(): Boolean =
        FirebaseAuth.getInstance().currentUser?.providerData?.any { it.providerId == "google.com" } == true

    fun linkedEmail(): String? =
        FirebaseAuth.getInstance().currentUser?.providerData?.firstOrNull { it.providerId == "google.com" }?.email

    /** Calls [onReady] with a uid, creating an anonymous account when nobody is signed in yet (null = failed). */
    fun ensureUid(onReady: (String?) -> Unit) {
        val auth = FirebaseAuth.getInstance()
        val existing = auth.currentUser
        if (existing != null) { onReady(existing.uid); return }
        auth.signInAnonymously()
            .addOnSuccessListener { onReady(it.user?.uid) }
            .addOnFailureListener { onReady(null) }
    }

    /**
     * Binds the current (anonymous) account to a Google account so VIP follows the user across reinstalls.
     * If that Google account is already linked to an older install, we simply sign in to it ("restore").
     * [onResult] gets (email, null) on success or (null, message) on failure, always on the main thread.
     */
    fun signInWithGoogle(activity: Activity, scope: CoroutineScope, onResult: (String?, String?) -> Unit) {
        scope.launch {
            try {
                val webClientId = activity.getString(R.string.default_web_client_id)
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
                    .build()
                val cred = CredentialManager.create(activity).getCredential(activity, request).credential
                if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    onResult(null, "No Google credential returned"); return@launch
                }
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val firebaseCred = GoogleAuthProvider.getCredential(idToken, null)
                val auth = FirebaseAuth.getInstance()
                val user = auth.currentUser
                val finish: () -> Unit = { onResult(linkedEmail() ?: auth.currentUser?.email ?: "Google", null) }
                val signIn: () -> Unit = {
                    auth.signInWithCredential(firebaseCred)
                        .addOnSuccessListener { finish() }
                        .addOnFailureListener { e -> onResult(null, e.message ?: e.toString()) }
                }
                if (user != null && user.isAnonymous) {
                    user.linkWithCredential(firebaseCred)
                        .addOnSuccessListener { finish() }
                        .addOnFailureListener { e ->
                            if (e is FirebaseAuthUserCollisionException) signIn()
                            else onResult(null, e.message ?: e.toString())
                        }
                } else {
                    signIn()
                }
            } catch (e: Exception) {
                onResult(null, e.message ?: e.toString())
            }
        }
    }

    // ---------------------------------------------------------------- entitlement sync

    /** Applies a server entitlement to the local cache. Local (legacy) VIP is never downgraded. */
    private fun apply(context: Context, e: Entitlement) {
        if (e.lifetime) VipUtils.grantLifetime(context)
        if (e.expiresAt > VipUtils.getVipExpiryTime(context)) VipUtils.setExpiry(context, e.expiresAt)
    }

    private fun parseGrants(snap: DataSnapshot): List<Grant> = snap.children.mapNotNull { c ->
        val plan = c.child("plan").getValue(String::class.java) ?: return@mapNotNull null
        val days = (c.child("days").value as? Number)?.toLong() ?: 0L
        val createdAt = (c.child("createdAt").value as? Number)?.toLong() ?: return@mapNotNull null
        Grant(c.key ?: return@mapNotNull null, plan, days, createdAt)
    }

    /** One-shot sync. Does nothing when nobody is signed in (legacy / free users are never forced to create an account). */
    fun refresh(context: Context, onDone: ((Boolean) -> Unit)? = null) {
        val uid = currentUid()
        if (uid == null) { onDone?.invoke(false); return }
        val app = context.applicationContext
        db().getReference("entitlements/$uid/grants").get()
            .addOnSuccessListener { snap ->
                apply(app, compute(parseGrants(snap)))
                onDone?.invoke(true)
            }
            .addOnFailureListener { onDone?.invoke(false) }
    }

    /** Live listener used while the VIP screen is open. Returns a function that removes it. */
    fun listen(context: Context, uid: String, onChanged: () -> Unit): () -> Unit {
        val app = context.applicationContext
        val ref = db().getReference("entitlements/$uid/grants")
        val l = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                apply(app, compute(parseGrants(snapshot)))
                onChanged()
            }
            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(l)
        return { ref.removeEventListener(l) }
    }

    /** Writes the grant for a redeem code. The database rules verify the code was claimed by [uid]. */
    fun writeCodeGrant(uid: String, codeHash: String, plan: String, days: Long, onDone: (Boolean) -> Unit) {
        val data = hashMapOf<String, Any>(
            "plan" to plan,
            "source" to "code",
            "createdAt" to ServerValue.TIMESTAMP
        )
        if (plan != "LIFETIME") data["days"] = days
        db().getReference("entitlements/$uid/grants/$codeHash").setValue(data)
            .addOnSuccessListener { onDone(true) }
            .addOnFailureListener { onDone(false) }
    }

    // ---------------------------------------------------------------- DuitNow orders

    /**
     * Creates a pending order. The amount carries a random 1–9 sen suffix so concurrent buyers of the same plan can
     * be told apart; the receiver device matches amount + sender name, and the rules cap the suffix server-side.
     */
    fun createOrder(plan: VipPlan, senderName: String, onResult: (Order?) -> Unit) {
        ensureUid { uid ->
            if (uid == null) { onResult(null); return@ensureUid }
            fun attempt(left: Int) {
                if (left <= 0) { onResult(null); return }
                val id = "FN" + (1..6).map { ORDER_ALPHABET.random() }.joinToString("")
                val cents = plan.priceCents + (1..9).random()
                val data = hashMapOf<String, Any>(
                    "uid" to uid,
                    "plan" to plan.id,
                    "amountCents" to cents,
                    "senderName" to normalizeSenderName(senderName),
                    "createdAt" to ServerValue.TIMESTAMP,
                    "status" to "pending"
                )
                db().getReference("orders/$id").setValue(data)
                    .addOnSuccessListener { onResult(Order(id, plan.id, cents)) }
                    .addOnFailureListener { attempt(left - 1) }
            }
            attempt(3)
        }
    }
}
