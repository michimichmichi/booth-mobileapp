package org.umn.booth.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.umn.booth.data.model.MenuItem
import org.umn.booth.data.model.ReservationTicket
import org.umn.booth.data.model.TableSession
import org.umn.booth.data.model.Venue
import org.umn.booth.data.model.capacity
import org.umn.booth.data.model.firstFreeSeat
import org.umn.booth.data.model.isSportCategory
import org.umn.booth.data.repository.BoothRepository
import org.umn.booth.data.network.SupabaseClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class FloorPlanUiState(
    val isLoading: Boolean = true,
    val session: TableSession? = null,
    val venue: Venue? = null,
    val availableSessions: List<TableSession> = emptyList(),
    val selectedSeatNumber: Int = 4,
    val quantities: Map<String, Int> = emptyMap(),
    val menuItems: List<MenuItem> = emptyList(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
) {
    val subtotal: Int
        get() {
            return menuItems.sumOf { (quantities[it.id] ?: 0) * it.price }
        }

    val totalItems: Int
        get() = menuItems.sumOf { quantities[it.id] ?: 0 }
}

class FloorPlanViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BoothRepository(application)

    private val _uiState = MutableStateFlow(FloorPlanUiState())
    val uiState: StateFlow<FloorPlanUiState> = _uiState.asStateFlow()

    fun loadTableAndVenue(targetId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.getVenues()
            val directVenue = repository.getVenueById(targetId)
            val directSession = repository.getTableSessionById(targetId)
            val resolvedVenueId = directVenue?.id ?: directSession?.venueId ?: targetId



            val venueTables = repository.getTableSessionsForVenue(resolvedVenueId)
            val availableTables = venueTables.filter {
                it.closedAt == null && it.circleType != "Booked" && it.filledSeats < it.capacity()
            }

            val venue = directVenue ?: repository.getVenueById(resolvedVenueId)
            val currentUserId = SupabaseClient.currentUserId()
            val isHost = directSession?.hostUserId != null && directSession.hostUserId == currentUserId
            val directOpenable = directSession != null &&
                directSession.closedAt == null &&
                (directSession.circleType != "Booked" || isHost) &&
                (directSession.filledSeats < directSession.capacity() || isHost)
            // Opening a venue starts with an unhosted space so the customer can become its host.
            // Opening an existing table still uses the direct hosted session.
            val session = when {
                directSession != null -> if (directOpenable) directSession else null
                else -> availableTables.firstOrNull { it.hostName.isBlank() } ?: availableTables.firstOrNull()
            }
            val unavailableError = when {
                directSession != null && !directOpenable -> "This table is no longer available."
                venue == null -> "Venue not found."
                else -> null
            }
            val remoteMenu = session?.let { repository.getMenuItemsForTable(it.id) }.orEmpty()

            val nextOpenSeat = session?.firstFreeSeat() ?: 1

            _uiState.update {
                it.copy(
                    session = session,
                    venue = venue,
                    availableSessions = availableTables,
                    menuItems = remoteMenu,
                    quantities = emptyMap(),
                    selectedSeatNumber = nextOpenSeat,
                    errorMessage = unavailableError,
                    isLoading = false
                )
            }
        }
    }

    fun selectTable(session: TableSession) {
        val nextOpenSeat = session.firstFreeSeat() ?: 1
        _uiState.update {
            it.copy(session = session, selectedSeatNumber = nextOpenSeat)
        }
    }

    fun selectSeat(seatNumber: Int) {
        _uiState.update { it.copy(selectedSeatNumber = seatNumber) }
    }

    fun updateQty(itemId: String, delta: Int) {
        _uiState.update { state ->
            val next = (state.quantities[itemId] ?: 0) + delta
            state.copy(quantities = state.quantities + (itemId to next.coerceIn(0, 10)))
        }
    }

    fun confirmReservation(
        guestName: String,
        guestInitials: String,
        tableCategories: List<String> = emptyList(),
        sportPlayerLimit: Int? = null,
        onSuccess: (String) -> Unit
    ) {
        if (_uiState.value.isSubmitting) return
        val state = _uiState.value
        val selectedSeatNumber = state.selectedSeatNumber
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            if (!SupabaseClient.isAuthenticated()) {
                _uiState.update { it.copy(isSubmitting = false, errorMessage = "Please sign in before booking a seat.") }
                return@launch
            }
            if (repository.getActiveReservation() != null) {
                _uiState.update { it.copy(isSubmitting = false, errorMessage = "You already have an active reservation. Finish it before booking another seat.") }
                return@launch
            }
            val venue = state.venue ?: run {
                _uiState.update { it.copy(isSubmitting = false) }
                return@launch
            }
            val vName = venue.name
            val currentSession = state.session ?: run {
                _uiState.update { it.copy(isSubmitting = false) }
                return@launch
            }
            val sportSession = currentSession.isSport || isSportCategory(venue.category)
            val requestedLimit = sportPlayerLimit ?: currentSession.playerLimit
            val effectiveSportLimit = if (sportSession && requestedLimit > 0) {
                requestedLimit.coerceAtMost(currentSession.totalSeats.coerceAtLeast(1))
            } else 0
            if (sportSession && effectiveSportLimit <= 0) {
                _uiState.update { it.copy(isSubmitting = false, errorMessage = "Set a maximum player limit before opening this sports session.") }
                return@launch
            }
            if (sportSession && effectiveSportLimit > 0 && currentSession.filledSeats >= effectiveSportLimit) {
                _uiState.update { it.copy(isSubmitting = false, errorMessage = "This sports session has reached its player limit.") }
                return@launch
            }
            val tNum = currentSession.tableNumber
            val area = currentSession.locationArea
            // The pass identifier is generated locally so it is available offline, but it is
            // globally unique when it is later uploaded to the reservations table.
            val code = "BTH-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase(Locale.US)}"

            // 1. Update the actual table session in SQLite & memory:
            var displaySession = withContext(NonCancellable) {
                var booked = repository.bookSeat(
                    sessionId = currentSession.id,
                    seatNumber = selectedSeatNumber,
                    guestName = guestName,
                    guestInitials = guestInitials,
                    hostUserId = SupabaseClient.currentUserId()
                )
                if (booked == null) {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = "Could not book this seat. Check your connection or choose another seat."
                        )
                    }
                    return@withContext null
                }
                // Update sports settings after booking so the first booker is already the host
                // and the Supabase row update passes the host/merchant RLS policy.
                if (sportSession && effectiveSportLimit > 0 &&
                    (currentSession.playerLimit != effectiveSportLimit || !currentSession.isSport)
                ) {
                    repository.updateSportsSettings(currentSession.id, effectiveSportLimit, currentSession.courtPrice)
                    booked = booked.copy(isSport = true, playerLimit = effectiveSportLimit)
                }
                if (tableCategories.isNotEmpty()) {
                    repository.updateTableTags(currentSession.id, (currentSession.tags + tableCategories).distinct())
                    booked = booked.copy(tags = (currentSession.tags + tableCategories).distinct())
                }

                // 2. Build the real item summary
                val itemsList = mutableListOf<String>()
                state.menuItems.filter { (state.quantities[it.id] ?: 0) > 0 }.forEach { item ->
                    itemsList.add("${state.quantities[item.id]}x ${item.name}")
                }
                val summary = if (itemsList.isNotEmpty()) itemsList.joinToString(", ") else "Seat booking (no pre-order)"

                val playersAfterJoin = if (sportSession) currentSession.filledSeats + 1 else 0
                val courtShare = if (sportSession && currentSession.courtPrice > 0 && playersAfterJoin > 0) {
                    if (currentSession.pricingMode == "PER_PERSON") currentSession.courtPrice
                else(currentSession.courtPrice + playersAfterJoin - 1) / playersAfterJoin
                } else 0
                val ticket = ReservationTicket(
                    ticketCode = code,
                    venueName = vName,
                    areaName = "$tNum • $area",
                    arrivalTime = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date()),
                    assignedSeat = "Seat #$selectedSeatNumber",
                    isPaid = false,
                    // Payment is intentionally out of scope for this campus build. Never invent a
                    // seat price when the customer did not order a menu item.
                    totalAmount = state.subtotal + courtShare,
                    itemsSummary = if (courtShare > 0) "$summary · Court share Rp ${String.format("%,d", courtShare).replace(',', '.')}" else summary,
                    userId = SupabaseClient.currentUserId(),
                    venueId = state.venue?.id ?: currentSession.venueId
                )

                // 3. Save ticket to local SQLite and sync with Supabase
                repository.submitReservation(ticket)
                booked
            } ?: return@launch
            _uiState.update { it.copy(session = displaySession, isSubmitting = false) }
            if (isActive) onSuccess(code)
        }
    }

    private var endingSession = false

    fun endHostedSession(onFinished: () -> Unit) {
        if (endingSession) return
        val session = _uiState.value.session
        val currentUser = SupabaseClient.currentUserId()
        if (session == null || currentUser == null || session.hostUserId != currentUser) {
            _uiState.update { it.copy(errorMessage = "Only the table host can end this session.") }
            return
        }
        endingSession = true
        viewModelScope.launch {
            repository.updateTableStatus(session.id, "Available", "Table")
            _uiState.update { it.copy(session = null, availableSessions = emptyList()) }
            onFinished()
        }
    }
}
