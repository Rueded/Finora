package com.example.aiexpensetracker.utils

import android.content.Context
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.FirebaseDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** One purchasable VIP plan. `days <= 0` means lifetime. Prices are in sen (cents) to avoid float errors. */
data class VipPlan(
    val id: String,
    val priceCents: Int,
    val days: Int,
    val title: String? = null,
    val bestValue: Boolean = false
) {
    val isLifetime: Boolean get() = days <= 0
    val priceLabel: String get() = "RM " + String.format(Locale.US, "%.2f", priceCents / 100.0)
}

/**
 * Remote-configurable pricing, plans and free AI quota (`app_config/vip` in Firebase, public read / admin write).
 * Built-in defaults are used until the first successful fetch or when the device is offline, so changing a price
 * or the free daily quota no longer needs an app release.
 */
object VipConfig {

    private const val PREFS_NAME = "ai_tracker_prefs"
    private const val KEY_JSON = "vip_config_json"
    private const val DB_URL = "https://ai-expense-tracker-0-default-rtdb.asia-southeast1.firebasedatabase.app/"

    const val DEFAULT_FREE_QUOTA = 5

    val DEFAULT_PLANS = listOf(
        VipPlan("monthly", 990, 30),
        VipPlan("yearly", 8990, 365, bestValue = true),
        VipPlan("lifetime", 19900, 0)
    )

    data class Snapshot(
        val plans: List<VipPlan>,
        val freeDailyQuota: Int,
        val promoText: String?
    )

    fun current(context: Context): Snapshot {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_JSON, null)
        if (raw.isNullOrBlank()) return Snapshot(DEFAULT_PLANS, DEFAULT_FREE_QUOTA, null)
        return try {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("plans") ?: JSONArray()
            val plans = (0 until arr.length()).mapNotNull { i ->
                val p = arr.optJSONObject(i) ?: return@mapNotNull null
                val price = p.optInt("priceCents", -1)
                if (price <= 0) return@mapNotNull null
                VipPlan(
                    id = p.optString("id"),
                    priceCents = price,
                    days = p.optInt("days", 0),
                    title = p.optString("title").takeIf { it.isNotBlank() },
                    bestValue = p.optBoolean("bestValue", false)
                )
            }.filter { it.id.isNotBlank() }
            Snapshot(
                plans = plans.ifEmpty { DEFAULT_PLANS },
                freeDailyQuota = obj.optInt("freeDailyQuota", DEFAULT_FREE_QUOTA).coerceIn(0, 1000),
                promoText = obj.optString("promoText").takeIf { it.isNotBlank() }
            )
        } catch (_: Exception) {
            Snapshot(DEFAULT_PLANS, DEFAULT_FREE_QUOTA, null)
        }
    }

    fun plans(context: Context): List<VipPlan> = current(context).plans
    fun freeDailyQuota(context: Context): Int = current(context).freeDailyQuota

    /** Fetches `app_config/vip` once and caches it. Safe to call often; failures are ignored. */
    fun refresh(context: Context, onDone: (() -> Unit)? = null) {
        val app = context.applicationContext
        try {
            FirebaseDatabase.getInstance(DB_URL).getReference("app_config/vip").get()
                .addOnSuccessListener { snap ->
                    toJson(snap)?.let { json ->
                        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .edit().putString(KEY_JSON, json).apply()
                    }
                    onDone?.invoke()
                }
                .addOnFailureListener { onDone?.invoke() }
        } catch (_: Exception) {
            onDone?.invoke()
        }
    }

    private fun toJson(snap: DataSnapshot): String? {
        if (!snap.exists()) return null
        val plansSnap = snap.child("plans")
        val plans = plansSnap.children.mapIndexedNotNull { index, p ->
            val id = p.key ?: return@mapIndexedNotNull null
            val price = (p.child("priceCents").value as? Number)?.toInt() ?: return@mapIndexedNotNull null
            if (price <= 0) return@mapIndexedNotNull null
            val sort = (p.child("sort").value as? Number)?.toInt() ?: index
            sort to JSONObject().apply {
                put("id", id)
                put("priceCents", price)
                put("days", (p.child("days").value as? Number)?.toInt() ?: 0)
                p.child("title").getValue(String::class.java)?.let { put("title", it) }
                put("bestValue", p.child("bestValue").getValue(Boolean::class.java) ?: false)
            }
        }.sortedBy { it.first }.map { it.second }
        if (plans.isEmpty()) return null
        return JSONObject().apply {
            put("plans", JSONArray(plans))
            put("freeDailyQuota", (snap.child("freeDailyQuota").value as? Number)?.toInt() ?: DEFAULT_FREE_QUOTA)
            snap.child("promoText").getValue(String::class.java)?.let { put("promoText", it) }
        }.toString()
    }
}
