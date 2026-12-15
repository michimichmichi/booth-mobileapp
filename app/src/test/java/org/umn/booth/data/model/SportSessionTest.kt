package org.umn.booth.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SportSessionTest {
    @Test
    fun detectsAllSupportedSportCategories() {
        assertTrue(isSportCategory("Sports & Padel"))
        assertTrue(isSportCategory("Padel"))
        assertTrue(isSportCategory("Badminton"))
        assertTrue(isSportCategory("Tennis"))
        assertFalse(isSportCategory("Cafe"))
    }

    @Test
    fun capacityUsesPlayerLimitAndNeverExceedsTotalSeats() {
        val base = TableSession(
            id = "t1", venueId = "v1", tableNumber = "Court 1", locationArea = "Hall",
            title = "Match", circleType = "Available", hostName = "", hostRole = "",
            hostInitials = "", totalSeats = 6, filledSeats = 0, tags = emptyList(), members = emptyList(),
            isSport = true, playerLimit = 4
        )
        assertEquals(4, base.capacity())
        assertEquals(6, base.copy(playerLimit = 0).capacity())
        assertEquals(6, base.copy(playerLimit = 10).capacity())
        assertEquals(6, base.copy(isSport = false, playerLimit = 4).capacity())
    }
}
