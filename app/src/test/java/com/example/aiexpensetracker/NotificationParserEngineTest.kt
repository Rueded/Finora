package com.example.aiexpensetracker

import com.example.aiexpensetracker.service.NotificationParserEngine
import com.example.aiexpensetracker.service.NotificationParserEngine.FilterStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationParserEngineTest {

    @Test
    fun contactUsAndQrCodeAreNotFalselyDroppedAsSensitive() {
        val tngQr = NotificationParserEngine.evaluate(
            title = "DuitNow QR Payment",
            text = "Payment of RM 12.50 to Oriental Kopi via QR code successful. If unauthorized, contact us immediately."
        )
        assertEquals(FilterStatus.EXACT_MATCH, tngQr.status)
        assertNotNull(tngQr.exactMatch)
        assertEquals(12.50, tngQr.exactMatch!!.amount, 0.001)
        assertEquals("Oriental Kopi", tngQr.exactMatch!!.merchant)
        assertEquals("Food", tngQr.exactMatch!!.categoryHint)
    }

    @Test
    fun realOtpAndLoginAlertsAreBlocked() {
        val tac = NotificationParserEngine.evaluate(
            title = "Maybank2u TAC",
            text = "Your TAC is 847291 for RM 500.00 transfer. Never share this code."
        )
        assertEquals(FilterStatus.SENSITIVE_OTP, tac.status)

        val login = NotificationParserEngine.evaluate(
            title = "Security Alert",
            text = "New login detected on your device. If not you, call us."
        )
        assertEquals(FilterStatus.SENSITIVE_OTP, login.status)
    }

    @Test
    fun promoWithCompletedPaymentVerbIsNotKilledByTerms() {
        val exactVerdict = NotificationParserEngine.evaluate(
            title = "MAE Transaction",
            text = "You paid RM 25.00 to Starbucks using MAE. T&Cs apply for cashback."
        )
        assertEquals(FilterStatus.EXACT_MATCH, exactVerdict.status)
        assertEquals("Starbucks", exactVerdict.exactMatch?.merchant)
        assertEquals(25.0, exactVerdict.exactMatch!!.amount, 0.001)

        val aiVerdict = NotificationParserEngine.evaluate(
            title = "MAE Transaction",
            text = "RM 25.00 debited from your MAE wallet at Starbucks. T&Cs apply for cashback."
        )
        assertEquals(FilterStatus.SEND_TO_AI, aiVerdict.status)
    }

    @Test
    fun pureAdWithoutTransactionVerbIsDropped() {
        val verdict = NotificationParserEngine.evaluate(
            title = "Wallet Insure",
            text = "It's FREE for 30 Days! Protect your balance with coverage up to RM125,000. Tap to redeem!"
        )
        assertEquals(FilterStatus.DROP_PROMO, verdict.status)
    }

    @Test
    fun failedTransactionIsDroppedCleanly() {
        val verdict = NotificationParserEngine.evaluate(
            title = "GrabPay",
            text = "Payment of RM 45.00 to Lazada failed due to insufficient balance."
        )
        assertEquals(FilterStatus.DROP_FAILED_TX, verdict.status)
    }

    @Test
    fun multiCurrencyIsExtractedLocallyOrForwardedToAi() {
        val exactVerdict = NotificationParserEngine.evaluate(
            title = "Wise",
            text = "You spent SGD 14.80 at MRT Singapore."
        )
        assertEquals(FilterStatus.EXACT_MATCH, exactVerdict.status)
        assertEquals("SGD", exactVerdict.exactMatch?.currency)
        assertEquals(14.80, exactVerdict.exactMatch!!.amount, 0.001)
        assertEquals("MRT Singapore", exactVerdict.exactMatch?.merchant)
        assertEquals("Transport", exactVerdict.exactMatch?.categoryHint)

        val aiVerdict = NotificationParserEngine.evaluate(
            title = "Wise",
            text = "Overseas purchase USD 19.99 processed on your virtual card."
        )
        assertEquals(FilterStatus.SEND_TO_AI, aiVerdict.status)
    }

    @Test
    fun bankExactTemplatesExtractMerchantAndType() {
        val maybankIn = NotificationParserEngine.evaluate(
            title = "Maybank2u",
            text = "RM 1,250.00 credited to your account from ACME SDN BHD on 29 Nov."
        )
        assertEquals(FilterStatus.EXACT_MATCH, maybankIn.status)
        assertEquals("INCOME", maybankIn.exactMatch?.type)
        assertEquals(1250.0, maybankIn.exactMatch!!.amount, 0.001)
        assertEquals("ACME SDN BHD", maybankIn.exactMatch?.merchant)

        val cimbOut = NotificationParserEngine.evaluate(
            title = "CIMB OCTO",
            text = "Transfer to Ahmad Bin Ali of RM 80.00 is successful"
        )
        assertEquals(FilterStatus.EXACT_MATCH, cimbOut.status)
        assertEquals("EXPENSE", cimbOut.exactMatch?.type)
        assertEquals(80.0, cimbOut.exactMatch!!.amount, 0.001)
        assertEquals("Ahmad Bin Ali", cimbOut.exactMatch?.merchant)
    }

    @Test
    fun selectBestBodyPrefersFullBigTextOverTruncatedText() {
        val body = NotificationParserEngine.selectBestBody(
            extraText = "You paid RM15...",
            extraBigText = "You paid RM 15.90 to Zus Coffee via DuitNow QR on 30 Nov.",
            extraSummaryText = null,
            extraSubText = null,
            textLines = null,
            tickerText = null
        )
        assertTrue(body.contains("Zus Coffee"))
        assertTrue(body.contains("15.90"))
    }

    @Test
    fun dedupAllowsDistinctKeyAfterWindowButDropsSameKeyUpdate() {
        val tracker = NotificationParserEngine.DedupTracker()
        val pkg = "my.com.tngdigital.ewallet"
        val norm = "PAYMENTOFRM2.00TOMRT"

        assertFalse(tracker.shouldDrop(pkg, "key-1", norm, 1000L))
        // OS re-posts same notification key -> drop
        assertTrue(tracker.shouldDrop(pkg, "key-1", norm, 12_000L))
        // User pays RM2.00 again 5 seconds later with a new notification key -> allow
        assertFalse(tracker.shouldDrop(pkg, "key-2", norm, 6000L))
    }
}
