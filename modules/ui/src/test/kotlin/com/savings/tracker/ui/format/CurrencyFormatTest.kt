package com.savings.tracker.ui.format

import com.savings.tracker.domain.model.Currency
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyFormatTest {
    private val english = Locale.US

    @Test
    fun `IDR shows the rupiah prefix without decimals`() {
        assertEquals("Rp 1,234,567", AppFormatters.formatMoney(1_234_567, Currency.IDR, english))
    }

    @Test
    fun `USD shows the dollar prefix with two decimals`() {
        assertEquals("$1,234.00", AppFormatters.formatMoney(1_234, Currency.USD, english))
    }
}
