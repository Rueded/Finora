package com.example.aiexpensetracker

import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.database.SubscriptionEntity
import com.example.aiexpensetracker.network.RealtimeSyncManager
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class HomeViewModelTrendTest {

    private fun millisAt(year: Int, monthZeroBased: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun monthlyTrendDoesNotCollideAcrossYears() {
        val now = millisAt(2026, Calendar.NOVEMBER, 30)
        val expenses = listOf(
            ExpenseEntity(
                amount = 500.0,
                type = "EXPENSE",
                merchant = "Old Year Spend",
                category = "Shopping",
                timestamp = millisAt(2025, Calendar.NOVEMBER, 15),
                originalText = "test",
                note = "",
                accountName = "Cash"
            ),
            ExpenseEntity(
                amount = 120.0,
                type = "EXPENSE",
                merchant = "Current Year Spend",
                category = "Food",
                timestamp = millisAt(2026, Calendar.NOVEMBER, 10),
                originalText = "test",
                note = "",
                accountName = "Cash"
            ),
            ExpenseEntity(
                amount = 3000.0,
                type = "INCOME",
                merchant = "Salary",
                category = "Salary",
                timestamp = millisAt(2026, Calendar.NOVEMBER, 1),
                originalText = "test",
                note = "",
                accountName = "Maybank"
            )
        )

        val trend = HomeViewModel.computeMonthlyTrend(expenses, now)
        assertEquals(6, trend.size)
        // Only Nov 2026's 120.0 EXPENSE should appear in the last bucket, not Nov 2025's 500.0 nor INCOME
        assertEquals(120.0f, trend.last().totalAmount, 0.01f)
    }

    @Test
    fun momDeltaPercentComparesAgainstPreviousMonthOnly() {
        val nov2026 = millisAt(2026, Calendar.NOVEMBER, 20)
        val expenses = listOf(
            ExpenseEntity(
                amount = 200.0,
                type = "EXPENSE",
                merchant = "Oct Spend",
                category = "Food",
                timestamp = millisAt(2026, Calendar.OCTOBER, 12),
                originalText = "test",
                note = "",
                accountName = "Cash"
            ),
            ExpenseEntity(
                amount = 150.0,
                type = "EXPENSE",
                merchant = "Nov Spend",
                category = "Food",
                timestamp = millisAt(2026, Calendar.NOVEMBER, 12),
                originalText = "test",
                note = "",
                accountName = "Cash"
            )
        )
        val delta = HomeViewModel.computeMomDeltaPercent(expenses, nov2026, "EXPENSE")
        assertNotNull(delta)
        assertEquals(-25.0, delta!!, 0.01)

        val jan2026 = millisAt(2026, Calendar.JANUARY, 15)
        assertNull(HomeViewModel.computeMomDeltaPercent(expenses, jan2026, "EXPENSE"))
    }

    @Test
    fun mergeTombstoneMapsKeepsLatestTimestampAndPrunesExpired() {
        val now = 1_800_000_000_000L
        val sigA = HomeViewModel.expenseSignature(1700000000000L, 18.5, "Grab")
        val sigB = HomeViewModel.expenseSignature(1700000010000L, 42.0, "Starbucks")
        val sigExpired = HomeViewModel.expenseSignature(1600000000000L, 5.0, "Old")

        val local = mapOf(
            sigA to now - 5_000L,
            sigExpired to now - HomeViewModel.TOMBSTONE_RETENTION_MS - 1L
        )
        val remote = mapOf(
            sigA to now - 1_000L,
            sigB to now - 2_000L,
            "   " to now
        )

        val merged = HomeViewModel.mergeTombstoneMaps(local, remote, now)
        assertEquals(2, merged.size)
        assertEquals(now - 1_000L, merged[sigA])
        assertEquals(now - 2_000L, merged[sigB])
        assertNull(merged[sigExpired])
    }

    @Test
    fun computeUpcomingSubscriptionsHandlesWrapAroundClampingAndOrder() {
        val subs = listOf(
            SubscriptionEntity(id = 1, merchant = "Netflix", amount = 55.0, category = "Entertainment", billingDate = 2, accountName = "Maybank", isActive = true),
            SubscriptionEntity(id = 2, merchant = "iCloud+", amount = 14.9, category = "Home", billingDate = 28, accountName = "MAE", isActive = true),
            SubscriptionEntity(id = 3, merchant = "Gym", amount = 120.0, category = "Medical", billingDate = 28, accountName = "Card", isActive = true),
            SubscriptionEntity(id = 4, merchant = "Paused", amount = 99.0, category = "Other", billingDate = 30, accountName = "Cash", isActive = false),
            SubscriptionEntity(id = 5, merchant = "FarFuture", amount = 25.0, category = "Food", billingDate = 15, accountName = "Cash", isActive = true)
        )

        // Day 28 of a 30-day month -> +7d window covers Day 28 (0d) through Day 5 next month
        val upcoming = HomeViewModel.computeUpcomingSubscriptions(
            subscriptions = subs,
            todayDayOfMonth = 28,
            daysInCurrentMonth = 30,
            windowDays = 7
        )

        assertEquals(3, upcoming.size)
        // Day 28 items come first sorted descending by amount (Gym 120 before iCloud+ 14.9)
        assertEquals("Gym", upcoming[0].subscription.merchant)
        assertEquals(0, upcoming[0].daysUntilDue)
        assertEquals("iCloud+", upcoming[1].subscription.merchant)
        assertEquals(0, upcoming[1].daysUntilDue)
        // Day 2 wraps across 30-day month: (30 - 28) + 2 = 4 days
        assertEquals("Netflix", upcoming[2].subscription.merchant)
        assertEquals(4, upcoming[2].daysUntilDue)

        // February day 25 clamping day-31 subscription -> clamped to 28 => 3 days away
        val feb31Sub = listOf(
            SubscriptionEntity(id = 6, merchant = "Rent", amount = 1200.0, category = "Home", billingDate = 31, accountName = "Bank", isActive = true)
        )
        val febUpcoming = HomeViewModel.computeUpcomingSubscriptions(feb31Sub, todayDayOfMonth = 25, daysInCurrentMonth = 28, windowDays = 7)
        assertEquals(1, febUpcoming.size)
        assertEquals(3, febUpcoming[0].daysUntilDue)
    }

    @Test
    fun computeNetCashflowTrendTracksSixMonthIncomeExpenseAndNet() {
        val now = millisAt(2026, Calendar.NOVEMBER, 25)
        val expenses = listOf(
            ExpenseEntity(amount = 4000.0, type = "INCOME", merchant = "Salary", category = "Salary", timestamp = millisAt(2026, Calendar.NOVEMBER, 5), originalText = "t", note = "", accountName = "Bank"),
            ExpenseEntity(amount = 1500.0, type = "EXPENSE", merchant = "Rent", category = "Home", timestamp = millisAt(2026, Calendar.NOVEMBER, 10), originalText = "t", note = "", accountName = "Bank"),
            ExpenseEntity(amount = 500.0, type = "TRANSFER", merchant = "TopUp", category = "Transfer", timestamp = millisAt(2026, Calendar.NOVEMBER, 12), originalText = "t", note = "", accountName = "Cash")
        )
        val trend = HomeViewModel.computeNetCashflowTrend(expenses, now)
        assertEquals(6, trend.size)
        val nov = trend.last()
        assertEquals(4000.0, nov.income, 0.01)
        assertEquals(1500.0, nov.expense, 0.01)
        assertEquals(2500.0, nov.net, 0.01)
    }

    @Test
    fun findOrphanedReceiptFileNamesTargetsOnlyUnreferencedReceipts() {
        val files = listOf("receipt_a.jpg", "receipt_b.jpg", "datastore_meta.bin", "receipt_orphan.jpg")
        val refs = listOf("/data/user/0/pkg/files/receipt_a.jpg", null, "  ")
        val orphaned = HomeViewModel.findOrphanedReceiptFileNames(files, refs)
        assertEquals(listOf("receipt_b.jpg", "receipt_orphan.jpg"), orphaned)
    }

    @Test
    fun realtimeSyncKeyIsDeterministicAndValidFirebaseKey() {
        val sig = HomeViewModel.expenseSignature(1733140000000L, 19.90, "Grab.Food/MY$1")
        val keyA = RealtimeSyncManager.keyForSignature(sig)
        val keyB = RealtimeSyncManager.keyForSignature(sig)
        assertEquals(24, keyA.length)
        assertEquals(keyA, keyB)
        assertTrue(RealtimeSyncManager.isSafeRtdbKey(keyA))
    }
}
