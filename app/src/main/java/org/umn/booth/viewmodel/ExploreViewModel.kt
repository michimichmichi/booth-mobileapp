package org.umn.booth.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.umn.booth.data.location.LocationHelper
import org.umn.booth.data.location.UserLocation
import org.umn.booth.data.model.Venue
import org.umn.booth.data.repository.BoothRepository

data class ExploreUiState(
    val venues: List<Venue> = emptyList(),
    val filteredVenues: List<Venue> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String = "All Hubs",
    val availableCategories: List<String> = listOf("All Hubs", "WFC Friendly", "Sports & Padel"),
    val isLoading: Boolean = false,
    val isOnline: Boolean = true,
    val userLocation: UserLocation = UserLocation(
        latitude = LocationHelper.DEFAULT_UMN_LAT,
        longitude = LocationHelper.DEFAULT_UMN_LNG,
        addressName = LocationHelper.DEFAULT_LOCATION_NAME,
        isRealGps = false
    ),
    val isGpsDetecting: Boolean = false
)

class ExploreViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BoothRepository(application)

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()
    private var locationUpdatesJob: Job? = null

    init {
        loadVenues()
        detectLocation()
    }

    /** Refresh the device location while Explore is open so distances stay current. */
    fun startLocationUpdates(intervalMs: Long = 15_000L) {
        if (locationUpdatesJob?.isActive == true) return
        locationUpdatesJob = viewModelScope.launch {
            while (isActive) {
                refreshLocation()
                delay(intervalMs)
            }
        }
    }

    fun detectLocation() {
        viewModelScope.launch {
            refreshLocation()
        }
    }

    private suspend fun refreshLocation() {
        _uiState.update { it.copy(isGpsDetecting = true) }
        val location = LocationHelper.getCurrentLocation(getApplication())
        _uiState.update { state ->
            val venuesWithDistances = recalculateDistances(state.venues, location)
            val filtered = filterVenues(venuesWithDistances, state.searchQuery, state.selectedCategory)
            state.copy(
                userLocation = location,
                venues = venuesWithDistances,
                filteredVenues = filtered,
                availableCategories = categoriesFor(venuesWithDistances),
                isGpsDetecting = false
            )
        }
    }

    fun loadVenues() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isOnline = repository.isOnline() && repository.isBackendConfigured()) }
            val rawVenues = repository.getVenues()
            _uiState.update { state ->
                val venuesWithDistances = recalculateDistances(rawVenues, state.userLocation)
                val filtered = filterVenues(venuesWithDistances, state.searchQuery, state.selectedCategory)
                state.copy(
                    venues = venuesWithDistances,
                    filteredVenues = filtered,
                    availableCategories = categoriesFor(venuesWithDistances),
                    isLoading = false,
                    isOnline = repository.isOnline() && repository.isBackendConfigured()
                )
            }
        }
    }

    private fun recalculateDistances(venues: List<Venue>, location: UserLocation): List<Venue> {
        return venues.map { venue ->
            val dist = LocationHelper.calculateDistanceKm(
                location.latitude,
                location.longitude,
                venue.latitude,
                venue.longitude
            )
            venue.copy(distanceKm = if (dist > 0.0) dist else venue.distanceKm)
        }.sortedBy { it.distanceKm }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { state ->
            val filtered = filterVenues(state.venues, query, state.selectedCategory)
            state.copy(searchQuery = query, filteredVenues = filtered)
        }
    }

    fun onCategorySelect(category: String) {
        _uiState.update { state ->
            val filtered = filterVenues(state.venues, state.searchQuery, category)
            state.copy(selectedCategory = category, filteredVenues = filtered)
        }
    }

    private fun filterVenues(venues: List<Venue>, query: String, category: String): List<Venue> {
        return venues.filter { venue ->
            val matchesCat = when (category) {
                "All Hubs" -> true
                "WFC Friendly" -> venue.category.contains("coffee", ignoreCase = true) ||
                        venue.category.contains("wfc", ignoreCase = true) ||
                        venue.category.contains("cafe", ignoreCase = true)
                "Sports & Padel" -> venue.category.contains("sport", ignoreCase = true) ||
                        venue.category.contains("padel", ignoreCase = true)
                else -> venue.category.equals(category, ignoreCase = true) ||
                        venue.tableCategories.any { it.equals(category, ignoreCase = true) }
            }
            val matchesQuery = venue.name.contains(query, ignoreCase = true) ||
                    venue.address.contains(query, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    private fun categoriesFor(venues: List<Venue>): List<String> {
        return listOf("All Hubs", "WFC Friendly", "Sports & Padel") +
                venues.flatMap { it.tableCategories + it.category }
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .sorted()
    }
}
