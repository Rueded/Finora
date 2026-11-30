package com.example.aiexpensetracker.utils

import android.content.Context
import android.util.Log
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import kotlin.math.abs

/**
 * Runs on the admin "receiver device" only. When a DuitNow / eWallet "money received" notification arrives, it looks for a
 * matching *pending order* (same amount incl. the 1–9 sen suffix, and the buyer's bank name or order reference in the
 * notification text, created within the last 30 minutes) and writes the entitlement grant for that order's uid.
 *
 * Unlike the old flow, raw payment notification text is never uploaded, and a payment can only ever unlock the account
 * that created the matching order.
 */
object VipOrderMatcher {

    private const val DB_URL = "https://ai-expense-tracker-0-default-rtdb.asia-southeast1.firebasedatabase.app/"
    private const val ORDER_TTL_MS = 30L * 60 * 1000
    private const val TAG = "VipOrderMatcher"

    /** True when [amount] looks like a VIP payment: a plan price plus an optional 1–9 sen order suffix. */
    fun looksLikeVipAmount(context: Context, amount: Double): Boolean {
        val cents = amount * 100.0
        return VipConfig.plans(context).any { cents >= it.priceCents - 0.5 && cents <= it.priceCents + 9.5 }
    }

    fun handleIncomingPayment(context: Context, normalizedContent: String, amount: Double) {
        val plans = VipConfig.plans(context)
        val db = FirebaseDatabase.getInstance(DB_URL)
        db.goOnline()
        db.getReference("orders").orderByChild("status").equalTo("pending").get()
            .addOnSuccessListener { snap ->
                val now = System.currentTimeMillis()
                val match = snap.children.mapNotNull { o ->
                    val id = o.key ?: return@mapNotNull null
                    val uid = o.child("uid").getValue(String::class.java) ?: return@mapNotNull null
                    val planId = o.child("plan").getValue(String::class.java) ?: return@mapNotNull null
                    val cents = (o.child("amountCents").value as? Number)?.toInt() ?: return@mapNotNull null
                    val created = (o.child("createdAt").value as? Number)?.toLong() ?: return@mapNotNull null
                    val name = o.child("senderName").getValue(String::class.java).orEmpty()
                    if (now - created > ORDER_TTL_MS || created > now + 60_000L) return@mapNotNull null
                    if (abs(cents / 100.0 - amount) > 0.005) return@mapNotNull null
                    val nameHit = name.length >= 3 && normalizedContent.contains(name)
                    val refHit = normalizedContent.contains(id)
                    if (!nameHit && !refHit) return@mapNotNull null
                    val plan = plans.firstOrNull { it.id == planId } ?: return@mapNotNull null
                    if (cents < plan.priceCents || cents > plan.priceCents + 9) return@mapNotNull null
                    Triple(created, id, uid) to plan
                }.minByOrNull { it.first.first }

                if (match == null) {
                    Log.w(TAG, "No pending order matched a VIP-looking payment of RM $amount")
                    return@addOnSuccessListener
                }
                val (info, plan) = match
                val (_, orderId, uid) = info
                val grant = hashMapOf<String, Any>(
                    "plan" to if (plan.isLifetime) "LIFETIME" else "DAYS",
                    "source" to "payment",
                    "orderId" to orderId,
                    "createdAt" to ServerValue.TIMESTAMP
                )
                if (!plan.isLifetime) grant["days"] = plan.days
                val updates = hashMapOf<String, Any>(
                    "entitlements/$uid/grants/$orderId" to grant,
                    "orders/$orderId/status" to "paid",
                    "orders/$orderId/paidAt" to ServerValue.TIMESTAMP
                )
                db.reference.updateChildren(updates)
                    .addOnSuccessListener { Log.i(TAG, "Order $orderId fulfilled for uid=$uid") }
                    .addOnFailureListener { Log.e(TAG, "Fulfil failed: ${it.message}") }
            }
            .addOnFailureListener { Log.e(TAG, "Order query failed (is this device signed in as admin?): ${it.message}") }
    }
}
