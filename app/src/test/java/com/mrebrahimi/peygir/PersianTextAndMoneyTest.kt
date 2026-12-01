package com.mrebrahimi.peygir

import com.mrebrahimi.peygir.core.CurrencyDisplay
import com.mrebrahimi.peygir.core.MoneyFormatter
import com.mrebrahimi.peygir.core.PersianText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PersianTextAndMoneyTest {

    @Test
    fun digitConversionAndNormalization() {
        assertEquals("۱۲۳۴۵۶۷۸۹۰", PersianText.toPersianDigits("1234567890"))
        assertEquals("۱۲۳", PersianText.toPersianDigits("١٢٣"))
        assertEquals("1234567890", PersianText.normalizeDigits("۱۲۳۴۵۶۷۸۹۰"))
        assertEquals("12345", PersianText.normalizeDigits("١٢٣۴۵"))
    }

    @Test
    fun itemKeyNormalization() {
        val raw = "  شيرِ   كاكائو\u200C  ۲۰۰\u0640میل  ABC  "
        assertEquals("شیر کاکائو 200میل abc", PersianText.normalizeItemKey(raw))

        val arabicVariant = "كيك يزدي"
        val persianVariant = "کیک یزدی"
        assertEquals(
            PersianText.normalizeItemKey(persianVariant),
            PersianText.normalizeItemKey(arabicVariant)
        )
    }

    @Test
    fun moneyFormattingAndParsing() {
        assertEquals("۱۲۵,۰۰۰ تومان", MoneyFormatter.format(1_250_000L, CurrencyDisplay.TOMAN))
        assertEquals("۱,۲۵۰,۰۰۰ ریال", MoneyFormatter.format(1_250_000L, CurrencyDisplay.RIAL))
        assertEquals("0 تومان", MoneyFormatter.format(0L, CurrencyDisplay.TOMAN, persianDigits = false))

        assertEquals(1_250_000L, MoneyFormatter.parseInputToRial("۱۲۵,۰۰۰", CurrencyDisplay.TOMAN))
        assertEquals(1_250_000L, MoneyFormatter.parseInputToRial("1250000", CurrencyDisplay.RIAL))
        assertNull(MoneyFormatter.parseInputToRial("", CurrencyDisplay.TOMAN))
        assertNull(MoneyFormatter.parseInputToRial("-500", CurrencyDisplay.TOMAN))
    }
}