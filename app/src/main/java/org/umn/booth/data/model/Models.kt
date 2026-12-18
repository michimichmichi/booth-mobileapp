package org.umn.booth.data.model

import androidx.annotation.DrawableRes
import java.util.Locale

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

enum class MerchantBusinessType(val storageValue: String, val label: String) {
    RESTAURANT("RESTAURANT", "Restaurant or café"),
    SPORTS("SPORTS", "Sports venue")
}

fun isMerchantSetupComplete(venue: Venue): Boolean =
    venue.name.isNotBlank() && venue.category.isNotBlank() && venue.address.isNotBlank() &&
        venue.operatingHours.isNotBlank() && venue.priceRange.isNotBlank()

data class TableMember(
    val name: String,
    val initials: String,
    val isHost: Boolean = false,
    val seatNumber: Int,
    val paymentStatus: String = "PENDING",
    val userId: String? = null
)

data class FriendProfile(
    val name: String,
    val email: String,
    val avatarUrl: String? = null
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
    val playerLimit: Int = 0,
    val pricingMode: String = "PER_HOUR",
    val availabilityStart: String = "",
    val availabilityEnd: String = ""
)

fun cleanVenueCategory(value: String): String =
    if (value.trim().equals("Merchant venue", ignoreCase = true)) "" else value

fun cleanVenueAddress(value: String): String =
    if (value.trim().equals("Add your address", ignoreCase = true)) "" else value

fun cleanVenuePriceRange(value: String): String =
    if (value.trim().equals("Set your price range", ignoreCase = true)) "" else value

fun normalizeTime(value: String): String? {
    val match = Regex("^(\\d{1,2})[.:](\\d{2})$").matchEntire(value.trim()) ?: return null
    val hour = match.groupValues[1].toIntOrNull() ?: return null
    val minute = match.groupValues[2].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return String.format(Locale.US, "%02d:%02d", hour, minute)
}

fun parseOperatingHours(value: String): Pair<String, String> {
    val match = Regex("(\\d{1,2}[.:]\\d{2})\\s*[-–—]\\s*(\\d{1,2}[.:]\\d{2})").find(value) ?: return "" to ""
    return (normalizeTime(match.groupValues[1]) ?: "") to (normalizeTime(match.groupValues[2]) ?: "")
}

fun formatOperatingHours(open: String, close: String): String = "$open - $close"

fun isValidRegistrationPassword(password: String): Boolean =
    password.length >= 8 &&
        password.isNotBlank() &&
        password.any { it.isDigit() || (!it.isLetterOrDigit() && !it.isWhitespace()) }

fun isValidEmail(value: String): Boolean =
    Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(value.trim())

fun normalizeIndonesianPhone(phone: String): String? {
    val digits = phone.filter(Char::isDigit)
    val local = when {
        digits.startsWith("62") -> digits.drop(2)
        digits.startsWith("0") -> digits.drop(1)
        else -> digits
    }
    if (local.length !in 9..12 || !local.startsWith("8")) return null
    return "+62$local"
}

fun isSportCategory(category: String): Boolean =
    listOf("sport", "padel", "badminton", "tennis").any { category.contains(it, ignoreCase = true) }

fun isGameCategory(category: String): Boolean =
    listOf("game", "board", "mahjong").any { category.contains(it, ignoreCase = true) }

fun TableSession.capacity(): Int {
    val seats = totalSeats.coerceAtLeast(1)
    return if (isSport && playerLimit > 0) playerLimit.coerceIn(1, seats) else seats
}

fun TableSession.memberAtSeat(seatNumber: Int): TableMember? =
    members.firstOrNull { it.seatNumber == seatNumber }

fun TableSession.firstFreeSeat(): Int? =
    (1..capacity()).firstOrNull { memberAtSeat(it) == null }

fun mergeReservationSummary(existingSummary: String, orderAmount: Int, orderSummary: String): String {
    val cleanOrder = orderSummary.trim()
    val hasOrder = orderAmount > 0 && cleanOrder.isNotBlank() && !cleanOrder.equals("No pre-order", ignoreCase = true)
    if (!hasOrder) return existingSummary
    val marker = " · Court share "
    val markerIndex = existingSummary.indexOf(marker)
    val existingBase = if (markerIndex >= 0) existingSummary.substring(0, markerIndex) else existingSummary
    val courtSuffix = if (markerIndex >= 0) existingSummary.substring(markerIndex) else ""
    val base = when {
        existingBase.isBlank() || existingBase.equals("Seat booking (no pre-order)", ignoreCase = true) -> cleanOrder
        else -> "$existingBase · $cleanOrder"
    }
    return (base + courtSuffix).trim()
}

fun Venue.withoutPlaceholderFields(): Venue = copy(
    category = cleanVenueCategory(category),
    address = cleanVenueAddress(address),
    priceRange = cleanVenuePriceRange(priceRange)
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
    val venueId: String? = null,
    val createdAtMillis: Long? = null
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

data class TableInvitation(
    val id: String,
    val inviterId: String,
    val inviteeId: String,
    val tableSessionId: String,
    val venueId: String,
    val venueName: String,
    val tableLabel: String,
    val hostName: String,
    val hostInitials: String,
    val status: String = "PENDING",
    val createdAt: String = ""
)

