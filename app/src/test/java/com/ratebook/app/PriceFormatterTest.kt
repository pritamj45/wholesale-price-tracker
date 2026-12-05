package com.ratebook.app

import com.ratebook.app.domain.models.PurchaseUnit
import com.ratebook.app.domain.usecases.PriceFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PriceFormatterTest {

    @Test
    fun `rupeesToPaise converts decimal strings accurately`() {
        assertEquals(11200L, PriceFormatter.rupeesToPaise("112"))
        assertEquals(11250L, PriceFormatter.rupeesToPaise("112.50"))
        assertEquals(10875L, PriceFormatter.rupeesToPaise("₹108.75"))
        assertEquals(245000L, PriceFormatter.rupeesToPaise("2,450.00"))
    }

    @Test
    fun `rupeesToPaise rejects invalid or non-positive amounts`() {
        assertNull(PriceFormatter.rupeesToPaise(""))
        assertNull(PriceFormatter.rupeesToPaise("0"))
        assertNull(PriceFormatter.rupeesToPaise("-10"))
        assertNull(PriceFormatter.rupeesToPaise("abc"))
    }

    @Test
    fun `paiseWithUnit formats rupees and explicit unit`() {
        assertEquals("₹112.00/kg", PriceFormatter.paiseWithUnit(11200L, PurchaseUnit.KILOGRAM))
        assertEquals("₹2450.00/bag", PriceFormatter.paiseWithUnit(245000L, PurchaseUnit.BAG))
    }
}
