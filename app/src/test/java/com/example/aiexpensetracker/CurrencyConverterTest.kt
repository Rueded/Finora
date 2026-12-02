package com.example.aiexpensetracker

import com.example.aiexpensetracker.utils.CurrencyConverter
import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyConverterTest {

    @Test
    fun normalizeCurrency_mapsCommonSymbolsAndAliases() {
        assertEquals("MYR", CurrencyConverter.normalizeCurrency("RM"))
        assertEquals("MYR", CurrencyConverter.normalizeCurrency("myr"))
        assertEquals("SGD", CurrencyConverter.normalizeCurrency("S$"))
        assertEquals("USD", CurrencyConverter.normalizeCurrency("US$"))
        assertEquals("CNY", CurrencyConverter.normalizeCurrency("RMB"))
        assertEquals("THB", CurrencyConverter.normalizeCurrency("thb"))
        assertEquals("MYR", CurrencyConverter.normalizeCurrency("invalid"))
    }

    @Test
    fun convertToMyr_usesProvidedOrDefaultRatesAndRoundsTwoDecimals() {
        val customRates = mapOf(
            "MYR" to 1.0,
            "SGD" to 3.35,
            "USD" to 4.50
        )
        assertEquals(15.25, CurrencyConverter.convertToMyr(15.25, "MYR", customRates), 0.001)
        assertEquals(33.50, CurrencyConverter.convertToMyr(10.0, "S$", customRates), 0.001)
        assertEquals(90.00, CurrencyConverter.convertToMyr(20.0, "USD", customRates), 0.001)
    }

    @Test
    fun convertFromMyr_convertsUsingTargetRatesAndRounds() {
        val customRates = mapOf(
            "MYR" to 1.0,
            "USD" to 4.50,
            "SGD" to 3.30
        )
        assertEquals(100.00, CurrencyConverter.convertFromMyr(100.0, "MYR", customRates), 0.001)
        assertEquals(20.00, CurrencyConverter.convertFromMyr(90.0, "USD", customRates), 0.001)
        assertEquals(10.00, CurrencyConverter.convertFromMyr(33.0, "SGD", customRates), 0.001)
        assertEquals(-10.00, CurrencyConverter.convertFromMyr(-45.0, "USD", customRates), 0.001)
    }
}
