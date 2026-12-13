package org.umn.booth.data.model

import androidx.annotation.DrawableRes

data class Venue(
    val id: String,
    val name: String,
    val category: String,
    val address: String,
    val distanceKm: Double,
    val rating: Double,
    val reviewCount: Int,
    val priceRange: String,
    val operatingHours: String,
    @DrawableRes val imageRes: Int,
    val imageUrl: String? = null,
    val amenities: List<String>,
    val activeBoothsCount: Int,
    val isVerifiedPartner: Boolean = false,
    val latitude: Double = -6.2558,
    val longitude: Double = 106.6293,
    val visitorInitials: List<String> = emptyList(),
    val tableCategories: List<String> = emptyList()
)

data class TableMember(
    val name: String,
    val initials: String,
    val isHost: Boolean = false,
    val seatNumber: Int
)

data class TableSession(
    val id: String,
    val venueId: String,
    val tableNumber: String,
    val locationArea: String,
    val title: String,
    val circleType: String,
    val hostName: String,
    val hostRole: String,
    val hostInitials: String,
    val totalSeats: Int,
    val filledSeats: Int,
    val tags: List<String>,
    val members: List<TableMember>,
    val hostUserId: String? = null,
    val visibility: String = "PUBLIC",
    val description: String = "",
    val openedAt: String? = null,
    val closedAt: String? = null,
    val isSport: Boolean = false,
    val courtPrice: Int = 0,
    val playerLimit: Int = 0
)

data class MenuItem(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val price: Int,
    @DrawableRes val imageRes: Int,
    val venueId: String = "",
    val imageUrl: String? = null
)

data class ReservationTicket(
    val ticketCode: String,
    val venueName: String,
    val areaName: String,
    val arrivalTime: String,
    val assignedSeat: String,
    val isPaid: Boolean,
    val totalAmount: Int,
    val itemsSummary: String,
    val status: String = "ACTIVE",
    val userId: String? = null,
    val venueId: String? = null
)

data class CommunityCircle(
    val id: String,
    val inviteCode: String,
    val name: String,
    val venueId: String,
    val tableSessionId: String,
    val venueName: String,
    val hostName: String,
    val hostInitials: String,
    val circleType: String,
    val memberCount: Int,
    val nextSession: String
)

