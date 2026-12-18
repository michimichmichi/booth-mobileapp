package org.umn.booth.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.umn.booth.data.local.BoothDatabaseHelper
import org.umn.booth.data.model.ReservationTicket
import org.umn.booth.data.model.TableSession
import org.umn.booth.data.model.Venue
import org.umn.booth.data.model.cleanVenueAddress
import org.umn.booth.data.model.cleanVenueCategory
import org.umn.booth.data.model.cleanVenuePriceRange
import org.umn.booth.data.model.withoutPlaceholderFields
import org.umn.booth.data.model.capacity
import org.umn.booth.data.model.memberAtSeat
import org.umn.booth.data.model.CommunityCircle
import org.umn.booth.data.model.TableInvitation
import org.umn.booth.data.model.MenuItem
import org.umn.booth.data.network.SupabaseClient
import org.umn.booth.R
import org.json.JSONObject

const val SYNC_RETRY_WARNING_ATTEMPTS = 5

class BoothRepository(context: Context) {
    private val dbHelper = BoothDatabaseHelper(context.applicationContext)
    private val appContext = context.applicationContext

    fun isOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun isBackendConfigured(): Boolean = SupabaseClient.isConfigured()

    fun isAuthenticated(): Boolean = SupabaseClient.isAuthenticated()

    fun currentUserId(): String? = SupabaseClient.currentUserId()

    suspend fun getCurrentProfile(): Pair<String, String>? = withContext(Dispatchers.IO) {
        SupabaseClient.getCurrentProfile()
    }

    suspend fun getCurrentProfileAvatarUrl(): String? = withContext(Dispatchers.IO) {
        SupabaseClient.getCurrentProfileAvatarUrl()
    }

    suspend fun downloadImageBitmap(url: String): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        SupabaseClient.downloadImageBitmap(url)
    }

    suspend fun uploadProfileImage(email: String, bitmap: android.graphics.Bitmap): String? = withContext(Dispatchers.IO) {
        SupabaseClient.uploadProfileImage(email, bitmap)
    }

    suspend fun saveProfileAvatar(url: String): Boolean = withContext(Dispatchers.IO) {
        SupabaseClient.saveProfileAvatar(url)
    }

    suspend fun updateCurrentProfile(fullName: String, email: String): Boolean = withContext(Dispatchers.IO) {
        SupabaseClient.updateCurrentProfile(fullName, email)
    }

    fun pendingSyncCount(): Int = dbHelper.getPendingOperationCount() + dbHelper.getPendingReservationCount()

    fun syncFailureCount(): Int =
        dbHelper.getPendingOperationFailureCount(SYNC_RETRY_WARNING_ATTEMPTS) +
            dbHelper.getPendingReservationFailureCount(SYNC_RETRY_WARNING_ATTEMPTS)

    fun syncStatusLabel(): String = when {
        !isOnline() -> "Offline"
        syncFailureCount() > 0 -> "Sync failed"
        pendingSyncCount() > 0 -> "Pending sync (${pendingSyncCount()})"
        else -> "Synced"
    }

    fun clearPrivateCache() {
        dbHelper.clearPrivateUserData()
    }

    suspend fun syncPendingChanges() = withContext(Dispatchers.IO) {
        if (isOnline()) {
            syncPendingOperations()
            syncPendingReservations()
        }
    }

    suspend fun getCommunityByInviteCode(code: String): CommunityCircle? = withContext(Dispatchers.IO) {
        SupabaseClient.getCommunityByInviteCode(code)
    }

    suspend fun getJoinedCommunityIds(): List<String> = withContext(Dispatchers.IO) {
        SupabaseClient.getJoinedCommunityIds()
    }

    suspend fun getCommunityById(id: String): CommunityCircle? = withContext(Dispatchers.IO) {
        SupabaseClient.getCommunityById(id)
    }

    suspend fun joinCommunity(id: String): Boolean = withContext(Dispatchers.IO) {
        SupabaseClient.joinCommunity(id)
    }

    suspend fun createFriendInvite(inviterKey: String): String? = withContext(Dispatchers.IO) {
        SupabaseClient.createFriendInvite(inviterKey)
    }

    suspend fun friendInviteExists(code: String): Boolean = withContext(Dispatchers.IO) {
        SupabaseClient.friendInviteExists(code)
    }

    suspend fun acceptFriendInvite(code: String, inviteeKey: String): Boolean = withContext(Dispatchers.IO) {
        SupabaseClient.acceptFriendInvite(code, inviteeKey)
    }

    suspend fun getFriendUserIds(): List<String> = withContext(Dispatchers.IO) {
        SupabaseClient.getFriendUserIds()
    }

    suspend fun getFriendProfiles(): Map<String, org.umn.booth.data.model.FriendProfile> = withContext(Dispatchers.IO) {
        SupabaseClient.getFriendProfiles()
    }

    suspend fun createTableInvitation(
        inviteeId: String,
        tableSessionId: String,
        venueId: String,
        venueName: String,
        tableLabel: String,
        hostName: String,
        hostInitials: String
    ): Boolean = withContext(Dispatchers.IO) {
        SupabaseClient.createTableInvitation(inviteeId, tableSessionId, venueId, venueName, tableLabel, hostName, hostInitials)
    }

    suspend fun getPendingTableInvitations(): List<TableInvitation> = withContext(Dispatchers.IO) {
        SupabaseClient.getPendingTableInvitations()
    }

    suspend fun respondToTableInvitation(invitationId: String, accepted: Boolean): Boolean = withContext(Dispatchers.IO) {
        SupabaseClient.respondToTableInvitation(invitationId, accepted)
    }

    suspend fun checkInReservation(ticketCode: String, venueId: String? = null): Boolean = withContext(Dispatchers.IO) {
        if (ticketCode.isBlank()) return@withContext false
        if (isOnline()) {
            val accepted = SupabaseClient.checkInReservation(ticketCode, venueId)
            if (accepted) dbHelper.markReservationCheckedIn(ticketCode)
            accepted
        } else {
            val cached = dbHelper.getReservationByCode(ticketCode)
            if (cached == null || cached.status != "ACTIVE" || (venueId != null && cached.venueId != venueId)) {
                return@withContext false
            }
            dbHelper.markReservationCheckedIn(ticketCode)
            dbHelper.enqueueOperation(
                "reservation-checkin-$ticketCode",
                "RESERVATION_CHECKIN",
                JSONObject().apply { put("ticket_code", ticketCode); venueId?.let { put("venue_id", it) } }.toString()
            )
            true
        }
    }

    private fun pendingIds(types: Set<String>, vararg keys: String): Set<String> =
        dbHelper.getPendingOperations()
            .filter { it.type in types }
            .mapNotNull { operation ->
                val payload = runCatching { JSONObject(operation.payload) }.getOrNull() ?: return@mapNotNull null
                keys.firstNotNullOfOrNull { key -> payload.optString(key).takeIf { it.isNotBlank() } }
            }
            .toSet()

    private fun pendingTableSessionIds(): Set<String> =
        pendingIds(setOf("TABLE_CREATE", "TABLE_STATUS", "TABLE_TAGS", "TABLE_SPORT"), "id") +
            pendingIds(setOf("TABLE_BOOK_SEAT"), "session_id")

    private fun pendingVenueIds(): Set<String> =
        pendingIds(setOf("VENUE_UPDATE"), "id")

    private fun pendingMenuUpsertIds(): Set<String> =
        pendingIds(setOf("MENU_UPSERT"), "id")

    private fun pendingMenuDeleteIds(): Set<String> =
        pendingIds(setOf("MENU_DELETE"), "id")

    suspend fun getMenuItemsForVenue(venueId: String): List<MenuItem> = withContext(Dispatchers.IO) {
        val cached = dbHelper.getMenuItemsForVenue(venueId)
        if (isOnline()) {
            syncPendingOperations()
            val remote = SupabaseClient.getMenuItems(venueId)
            if (remote != null) {
                remote.forEach(dbHelper::upsertMenuItem)
                val keepIds = (remote.map { it.id }.toSet() + pendingMenuUpsertIds()) - pendingMenuDeleteIds()
                dbHelper.deleteMenuItemsForVenueExcept(venueId, keepIds)
                return@withContext dbHelper.getMenuItemsForVenue(venueId)
            }
        }
        cached
    }

    suspend fun saveMenuItem(item: MenuItem): Boolean = withContext(Dispatchers.IO) {
        dbHelper.upsertMenuItem(item)
        if (isOnline()) {
            val synced = SupabaseClient.createMenuItem(item)
            if (!synced) queueMenuUpsert(item)
            synced
        } else {
            queueMenuUpsert(item)
            true
        }
    }

    suspend fun updateMenuItem(item: MenuItem): Boolean = withContext(Dispatchers.IO) {
        dbHelper.upsertMenuItem(item)
        if (isOnline()) {
            val synced = SupabaseClient.updateMenuItem(item)
            if (!synced) queueMenuUpsert(item)
            synced
        } else {
            queueMenuUpsert(item)
            true
        }
    }

    suspend fun removeMenuItem(item: MenuItem): Boolean = withContext(Dispatchers.IO) {
        if (isOnline()) {
            val removed = SupabaseClient.deleteMenuItem(item.id)
            dbHelper.deleteMenuItem(item.id)
            if (!removed) queueMenuDelete(item)
            removed
        } else {
            dbHelper.deleteMenuItem(item.id)
            queueMenuDelete(item)
            true
        }
    }

    suspend fun getMenuItemsForTable(tableId: String): List<MenuItem> = withContext(Dispatchers.IO) {
        val session = dbHelper.getTableSessionById(tableId)
        if (session == null) return@withContext emptyList()
        getMenuItemsForVenue(session.venueId)
    }

    suspend fun getVenues(): List<Venue> = withContext(Dispatchers.IO) {
        val cachedVenues = dbHelper.getAllVenues()
        if (isOnline()) {
            syncPendingOperations()
            syncPendingReservations()
            val remoteSessionsResult = SupabaseClient.getTableSessions()
            val remoteSessions = remoteSessionsResult.orEmpty()
            val remoteDtos = SupabaseClient.getVenues()
            if (remoteSessionsResult != null) {
                remoteSessions.forEach(dbHelper::addTableSession)
                dbHelper.deleteTableSessionsExcept(remoteSessions.map { it.id }.toSet() + pendingTableSessionIds())
            }
            if (remoteDtos != null) {
                if (remoteDtos.isNotEmpty()) {
                    remoteDtos.map { dto ->
                        val visitors = remoteSessions
                            .filter { it.venueId == dto.id }
                            .flatMap { session -> listOf(session.hostInitials) + session.members.map { it.initials } }
                            .filter { it.isNotBlank() }
                            .distinct()
                            .take(5)
                        val tableCategories = remoteSessions
                            .filter { it.venueId == dto.id }
                            .flatMap { it.tags }
                            .map { it.trim() }
                            .filter { it.isNotBlank() && !it.equals("Published", ignoreCase = true) }
                            .distinct()
                        Venue(
                            id = dto.id,
                            name = dto.name,
                            category = cleanVenueCategory(dto.category),
                            address = cleanVenueAddress(dto.address),
                            distanceKm = dto.distanceKm,
                            rating = dto.rating,
                            reviewCount = dto.reviewCount,
                            priceRange = cleanVenuePriceRange(dto.priceRange),
                            operatingHours = dto.operatingHours,
                            imageRes = R.drawable.ic_launcher_foreground,
                            imageUrl = dto.imageUrl,
                            amenities = dto.amenities,
                            activeBoothsCount = dto.activeBoothsCount,
                            isVerifiedPartner = dto.isVerifiedPartner,
                            latitude = dto.latitude,
                            longitude = dto.longitude,
                            visitorInitials = visitors,
                            tableCategories = tableCategories
                        )
                    }.forEach(dbHelper::upsertVenue)
                }
                dbHelper.deleteVenuesExcept(remoteDtos.map { it.id }.toSet() + pendingVenueIds())
            }
        }
        val cachedSessions = dbHelper.getAllTableSessions()
        val localVenues = dbHelper.getAllVenues().ifEmpty { cachedVenues }
        localVenues.map { venue ->
            val visitors = cachedSessions
                .filter { it.venueId == venue.id }
                .flatMap { session -> listOf(session.hostInitials) + session.members.map { it.initials } }
                .filter { it.isNotBlank() }
                .distinct()
                .take(5)
            val tableCategories = cachedSessions
                .filter { it.venueId == venue.id }
                .flatMap { it.tags }
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.equals("Published", ignoreCase = true) }
                .distinct()
            venue.withoutPlaceholderFields().copy(visitorInitials = visitors, tableCategories = tableCategories)
        }
    }

    suspend fun getVenueById(venueId: String): Venue? = withContext(Dispatchers.IO) {
        dbHelper.getVenueById(venueId)?.withoutPlaceholderFields()
    }

    suspend fun updateVenueProfile(venue: Venue): Boolean = withContext(Dispatchers.IO) {
        if (!isOnline()) {
            dbHelper.upsertVenue(venue)
            queueVenueUpdate(venue)
            return@withContext true
        }
        val ok = SupabaseClient.updateVenue(
            venueId = venue.id,
            name = venue.name,
            category = venue.category,
            address = venue.address,
            operatingHours = venue.operatingHours,
            priceRange = venue.priceRange,
            latitude = venue.latitude,
            longitude = venue.longitude,
            amenities = venue.amenities,
            imageUrl = venue.imageUrl
        )
        dbHelper.upsertVenue(venue)
        if (!ok) queueVenueUpdate(venue)
        ok
    }

    suspend fun getTableSessionsForVenue(venueId: String): List<TableSession> = withContext(Dispatchers.IO) {
        val cachedSessions = dbHelper.getTableSessionsByVenue(venueId)
        if (isOnline()) {
            syncPendingOperations()
            val remote = SupabaseClient.getTableSessions()
            if (remote != null) {
                val venueSessions = remote.filter { it.venueId == venueId }
                venueSessions.forEach(dbHelper::addTableSession)
                dbHelper.deleteTableSessionsExcept(
                    venueSessions.map { it.id }.toSet() + pendingTableSessionIds(),
                    venueId = venueId
                )
            }
        }
        dbHelper.getTableSessionsByVenue(venueId).ifEmpty { cachedSessions }
    }

    suspend fun getTableSessionById(sessionId: String): TableSession? = withContext(Dispatchers.IO) {
        dbHelper.getTableSessionById(sessionId)
    }

    suspend fun getAllTableSessions(): List<TableSession> = withContext(Dispatchers.IO) {
        dbHelper.getAllTableSessions()
    }

    private fun pendingReservationTicketCodes(): Set<String> =
        dbHelper.getPendingOperations()
            .filter { it.type in setOf("RESERVATION_PAID", "RESERVATION_CHECKIN", "RESERVATION_FINISH") }
            .mapNotNull { operation ->
                runCatching { JSONObject(operation.payload).optString("ticket_code") }.getOrNull()
            }
            .filter { it.isNotBlank() }
            .toSet()

    suspend fun hasPendingReservationSync(ticketCode: String): Boolean = withContext(Dispatchers.IO) {
        ticketCode in pendingReservationTicketCodes() || ticketCode in dbHelper.getPendingReservations().map { it.ticketCode }
    }

    suspend fun getAllReservations(): List<ReservationTicket> = withContext(Dispatchers.IO) {
        val cachedReservations = dbHelper.getAllReservations()
        if (isOnline()) syncPendingOperations()
        val protectedTickets = pendingReservationTicketCodes()
        SupabaseClient.getReservations()?.forEach {
            if (it.ticketCode !in protectedTickets) {
                dbHelper.insertOrUpdateReservation(it, syncStatus = "SYNCED")
            }
        }
        dbHelper.getAllReservations().ifEmpty { cachedReservations }
    }

    suspend fun getReservationsForVenue(venueId: String): List<ReservationTicket> = withContext(Dispatchers.IO) {
        val cachedReservations = dbHelper.getReservationsForVenueId(venueId)
        if (isOnline()) syncPendingOperations()
        val protectedTickets = pendingReservationTicketCodes()
        SupabaseClient.getReservations()?.forEach {
            if (it.ticketCode !in protectedTickets) {
                dbHelper.insertOrUpdateReservation(it, syncStatus = "SYNCED")
            }
        }
        dbHelper.getReservationsForVenueId(venueId).ifEmpty { cachedReservations }
    }

    suspend fun getReservationByCode(ticketCode: String): ReservationTicket? = withContext(Dispatchers.IO) {
        getAllReservations().firstOrNull { it.ticketCode == ticketCode }
    }

    suspend fun getLatestReservation(): ReservationTicket? = withContext(Dispatchers.IO) {
        val currentUser = SupabaseClient.currentUserId()
        dbHelper.getAllReservations().firstOrNull { currentUser == null || it.userId == currentUser }
    }

    suspend fun getActiveReservation(): ReservationTicket? = withContext(Dispatchers.IO) {
        val currentUser = SupabaseClient.currentUserId()
        getAllReservations().firstOrNull {
            (currentUser == null || it.userId == currentUser) &&
                it.status in setOf("ACTIVE", "CHECKED_IN")
        }
    }

    suspend fun getReservationHistory(): List<ReservationTicket> = withContext(Dispatchers.IO) {
        val currentUser = SupabaseClient.currentUserId()
        dbHelper.getReservationHistory().filter { currentUser == null || it.userId == currentUser }
    }

    suspend fun finishReservation(ticketCode: String) = withContext(Dispatchers.IO) {
        dbHelper.finishReservation(ticketCode)
        if (!isOnline() || !SupabaseClient.finishReservation(ticketCode)) {
            dbHelper.enqueueOperation("reservation-finish-$ticketCode", "RESERVATION_FINISH", JSONObject().put("ticket_code", ticketCode).toString())
        }
    }

    suspend fun finishReservationsForTable(venueId: String, areaName: String) = withContext(Dispatchers.IO) {
        dbHelper.finishReservationsForTable(venueId, areaName)
        val synced = isOnline() && SupabaseClient.finishReservationsForTable(venueId, areaName)
        if (!synced) {
            dbHelper.enqueueOperation(
                "reservations-finish-$venueId-${areaName.hashCode()}",
                "RESERVATIONS_FINISH_TABLE",
                JSONObject().put("venue_id", venueId).put("area_name", areaName).toString()
            )
        }
    }

    suspend fun updateTableStatus(sessionId: String, status: String, circleTitle: String?) = withContext(Dispatchers.IO) {
        dbHelper.updateTableStatus(sessionId, status, circleTitle)
        if (isOnline()) {
            if (!SupabaseClient.updateTableStatus(sessionId, status, circleTitle)) {
                dbHelper.enqueueOperation(
                    "table-status-$sessionId",
                    "TABLE_STATUS",
                    JSONObject().apply {
                        put("id", sessionId)
                        put("status", status)
                        circleTitle?.let { put("title", it) }
                    }.toString()
                )
            }
        } else {
            dbHelper.enqueueOperation(
                "table-status-$sessionId",
                "TABLE_STATUS",
                JSONObject().apply {
                    put("id", sessionId)
                    put("status", status)
                    circleTitle?.let { put("title", it) }
                }.toString()
            )
        }
    }

    suspend fun resetHostedTableForReservation(ticket: ReservationTicket) = withContext(Dispatchers.IO) {
        val currentUser = SupabaseClient.currentUserId() ?: return@withContext
        val hostedSession = dbHelper.getAllTableSessions().firstOrNull { session ->
            session.hostUserId == currentUser &&
                (ticket.venueId.isNullOrBlank() || session.venueId == ticket.venueId) &&
                "${session.tableNumber} • ${session.locationArea}" == ticket.areaName
        }
        hostedSession?.let { updateTableStatus(it.id, "Available", "Table") }
    }

    suspend fun updateTableTags(sessionId: String, tags: List<String>) = withContext(Dispatchers.IO) {
        dbHelper.updateTableTags(sessionId, tags)
        if (isOnline() && !SupabaseClient.updateTableTags(sessionId, tags)) {
            dbHelper.enqueueOperation("table-tags-$sessionId", "TABLE_TAGS", JSONObject().apply {
                put("id", sessionId); put("tags", tags.joinToString("|||"))
            }.toString())
        } else if (!isOnline()) {
            dbHelper.enqueueOperation("table-tags-$sessionId", "TABLE_TAGS", JSONObject().apply {
                put("id", sessionId); put("tags", tags.joinToString("|||"))
            }.toString())
        }
    }

    suspend fun updateSportsSettings(sessionId: String, playerLimit: Int, courtPrice: Int) = withContext(Dispatchers.IO) {
        dbHelper.updateSportsSettings(sessionId, playerLimit, courtPrice)
        if (isOnline() && !SupabaseClient.updateSportsSettings(sessionId, playerLimit, courtPrice)) {
            dbHelper.enqueueOperation("table-sport-$sessionId", "TABLE_SPORT", JSONObject().apply {
                put("id", sessionId); put("player_limit", playerLimit); put("court_price", courtPrice)
            }.toString())
        } else if (!isOnline()) {
            dbHelper.enqueueOperation("table-sport-$sessionId", "TABLE_SPORT", JSONObject().apply {
                put("id", sessionId); put("player_limit", playerLimit); put("court_price", courtPrice)
            }.toString())
        }
    }

    suspend fun markSportsSeatPaid(sessionId: String, seatNumber: Int): Boolean = withContext(Dispatchers.IO) {
        val session = dbHelper.markMemberPaid(sessionId, seatNumber) ?: return@withContext false
        if (!isOnline()) {
            dbHelper.enqueueOperation("sports-payment-$sessionId-$seatNumber", "SPORT_PAYMENT", JSONObject().apply {
                put("session_id", sessionId); put("seat_number", seatNumber)
            }.toString())
            return@withContext true
        }
        val synced = SupabaseClient.markTableMemberPaid(sessionId, seatNumber)
        if (!synced) dbHelper.enqueueOperation("sports-payment-$sessionId-$seatNumber", "SPORT_PAYMENT", JSONObject().apply {
            put("session_id", sessionId); put("seat_number", seatNumber)
        }.toString())
        synced
    }

    suspend fun addTableSession(session: TableSession): Boolean = withContext(Dispatchers.IO) {
        dbHelper.addTableSession(session)
        if (isOnline()) {
            val synced = SupabaseClient.createTableSession(session)
            if (!synced) queueTableCreate(session)
            synced
        } else {
            queueTableCreate(session)
            false
        }
    }

    suspend fun bookSeat(sessionId: String, seatNumber: Int, guestName: String, guestInitials: String, hostUserId: String? = null): TableSession? = withContext(Dispatchers.IO) {
        val localSession = dbHelper.getTableSessionById(sessionId) ?: return@withContext null
        val localCapacity = localSession.capacity()
        if (localSession.closedAt != null || localSession.circleType == "Booked" ||
            localSession.filledSeats >= localCapacity || seatNumber !in 1..localCapacity ||
            localSession.memberAtSeat(seatNumber) != null
        ) return@withContext null
        val offline = !isOnline()
        if (!offline) {
            val remoteBooked = SupabaseClient.bookTableSession(sessionId, seatNumber, guestName, guestInitials)
            if (!remoteBooked) return@withContext null
        }
        val updated = dbHelper.bookSeat(sessionId, seatNumber, guestName, guestInitials, hostUserId) ?: return@withContext null
        if (offline) {
            val payload = JSONObject().apply {
                put("session_id", sessionId)
                put("seat_number", seatNumber)
                put("guest_name", guestName)
                put("guest_initials", guestInitials)
            }
            dbHelper.enqueueOperation("table-seat-$sessionId-$seatNumber", "TABLE_BOOK_SEAT", payload.toString())
        }
        updated
    }

    suspend fun submitReservation(ticket: ReservationTicket): Boolean = withContext(Dispatchers.IO) {
        if (isOnline()) {
            val uploaded = SupabaseClient.createReservation(ticket)
            if (uploaded) {
                dbHelper.insertOrUpdateReservation(ticket, syncStatus = "SYNCED")
                return@withContext true
            }
        }

        dbHelper.insertOrUpdateReservation(ticket, syncStatus = "PENDING")
        true
    }

    suspend fun submitReview(venueId: String, reservationId: String, rating: Int, body: String, tags: List<String>): Boolean = withContext(Dispatchers.IO) {
        dbHelper.savePendingReview(venueId, reservationId, rating, body, tags)
        val payload = JSONObject().apply {
            put("venue_id", venueId)
            put("reservation_id", reservationId)
            put("rating", rating.coerceIn(1, 5))
            put("body", body)
            put("tags", tags.joinToString("|||"))
        }
        val synced = isOnline() && SupabaseClient.createReview(venueId, reservationId, rating, body, tags)
        if (!synced) {
            dbHelper.enqueueOperation("review-$reservationId", "REVIEW_CREATE", payload.toString())
        } else {
            dbHelper.removePendingReview(reservationId)
        }
        true
    }

    suspend fun markReservationPaid(ticketCode: String, amount: Int, itemsSummary: String): Boolean = withContext(Dispatchers.IO) {
        dbHelper.markReservationPaid(ticketCode, amount, itemsSummary)
        val synced = isOnline() && SupabaseClient.markReservationPaid(ticketCode, amount, itemsSummary)
        if (!synced) {
            val payload = JSONObject().apply {
                put("ticket_code", ticketCode)
                put("amount", amount)
                put("items_summary", itemsSummary)
            }
            dbHelper.enqueueOperation("reservation-paid-$ticketCode", "RESERVATION_PAID", payload.toString())
        }
        true
    }

    suspend fun syncPendingReservations() = withContext(Dispatchers.IO) {
        if (!isOnline()) return@withContext
        val pending = dbHelper.getPendingReservations()
        for (item in pending) {
            val success = SupabaseClient.createReservation(item)
            if (success) {
                dbHelper.markReservationSynced(item.ticketCode)
            } else {
                dbHelper.recordReservationSyncFailure(item.ticketCode)
            }
        }
    }

    private fun queueMenuUpsert(item: MenuItem) {
        val payload = JSONObject().apply {
            put("id", item.id)
            put("venue_id", item.venueId)
            put("name", item.name)
            put("category", item.category)
            put("description", item.description)
            put("price", item.price)
            put("image_res", item.imageRes)
            item.imageUrl?.let { put("image_url", it) }
        }
        dbHelper.enqueueOperation("menu-upsert-${item.id}", "MENU_UPSERT", payload.toString())
    }

    private fun queueMenuDelete(item: MenuItem) {
        dbHelper.enqueueOperation(
            "menu-delete-${item.id}",
            "MENU_DELETE",
            JSONObject().put("id", item.id).toString()
        )
    }

    private fun queueVenueUpdate(venue: Venue) {
        val payload = JSONObject().apply {
            put("id", venue.id)
            put("name", venue.name)
            put("category", venue.category)
            put("address", venue.address)
            put("operating_hours", venue.operatingHours)
            put("price_range", venue.priceRange)
            put("latitude", venue.latitude)
            put("longitude", venue.longitude)
            put("amenities", venue.amenities.joinToString("|||"))
            venue.imageUrl?.let { put("image_url", it) }
        }
        dbHelper.enqueueOperation("venue-update-${venue.id}", "VENUE_UPDATE", payload.toString())
    }

    private fun queueTableCreate(session: TableSession) {
        val payload = JSONObject().apply {
            put("id", session.id)
            put("venue_id", session.venueId)
            put("table_number", session.tableNumber)
            put("location_area", session.locationArea)
            put("title", session.title)
            put("circle_type", session.circleType)
            put("host_name", session.hostName)
            put("host_role", session.hostRole)
            put("host_initials", session.hostInitials)
            put("total_seats", session.totalSeats)
            put("filled_seats", session.filledSeats)
            put("visibility", session.visibility)
            put("description", session.description)
            put("is_sport", session.isSport)
            put("court_price", session.courtPrice)
            put("player_limit", session.playerLimit)
            put("pricing_mode", session.pricingMode)
            put("availability_start", session.availabilityStart)
            put("availability_end", session.availabilityEnd)
            put("tags", session.tags.joinToString("|||"))
            session.hostUserId?.let { put("host_user_id", it) }
            session.openedAt?.let { put("opened_at", it) }
        }
        dbHelper.enqueueOperation("table-create-${session.id}", "TABLE_CREATE", payload.toString())
    }

    private suspend fun syncPendingOperations() {
        if (!isOnline()) return
        for (operation in dbHelper.getPendingOperations()) {
            val payload = runCatching { JSONObject(operation.payload) }.getOrNull()
            if (payload == null) {
                dbHelper.removeOperation(operation.id)
                continue
            }
            val synced = when (operation.type) {
                "MENU_UPSERT" -> SupabaseClient.createMenuItem(
                    MenuItem(
                        id = payload.getString("id"),
                        name = payload.getString("name"),
                        category = payload.optString("category"),
                        description = payload.optString("description"),
                        price = payload.optInt("price"),
                        imageRes = payload.optInt("image_res", R.drawable.ic_launcher_foreground),
                        venueId = payload.getString("venue_id"),
                        imageUrl = payload.optString("image_url").takeIf { it.isNotBlank() }
                    )
                )
                "MENU_DELETE" -> SupabaseClient.deleteMenuItem(payload.getString("id"))
                "VENUE_UPDATE" -> SupabaseClient.updateVenue(
                    venueId = payload.getString("id"),
                    name = payload.getString("name"),
                    category = payload.getString("category"),
                    address = payload.getString("address"),
                    operatingHours = payload.getString("operating_hours"),
                    priceRange = payload.getString("price_range"),
                    latitude = payload.optDouble("latitude"),
                    longitude = payload.optDouble("longitude"),
                    amenities = payload.optString("amenities").split("|||").filter { it.isNotBlank() },
                    imageUrl = payload.optString("image_url").takeIf { it.isNotBlank() }
                )
                "TABLE_CREATE" -> SupabaseClient.createTableSession(
                    TableSession(
                        id = payload.getString("id"),
                        venueId = payload.getString("venue_id"),
                        tableNumber = payload.getString("table_number"),
                        locationArea = payload.getString("location_area"),
                        title = payload.getString("title"),
                        circleType = payload.getString("circle_type"),
                        hostName = payload.getString("host_name"),
                        hostRole = payload.getString("host_role"),
                        hostInitials = payload.getString("host_initials"),
                        totalSeats = payload.getInt("total_seats"),
                        filledSeats = payload.getInt("filled_seats"),
                        tags = payload.optString("tags").split("|||").filter { it.isNotBlank() },
                        members = emptyList(),
                        hostUserId = payload.optString("host_user_id").takeIf { it.isNotBlank() },
                        visibility = payload.optString("visibility", "PUBLIC"),
                        description = payload.optString("description"),
                        openedAt = payload.optString("opened_at").takeIf { it.isNotBlank() },
                        isSport = payload.optBoolean("is_sport", false),
                        courtPrice = payload.optInt("court_price", 0),
                        playerLimit = payload.optInt("player_limit", 0),
                        pricingMode = payload.optString("pricing_mode", "PER_HOUR"),
                        availabilityStart = payload.optString("availability_start", ""),
                        availabilityEnd = payload.optString("availability_end", "")
                    )
                )
                "RESERVATION_CHECKIN" -> SupabaseClient.checkInReservation(payload.getString("ticket_code"))
                "RESERVATION_FINISH" -> SupabaseClient.finishReservation(payload.getString("ticket_code"))
                "RESERVATIONS_FINISH_TABLE" -> SupabaseClient.finishReservationsForTable(payload.getString("venue_id"), payload.getString("area_name"))
                "RESERVATION_PAID" -> SupabaseClient.markReservationPaid(
                    payload.getString("ticket_code"),
                    payload.optInt("amount"),
                    payload.optString("items_summary")
                )
                "TABLE_BOOK_SEAT" -> SupabaseClient.bookTableSession(
                    payload.getString("session_id"),
                    payload.getInt("seat_number"),
                    payload.getString("guest_name"),
                    payload.getString("guest_initials")
                )
                "TABLE_STATUS" -> SupabaseClient.updateTableStatus(
                    payload.getString("id"), payload.getString("status"), payload.optString("title").takeIf { it.isNotBlank() }
                )
                "TABLE_TAGS" -> SupabaseClient.updateTableTags(
                    payload.getString("id"), payload.optString("tags").split("|||").filter { it.isNotBlank() }
                )
                "TABLE_SPORT" -> SupabaseClient.updateSportsSettings(
                    payload.getString("id"), payload.optInt("player_limit", 1), payload.optInt("court_price", 0)
                )
                "SPORT_PAYMENT" -> SupabaseClient.markTableMemberPaid(
                    payload.getString("session_id"), payload.optInt("seat_number", 0)
                )
                "REVIEW_CREATE" -> SupabaseClient.createReview(
                    payload.getString("venue_id"),
                    payload.getString("reservation_id"),
                    payload.getInt("rating"),
                    payload.optString("body"),
                    payload.optString("tags").split("|||").filter { it.isNotBlank() }
                )
                else -> true
            }
            if (synced) {
                if (operation.type == "RESERVATION_CHECKIN") {
                    dbHelper.markReservationCheckedIn(payload.getString("ticket_code"))
                }
                if (operation.type == "REVIEW_CREATE") {
                    dbHelper.removePendingReview(payload.getString("reservation_id"))
                }
                dbHelper.removeOperation(operation.id)
            } else {
                val attempts = dbHelper.recordOperationFailure(operation.id)
                if (operation.type == "TABLE_BOOK_SEAT" && attempts >= 1) {
                    val remoteSessions = SupabaseClient.getTableSessions()
                    val remoteSession = remoteSessions?.firstOrNull { it.id == payload.optString("session_id") }
                    val seatNumber = payload.optInt("seat_number", -1)
                    val conflict = remoteSession?.let { remote ->
                        remote.closedAt != null ||
                            remote.circleType == "Booked" ||
                            remote.filledSeats >= remote.capacity() ||
                            remote.memberAtSeat(seatNumber) != null ||
                            seatNumber !in 1..remote.capacity()
                    } == true
                    if (conflict) {
                        dbHelper.removeSeatReservation(payload.optString("session_id"), seatNumber)
                        dbHelper.removeOperation(operation.id)
                        Log.w("BoothRepository", "Removed stale offline seat booking ${operation.id}")
                        continue
                    }
                }
                if (attempts >= SYNC_RETRY_WARNING_ATTEMPTS) {
                    Log.w("BoothRepository", "Keeping pending ${operation.type} (${operation.id}) after $attempts failed attempts")
                }
            }
        }
    }
}
