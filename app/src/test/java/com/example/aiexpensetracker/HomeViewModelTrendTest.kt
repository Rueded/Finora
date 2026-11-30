package com.example.aiexpensetracker

import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
}
