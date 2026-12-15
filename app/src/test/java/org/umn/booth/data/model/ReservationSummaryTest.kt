package org.umn.booth.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ReservationSummaryTest {
    @Test
    fun keepsExistingSummaryWhenNothingWasPreOrdered() {
        val existing = "Seat booking (no pre-order) · Court share Rp 50.000"
        assertEquals(existing, mergeReservationSummary(existing, 0, "No pre-order"))
    }

    @Test
    fun replacesSeatPlaceholderButPreservesCourtShare() {
        val existing = "Seat booking (no pre-order) · Court share Rp 50.000"
        assertEquals(
            "Iced Americano (2) · Court share Rp 50.000",
            mergeReservationSummary(existing, 64000, "Iced Americano (2)")
        )
    }

    @Test
    fun appendsPreOrderToExistingItems() {
        assertEquals(
            "1x Latte · Iced Americano (2)",
            mergeReservationSummary("1x Latte", 64000, "Iced Americano (2)")
        )
    }
}
