package org.umn.booth.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.umn.booth.data.model.TableSession
import org.umn.booth.data.model.Venue
import org.umn.booth.data.repository.BoothRepository

data class VenueDetailUiState(
    val venue: Venue? = null,
    val openTables: List<TableSession> = emptyList(),
    val isLoading: Boolean = false
)

class VenueDetailViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BoothRepository(application)

    private val _uiState = MutableStateFlow(VenueDetailUiState())
    val uiState: StateFlow<VenueDetailUiState> = _uiState.asStateFlow()

    fun loadVenue(venueId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val venue = repository.getVenueById(venueId)
                ?: repository.getVenues().firstOrNull { it.id == venueId }
            val tables = repository.getTableSessionsForVenue(venue?.id ?: venueId)
            val hostedTables = tables.filter {
                it.hostName.isNotBlank() && it.filledSeats > 0 &&
                    it.filledSeats < it.totalSeats && it.circleType != "Booked" && it.closedAt == null
            }
            _uiState.update {
                it.copy(
                    venue = venue,
                    openTables = hostedTables,
                    isLoading = false
                )
            }
        }
    }
}
