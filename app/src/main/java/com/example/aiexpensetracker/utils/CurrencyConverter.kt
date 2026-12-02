package com.example.aiexpensetracker.utils

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

object CurrencyConverter {
    private const val PREFS_NAME = "finora_currency_rates"
    private const val KEY_RATES_JSON = "rates_to_myr_json"
    private const val KEY_LAST_FETCH_MS = "last_fetch_ms"
    private const val REFRESH_INTERVAL_MS = 24 * 60 * 60 * 1000L
    private const val API_URL = "https://open.er-api.com/v6/latest/MYR"

    val SUPPORTED_CURRENCIES = listOf(
        "MYR", "SGD", "USD", "CNY", "THB", "EUR", "GBP", "JPY", "AUD", "IDR"
    )

    // Value of 1 unit of foreign currency in MYR
    val DEFAULT_RATES_TO_MYR: Map<String, Double> = mapOf(
        "MYR" to 1.0,
        "SGD" to 3.30,
        "USD" to 4.42,
        "CNY" to 0.61,
        "RMB" to 0.61,
        "THB" to 0.13,
        "EUR" to 4.80,
        "GBP" to 5.65,
        "JPY" to 0.029,
        "AUD" to 2.88,
        "IDR" to 0.00028,
        "HKD" to 0.57,
        "TWD" to 0.136,
        "KRW" to 0.0031,
        "VND" to 0.000175
    )

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun normalizeCurrency(raw: String?): String {
        val cleaned = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
        return when (cleaned) {
            "", "RM", "MYR" -> "MYR"
            "S$", "SGD" -> "SGD"
            "US$", "$", "USD" -> "USD"
            "RMB", "CNY", "CNH", "¥", "￥" -> "CNY"
            "THB", "฿", "BAHT" -> "THB"
            "EUR", "€" -> "EUR"
            "GBP", "£" -> "GBP"
            "JPY" -> "JPY"
            "A$", "AUD" -> "AUD"
            "RP", "IDR" -> "IDR"
            "HK$", "HKD" -> "HKD"
            "NT$", "TWD" -> "TWD"
            "₩", "KRW" -> "KRW"
            "₫", "VND" -> "VND"
            else -> if (cleaned.length == 3 && cleaned.all { it.isLetter() }) cleaned else "MYR"
        }
    }

    fun convertToMyr(
        amount: Double,
        currencyCode: String,
        ratesToMyr: Map<String, Double> = DEFAULT_RATES_TO_MYR
    ): Double {
        if (amount <= 0.0) return 0.0
        val code = normalizeCurrency(currencyCode)
        if (code == "MYR") return ((amount * 100.0).roundToLong()) / 100.0
        val rate = ratesToMyr[code] ?: DEFAULT_RATES_TO_MYR[code] ?: 1.0
        return ((amount * rate * 100.0).roundToLong()) / 100.0
    }

    fun getRateToMyr(
        currencyCode: String,
        ratesToMyr: Map<String, Double> = DEFAULT_RATES_TO_MYR
    ): Double {
        val code = normalizeCurrency(currencyCode)
        if (code == "MYR") return 1.0
        return ratesToMyr[code] ?: DEFAULT_RATES_TO_MYR[code] ?: 1.0
    }

    fun convertFromMyr(
        myrAmount: Double,
        targetCurrency: String,
        ratesToMyr: Map<String, Double> = DEFAULT_RATES_TO_MYR
    ): Double {
        val code = normalizeCurrency(targetCurrency)
        if (code == "MYR") return ((myrAmount * 100.0).roundToLong()) / 100.0
        val rate = getRateToMyr(code, ratesToMyr).takeIf { it > 0.0 } ?: 1.0
        return (((myrAmount / rate) * 100.0).roundToLong()) / 100.0
    }

    fun getCachedRates(context: Context): Map<String, Double> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawJson = prefs.getString(KEY_RATES_JSON, null) ?: return DEFAULT_RATES_TO_MYR
        return try {
            val obj = JSONObject(rawJson)
            val merged = DEFAULT_RATES_TO_MYR.toMutableMap()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optDouble(key, 0.0)
                if (value > 0.0) merged[key] = value
            }
            merged
        } catch (_: Exception) {
            DEFAULT_RATES_TO_MYR
        }
    }

    suspend fun refreshRatesIfStale(context: Context, force: Boolean = false): Map<String, Double> =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastFetch = prefs.getLong(KEY_LAST_FETCH_MS, 0L)
            val now = System.currentTimeMillis()
            if (!force && now - lastFetch < REFRESH_INTERVAL_MS && prefs.contains(KEY_RATES_JSON)) {
                return@withContext getCachedRates(context)
            }

            try {
                val request = Request.Builder().url(API_URL).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext getCachedRates(context)
                    val body = response.body?.string().orEmpty()
                    val root = JSONObject(body)
                    val apiRates = root.optJSONObject("rates") ?: return@withContext getCachedRates(context)
                    val converted = JSONObject()
                    converted.put("MYR", 1.0)
                    val keys = apiRates.keys()
                    while (keys.hasNext()) {
                        val code = keys.next()
                        val perMyr = apiRates.optDouble(code, 0.0)
                        // API returns 1 MYR = X foreign, so 1 foreign = 1/X MYR
                        if (perMyr > 0.0) {
                            converted.put(code, 1.0 / perMyr)
                        }
                    }
                    prefs.edit()
                        .putString(KEY_RATES_JSON, converted.toString())
                        .putLong(KEY_LAST_FETCH_MS, now)
                        .apply()
                }
            } catch (_: Exception) {
                // Keep cached/fallback rates offline
            }
            getCachedRates(context)
        }
}
