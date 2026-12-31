package com.savings.tracker.ui.format

import com.savings.tracker.domain.model.Currency
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class CurrencyFormatTest {
    private val english = Locale.US

    @Test fun largeAmountsAndMinorUnitsKeepEveryDigit() {
        val id = Locale.forLanguageTag("id-ID")
        val wide = Long.MAX_VALUE.toBigInteger().shiftLeft(1)
        assertEquals("Rp 18.446.744.073.709.551.614", AppFormatters.formatMoney(wide, Currency.IDR, id))
        assertEquals("$184,467,440,737,095,516.14", AppFormatters.formatMoney(wide, Currency.USD, english))
        assertEquals("$0,01", AppFormatters.formatMoney(1, Currency.USD, id))
    }

    @Test
    fun `IDR shows the rupiah prefix without decimals`() {
        assertEquals("Rp 1,234,567", AppFormatters.formatMoney(1_234_567, Currency.IDR, english))
    }

    @Test
    fun `USD shows the dollar prefix with two decimals`() {
        assertEquals("$1,234.00", AppFormatters.formatMoney(123_400, Currency.USD, english))
    }
}
