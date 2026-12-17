package org.umn.booth.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.umn.booth.data.model.MenuItem
import org.umn.booth.data.model.ReservationTicket
import org.umn.booth.data.model.TableSession
import org.umn.booth.data.model.Venue
import org.umn.booth.data.repository.BoothRepository

data class MerchantDashboardState(
    val venue: Venue? = null,
    val tables: List<TableSession> = emptyList(),
    val orders: List<ReservationTicket> = emptyList(),
    val menuItems: List<MenuItem> = emptyList(),
    val isLoading: Boolean = true,
    val syncStatus: String = "Offline",
    val message: String? = null
)

class MerchantDashboardViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BoothRepository(application)
    private val _state = MutableStateFlow(MerchantDashboardState())
    val state: StateFlow<MerchantDashboardState> = _state.asStateFlow()

    fun refresh(venueId: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, syncStatus = repository.syncStatusLabel())
            repository.getVenues()
            val currentVenue = repository.getVenueById(venueId)
            val tables = repository.getTableSessionsForVenue(venueId)
            val orders = currentVenue?.let { repository.getReservationsForVenue(it.name) }.orEmpty()
            val menu = repository.getMenuItemsForVenue(venueId)
            _state.value = MerchantDashboardState(
                venue = currentVenue,
                tables = tables,
                orders = orders,
                menuItems = menu,
                isLoading = false,
                syncStatus = repository.syncStatusLabel()
            )
        }
    }

    fun checkIn(ticketCode: String, venueId: String, onResult: (Boolean, ReservationTicket?, String?) -> Unit) {
        viewModelScope.launch {
            val accepted = repository.checkInReservation(ticketCode, venueId)
            val ticket = if (accepted) repository.getReservationByCode(ticketCode) else null
            val photoUrl = ticket?.userId?.let { org.umn.booth.data.network.SupabaseClient.getProfileAvatarUrl(it) }
            _state.value = _state.value.copy(syncStatus = repository.syncStatusLabel())
            onResult(accepted, ticket, photoUrl)
            refresh(venueId)
        }
    }

    fun saveMenu(item: MenuItem, editing: Boolean, venueId: String) {
        viewModelScope.launch {
            val saved = if (editing) repository.updateMenuItem(item) else repository.saveMenuItem(item)
            _state.value = _state.value.copy(message = if (saved) "Menu saved" else "Menu queued for sync", syncStatus = repository.syncStatusLabel())
            refresh(venueId)
        }
    }

    fun deleteMenu(item: MenuItem, venueId: String) {
        viewModelScope.launch {
            repository.removeMenuItem(item)
            refresh(venueId)
        }
    }

    fun addSpace(session: TableSession, venueId: String) {
        viewModelScope.launch {
            val saved = repository.addTableSession(session)
            _state.value = _state.value.copy(message = if (saved) "Space published" else "Space saved offline", syncStatus = repository.syncStatusLabel())
            refresh(venueId)
        }
    }

    fun updateProfile(venue: Venue, venueId: String) {
        viewModelScope.launch {
            val saved = repository.updateVenueProfile(venue)
            _state.value = _state.value.copy(message = if (saved) "Venue profile saved" else "Profile queued for sync", syncStatus = repository.syncStatusLabel())
            refresh(venueId)
        }
    }
}
