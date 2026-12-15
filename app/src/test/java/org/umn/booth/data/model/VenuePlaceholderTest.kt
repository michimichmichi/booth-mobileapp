package org.umn.booth.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class VenuePlaceholderTest {
    @Test
    fun stripsSeededPlaceholderTextButKeepsRealValues() {
        assertEquals("", cleanVenueCategory("Merchant venue"))
        assertEquals("Cafe", cleanVenueCategory("Cafe"))
        assertEquals("", cleanVenueAddress("Add your address"))
        assertEquals("", cleanVenuePriceRange("Set your price range"))
        assertEquals("Ruko Illago Grande, Blk. F No.30", cleanVenueAddress("Ruko Illago Grande, Blk. F No.30"))
        assertEquals("IDR 25k - 75k", cleanVenuePriceRange("IDR 25k - 75k"))
    }

    @Test
    fun parsesAndFormatsOperatingHours() {
        assertEquals("08:00" to "22:00", parseOperatingHours("Open · 08:00 - 22:00"))
        assertEquals("07:30" to "21:00", parseOperatingHours("07.30 - 21.00"))
        assertEquals("" to "", parseOperatingHours(""))
        assertEquals("08:00", normalizeTime("8:00"))
        assertEquals("22:05", normalizeTime("22:05"))
        assertEquals(null, normalizeTime("25:00"))
        assertEquals("08:00 - 22:00", formatOperatingHours("08:00", "22:00"))
    }
}
