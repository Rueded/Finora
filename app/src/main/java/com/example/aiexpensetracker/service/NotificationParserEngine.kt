package com.example.aiexpensetracker.service

import java.util.Locale

/**
 * Pure-Kotlin notification parsing, filtering, deduplication, and fast-path extraction engine.
 * Kept free of Android framework dependencies so every bank/e-wallet rule can be unit-tested on JVM.
 */
object NotificationParserEngine {

    enum class FilterStatus {
        SENSITIVE_OTP,
        EXACT_MATCH,
        SEND_TO_AI,
        DROP_NO_CURRENCY,
        DROP_FAILED_TX,
        DROP_PROMO
    }

    data class ExactMatchResult(
        val amount: Double,
        val merchant: String,
        val type: String, // "EXPENSE" or "INCOME"
        val categoryHint: String,
        val currency: String = "MYR"
    )

    data class PreFilterResult(
        val status: FilterStatus,
        val reason: String,
        val exactMatch: ExactMatchResult? = null
    )

    private val SENSITIVE_WORD_REGEX = Regex(
        """\b(tac|otp|passcode|pin\s*code|verification\s*code|auth(?:entication)?\s*code|security\s*code|one[-\s]?time\s*password|kod\s*pengesahan)\b|验证码|驗證碼|动态码|校验码""",
        RegexOption.IGNORE_CASE
    )

    private val LOGIN_ALERT_REGEX = Regex(
        """\b(new\s*login|login\s*attempt|logged\s*in|log\s*masuk|unrecogni[sz]ed\s*device)\b|登录提醒|登入通知""",
        RegexOption.IGNORE_CASE
    )

    private val COMPLETED_TX_VERB_REGEX = Regex(
        """\b(paid|payment|deducted|debited|credited|transferred|transfer\s+to|received|spent|purchase|charged|reloaded|topped\s*up|bayar|dibayar|pembayaran|diterima|dikreditkan|dipindahkan)\b|支付|付款|扣款|转账|入账|收到|收款|消费|刷卡|退款""",
        RegexOption.IGNORE_CASE
    )

    private val FAILED_TX_REGEX = Regex(
        """\b(unsuccessful|failed|declined|rejected|insufficient\s+(?:funds|balance)|gagal|tidak\s+berjaya|ditolak)\b|交易失败|付款失败|扣款失败|余额不足|已拒绝""",
        RegexOption.IGNORE_CASE
    )

    private val OBVIOUS_AD_PHRASES = listOf(
        "tap to redeem", "claim your", "coverage up to", "protect your",
        "free for", "limited time offer", "win up to", "stand a chance",
        "领取奖励", "点击领取", "限时优惠", "保障最高", "保额最高", "抽奖", "立减券"
    )

    private val CURRENCY_REGEX = Regex(
        """(?:rm|myr|sgd|usd|cny|rmb|eur|gbp|thb|idr|aud|jpy|s\$|us\$|hk\$)\s*\d|\d[\d,]*(?:\.\d{1,2})?\s*(?:rm|myr|令吉|马币|ringgit|sen)|[$¥€£]\s*\d""",
        RegexOption.IGNORE_CASE
    )

    private val INCOME_KEYWORDS = listOf(
        "received", "credited", "inward", "to you", "funds received",
        "into your account", "diterima", "dikreditkan", "masuk", "refund",
        "收款", "入账", "收到", "退款"
    )

    private val EXPENSE_KEYWORDS = listOf(
        "you've transferred", "transferred to", "paid", "spent", "deducted",
        "debited", "payment to", "purchase", "charged", "bayar", "dibayar",
        "付款", "转出", "支付", "扣款", "消费", "刷卡"
    )

    private data class SignatureRule(
        val regex: Regex,
        val type: String,
        val currencyGroup: Int,
        val amountGroup: Int,
        val merchantGroup: Int?,
        val defaultMerchant: String = "Unknown"
    )

    private const val CUR = """(RM|MYR|SGD|USD|CNY|RMB|EUR|GBP|THB|IDR|AUD|JPY|S\$|US\$)"""
    private const val AMT = """(\d{1,3}(?:,\d{3})*\.\d{2}|\d+\.\d{2})"""

    private val EXACT_RULES = listOf(
        // TNG eWallet / Multi-currency outgoing
        SignatureRule(
            Regex("""Payment of $CUR\s?$AMT to (.+?) (?:is )?successful""", RegexOption.IGNORE_CASE),
            type = "EXPENSE", currencyGroup = 1, amountGroup = 2, merchantGroup = 3
        ),
        SignatureRule(
            Regex("""You(?:'ve| have)? paid $CUR\s?$AMT to (.+?)(?:\.|!| via| on|$)""", RegexOption.IGNORE_CASE),
            type = "EXPENSE", currencyGroup = 1, amountGroup = 2, merchantGroup = 3
        ),
        // TNG eWallet / DuitNow incoming
        SignatureRule(
            Regex("""You(?:'ve| have)? received $CUR\s?$AMT from (.+?)(?:\.| The funds| into| on|$)""", RegexOption.IGNORE_CASE),
            type = "INCOME", currencyGroup = 1, amountGroup = 2, merchantGroup = 3
        ),
        SignatureRule(
            Regex("""(.+?) has transferred $CUR\s?$AMT to you""", RegexOption.IGNORE_CASE),
            type = "INCOME", currencyGroup = 2, amountGroup = 3, merchantGroup = 1
        ),
        SignatureRule(
            Regex("""(?:Reload|Top[- ]?up) of $CUR\s?$AMT (?:is )?successful""", RegexOption.IGNORE_CASE),
            type = "INCOME", currencyGroup = 1, amountGroup = 2, merchantGroup = null, defaultMerchant = "Wallet Reload"
        ),
        // GrabPay
        SignatureRule(
            Regex("""Paid $CUR\s?$AMT to (.+?)(?:\.|!| via| on|$)""", RegexOption.IGNORE_CASE),
            type = "EXPENSE", currencyGroup = 1, amountGroup = 2, merchantGroup = 3
        ),
        // ShopeePay
        SignatureRule(
            Regex("""You paid $CUR\s?$AMT to (.+)""", RegexOption.IGNORE_CASE),
            type = "EXPENSE", currencyGroup = 1, amountGroup = 2, merchantGroup = 3
        ),
        // Maybank / MAE
        SignatureRule(
            Regex("""$CUR\s?$AMT was transferred to (.+?)(?:\.| on|$)""", RegexOption.IGNORE_CASE),
            type = "EXPENSE", currencyGroup = 1, amountGroup = 2, merchantGroup = 3
        ),
        SignatureRule(
            Regex("""$CUR\s?$AMT was deducted from (.+?)(?:\.| on|$)""", RegexOption.IGNORE_CASE),
            type = "EXPENSE", currencyGroup = 1, amountGroup = 2, merchantGroup = 3
        ),
        SignatureRule(
            Regex("""$CUR\s?$AMT (?:was )?credited (?:to|into) your account(?: from (.+?))?(?:\.| on|$)""", RegexOption.IGNORE_CASE),
            type = "INCOME", currencyGroup = 1, amountGroup = 2, merchantGroup = 3, defaultMerchant = "Bank Credit"
        ),
        // CIMB OCTO / Clicks
        SignatureRule(
            Regex("""Transfer to (.+?) of $CUR\s?$AMT is successful""", RegexOption.IGNORE_CASE),
            type = "EXPENSE", currencyGroup = 2, amountGroup = 3, merchantGroup = 1
        ),
        SignatureRule(
            Regex("""DuitNow(?: QR)? payment of $CUR\s?$AMT to (.+?) (?:is )?successful""", RegexOption.IGNORE_CASE),
            type = "EXPENSE", currencyGroup = 1, amountGroup = 2, merchantGroup = 3
        ),
        // GXBank / AEON / Wise / Card spend (supports foreign currency)
        SignatureRule(
            Regex("""(?:You spent|Card purchase of|Debit transaction of|Credit transaction of) $CUR\s?$AMT at (.+?)(?:\.| on| using|$)""", RegexOption.IGNORE_CASE),
            type = "EXPENSE", currencyGroup = 1, amountGroup = 2, merchantGroup = 3
        ),
        SignatureRule(
            Regex("""$CUR\s?$AMT spent at (.+?)(?:\.| with| on|$)""", RegexOption.IGNORE_CASE),
            type = "EXPENSE", currencyGroup = 1, amountGroup = 2, merchantGroup = 3
        )
    )

    /**
     * Chooses the richest body string from notification extras so truncated `EXTRA_TEXT`
     * never hides amounts or merchant names that exist in `EXTRA_BIG_TEXT` or `EXTRA_TEXT_LINES`.
     */
    fun selectBestBody(
        extraText: String?,
        extraBigText: String?,
        extraSummaryText: String?,
        extraSubText: String?,
        textLines: List<String>?,
        tickerText: String?
    ): String {
        val candidates = buildList {
            if (!extraBigText.isNullOrBlank()) add(extraBigText.trim())
            if (!extraText.isNullOrBlank()) add(extraText.trim())
            if (!textLines.isNullOrEmpty()) {
                val joined = textLines.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" | ")
                if (joined.isNotBlank()) add(joined)
            }
            if (!extraSubText.isNullOrBlank()) add(extraSubText.trim())
            if (!extraSummaryText.isNullOrBlank()) add(extraSummaryText.trim())
            if (!tickerText.isNullOrBlank()) add(tickerText.trim())
        }
        if (candidates.isEmpty()) return ""
        // Prefer candidates that contain currency AND are longest; otherwise just longest.
        return candidates.maxWithOrNull(
            compareBy<String> { CURRENCY_REGEX.containsMatchIn(it) }
                .thenBy { it.length }
        ).orEmpty()
    }

    /**
     * Word-boundary sensitive filter. Does NOT falsely reject words like "contact" or "QR code".
     */
    fun isSensitive(title: String, text: String): Boolean {
        val combined = "$title $text"
        if (SENSITIVE_WORD_REGEX.containsMatchIn(combined)) {
            return true
        }
        // Block login alerts unless the message also clearly reports an actual money movement.
        if (LOGIN_ALERT_REGEX.containsMatchIn(combined) && !COMPLETED_TX_VERB_REGEX.containsMatchIn(combined)) {
            return true
        }
        return false
    }

    fun tryExactMatch(combinedRawText: String): ExactMatchResult? {
        val normalized = combinedRawText.replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()
        for (rule in EXACT_RULES) {
            val match = rule.regex.find(normalized) ?: continue
            val amountRaw = match.groupValues.getOrNull(rule.amountGroup)?.replace(",", "") ?: continue
            val amount = amountRaw.toDoubleOrNull() ?: continue
            if (amount <= 0.0) continue

            val rawCurrency = match.groupValues.getOrNull(rule.currencyGroup)?.trim()?.uppercase(Locale.ROOT).orEmpty()
            val currency = when (rawCurrency) {
                "", "RM", "MYR" -> "MYR"
                "S$", "SGD" -> "SGD"
                "US$", "USD" -> "USD"
                "RMB", "CNY" -> "CNY"
                else -> rawCurrency
            }

            val rawMerchant = rule.merchantGroup?.let { idx ->
                match.groupValues.getOrNull(idx)
            }.orEmpty()
            val cleanedMerchant = cleanMerchantName(rawMerchant).ifBlank { rule.defaultMerchant }
            val category = inferLocalCategory(cleanedMerchant, normalized, rule.type)

            return ExactMatchResult(
                amount = amount,
                merchant = cleanedMerchant,
                type = rule.type,
                categoryHint = category,
                currency = currency
            )
        }
        return null
    }

    fun evaluate(title: String, text: String): PreFilterResult {
        if (isSensitive(title, text)) {
            return PreFilterResult(FilterStatus.SENSITIVE_OTP, "Sensitive OTP/TAC or login alert")
        }

        val combined = "$title $text".replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()
        val exact = tryExactMatch(combined)
        if (exact != null) {
            return PreFilterResult(FilterStatus.EXACT_MATCH, "Matched local bank/wallet template", exact)
        }

        if (!CURRENCY_REGEX.containsMatchIn(combined)) {
            return PreFilterResult(FilterStatus.DROP_NO_CURRENCY, "No currency or amount detected")
        }

        if (FAILED_TX_REGEX.containsMatchIn(combined)) {
            return PreFilterResult(FilterStatus.DROP_FAILED_TX, "Transaction failed or declined")
        }

        val lower = combined.lowercase(Locale.ROOT)
        val hasCompletedVerb = COMPLETED_TX_VERB_REGEX.containsMatchIn(combined)
        if (!hasCompletedVerb && OBVIOUS_AD_PHRASES.any { lower.contains(it) }) {
            return PreFilterResult(FilterStatus.DROP_PROMO, "Promotional or marketing message")
        }

        return PreFilterResult(FilterStatus.SEND_TO_AI, "Passed local pre-filter")
    }

    fun determineType(combined: String): String {
        val lower = combined.lowercase(Locale.ROOT)
        val hasIncome = INCOME_KEYWORDS.any { lower.contains(it) }
        val hasExpense = EXPENSE_KEYWORDS.any { lower.contains(it) }
        return when {
            hasIncome && !hasExpense -> "INCOME"
            hasExpense -> "EXPENSE"
            hasIncome -> "INCOME"
            else -> "EXPENSE"
        }
    }

    fun cleanMerchantName(raw: String): String {
        var cleaned = raw.trim()
            .replace(Regex("""\s+(?:via|using|on|at)\s+(?:DuitNow|FPX|JomPAY|MAE|QR|PayWave).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+on\s+\d{1,2}\s+[A-Za-z]{3,9}(?:\s+\d{2,4})?.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[.!?,;:]+$"""), "")
            .trim()
        // Strip trailing account mask noise if entire name isn't just a mask
        if (cleaned.length > 48) {
            cleaned = cleaned.take(48).trim()
        }
        return cleaned
    }

    fun inferLocalCategory(merchant: String, rawText: String, type: String): String {
        if (type == "INCOME") {
            val lower = "$merchant $rawText".lowercase(Locale.ROOT)
            return when {
                lower.contains("salary") || lower.contains("payroll") || lower.contains("gaji") -> "Salary"
                lower.contains("bonus") -> "Bonus"
                lower.contains("allowance") || lower.contains("elaun") -> "Allowance"
                lower.contains("dividend") || lower.contains("interest") || lower.contains("profit") -> "Investment"
                else -> "Other"
            }
        }
        val lower = "$merchant $rawText".lowercase(Locale.ROOT)
        return when {
            listOf("food", "mamak", "kopi", "coffee", "cafe", "tea", "boba", "starbucks", "zus", "chicha",
                "mcd", "mcdonald", "kfc", "pizza", "grabfood", "foodpanda", "shopeefood", "restaurant",
                "restoran", "bakery", "nasi", "tea live", "tealive", "mixue", "familymart", "7-eleven",
                "99 speedmart", "oriental").any { lower.contains(it) } -> "Food"

            listOf("grab", "mrt", "lrt", "rapid", "petronas", "shell", "caltex", "bhp", "petron",
                "setel", "toll", "rfid", "plus", "parking", "park", "airasia", "ktm", "erl").any { lower.contains(it) } -> "Transport"

            listOf("shopee", "lazada", "uniqlo", "ikea", "mr diy", "mr.diy", "aeon", "lotus", "mydin",
                "jaya grocer", "village grocer", "apple", "taobao", "tiktok", "decathlon").any { lower.contains(it) } -> "Shopping"

            listOf("netflix", "spotify", "youtube", "disney", "cinema", "tgv", "gsc", "steam",
                "playstation", "nintendo", "bilibili", "iqiyi").any { lower.contains(it) } -> "Entertainment"

            listOf("clinic", "klinik", "hospital", "pharmacy", "farmasi", "watsons", "guardian",
                "caring", "dental", "doctor").any { lower.contains(it) } -> "Medical"

            listOf("tnb", "tenaga", "syabas", "air selangor", "unifi", "tm ", "maxis", "celcom",
                "digi", "umobile", "yes", "astro", "water", "electric", "indah water").any { lower.contains(it) } -> "Home"

            else -> "Other"
        }
    }

    /**
     * Maps all supported Malaysian & global payment app package names to clean human-readable account names.
     */
    fun detectAccountName(pkg: String): String = when (pkg) {
        "my.com.tngdigital.ewallet" -> "TNG eWallet"
        "com.grabtaxi.passenger" -> "GrabPay"
        "com.shopee.my", "com.shopeepay.my" -> "ShopeePay"
        "my.com.myboost" -> "Boost"
        "com.airasia.bigpay" -> "BigPay"
        "com.maybank2u.life", "com.maybank2u.m2u" -> "Maybank"
        "com.cimb.octo", "com.cimb.clicks.android", "com.cimb.cimbocto", "com.cimbmalaysia" -> "CIMB"
        "my.com.rhbgroup.mobilebanking", "my.com.rhbgroup.rhbmobilebanking",
        "com.rhbgroup.rhbengineering", "com.rhbgroup.rhbmobilebanking", "my.com.rhb.mobilebanking" -> "RHB"
        "com.hongleong.pb", "my.com.hongleongconnect.mobile" -> "Hong Leong"
        "my.com.publicbank.pbe", "com.publicbank.pbengage" -> "Public Bank"
        "my.com.mybsn", "com.mybsn.mobile", "net.mybsn.secure" -> "BSN"
        "com.ambank.ambank", "com.ambank.ambankonline", "com.ambank.amonline" -> "AmBank"
        "com.alliancebank.allianceonline", "com.alliance.online.mobile" -> "Alliance Bank"
        "com.bankislam.go", "com.bankislam.bimbmobile", "com.bankislam.beu" -> "Bank Islam"
        "com.bankrakyat.irakyat", "my.com.bankrakyat.irakyat" -> "Bank Rakyat"
        "com.sc.breeze.my", "com.standardchartered.breeze.my" -> "Standard Chartered"
        "my.com.hsbc.hsbcmobilebanking", "hk.com.hsbc.hsbcmalaysia", "com.htsu.hsbcpersonalbanking" -> "HSBC"
        "com.ocbc.mobile", "com.ocbc.my", "com.ocbc.mobilebanking.my" -> "OCBC"
        "com.uob.mighty.my", "com.uob.tmrw.my" -> "UOB"
        "com.affinbank.affinalways", "com.affinonline.rib" -> "Affin Bank"
        "my.gxbank.my" -> "GXBank"
        "my.com.aeonbank.app", "com.aeoncredit.wallet.my" -> "AEON Bank"
        "com.alrajhi.rize" -> "Rize"
        "com.setel.mobile" -> "Setel"
        "com.google.android.apps.walletnfcrel" -> "Google Wallet"
        "com.samsung.android.spay" -> "Samsung Pay"
        "com.paypal.android.p2pmobile" -> "PayPal"
        "com.transferwise.android" -> "Wise"
        "com.eg.android.AlipayGphone" -> "Alipay"
        else -> "Cash"
    }

    /**
     * Thread-safe bounded deduplication tracker using (packageName, notificationKey, normalizedText).
     */
    class DedupTracker(
        private val keyWindowMs: Long = 60_000L,
        private val contentWindowMs: Long = 3_000L,
        private val maxEntries: Int = 40
    ) {
        private data class Entry(val key: String, val normalizedText: String, val timeMs: Long)
        private val recent = ArrayList<Entry>()

        @Synchronized
        fun shouldDrop(packageName: String, notifKey: String?, normalizedText: String, nowMs: Long): Boolean {
            recent.removeAll { nowMs - it.timeMs > keyWindowMs }

            val fullKey = "$packageName|${notifKey ?: "anon"}"
            if (!notifKey.isNullOrBlank()) {
                val sameKeyAndContent = recent.any {
                    it.key == fullKey && it.normalizedText == normalizedText
                }
                if (sameKeyAndContent) return true
            }

            val rapidDuplicate = recent.any {
                it.normalizedText == normalizedText &&
                    (nowMs - it.timeMs) < contentWindowMs &&
                    it.key.startsWith("$packageName|")
            }
            if (rapidDuplicate) return true

            if (recent.size >= maxEntries) recent.removeAt(0)
            recent.add(Entry(fullKey, normalizedText, nowMs))
            return false
        }
    }
}
