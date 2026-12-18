package org.umn.booth.data.repository

import org.umn.booth.data.model.ReservationTicket

data class PendingBooking(
    val sessionId: String,
    val seatNumber: Int,
    val guestName: String,
    val guestInitials: String,
    val hostUserId: String?,
    val isSport: Boolean,
    val sportPlayerLimit: Int,
    val tableCategories: List<String>,
    val ticket: ReservationTicket
)

object PendingBookingStore {
    var current: PendingBooking? = null

    suspend fun commit(repository: BoothRepository, finalTicket: ReservationTicket): Boolean {
        val booking = current ?: return false
        val booked = repository.bookSeat(
            sessionId = booking.sessionId,
            seatNumber = booking.seatNumber,
            guestName = booking.guestName,
            guestInitials = booking.guestInitials,
            hostUserId = booking.hostUserId
        ) ?: return false
        if (booking.isSport && booking.sportPlayerLimit > 0 &&
            (!booked.isSport || booked.playerLimit != booking.sportPlayerLimit)
        ) {
            repository.updateSportsSettings(booking.sessionId, booking.sportPlayerLimit, booked.courtPrice)
        }
        if (booking.tableCategories.isNotEmpty()) {
            repository.updateTableTags(booking.sessionId, (booked.tags + booking.tableCategories).distinct())
        }
        val submitted = repository.submitReservation(finalTicket)
        if (submitted) current = null
        return submitted
    }
}
