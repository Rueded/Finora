package com.example.aiexpensetracker

import com.example.aiexpensetracker.utils.DemoDataProvider
import com.example.aiexpensetracker.utils.ReportExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReportExporterTest {

    @Test
    fun csvEscape_quotesFieldsWithCommasOrQuotes() {
        assertEquals("Starbucks", ReportExporter.csvEscape("Starbucks"))
        assertEquals("\"Mamak, Sdn Bhd\"", ReportExporter.csvEscape("Mamak, Sdn Bhd"))
        assertEquals("\"Cafe \"\"A\"\"\"", ReportExporter.csvEscape("Cafe \"A\""))
    }

    @Test
    fun filterExpensesByRange_filtersInclusiveAndSortsDescending() {
        val base = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val demo = DemoDataProvider.getDemoExpenses(base)
        assertTrue(demo.isNotEmpty())

        val sevenDaysAgo = base - 7L * 24 * 60 * 60 * 1000L
        val filtered = ReportExporter.filterExpensesByRange(demo, sevenDaysAgo, base)
        assertTrue(filtered.isNotEmpty())
        assertTrue(filtered.all { it.timestamp in sevenDaysAgo..base })
        for (i in 0 until filtered.size - 1) {
            assertTrue(filtered[i].timestamp >= filtered[i + 1].timestamp)
        }
    }
}
