package org.umn.booth.viewmodel

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.umn.booth.data.location.LocationHelper
import org.umn.booth.data.location.PhotonGeocoder
import org.umn.booth.data.location.PhotonPlace
import org.umn.booth.data.location.UserLocation
import org.umn.booth.data.model.Venue
import org.umn.booth.data.repository.BoothRepository

data class ExploreUiState(
    val venues: List<Venue> = emptyList(),
    val filteredVenues: List<Venue> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String = "All Places",
    val availableCategories: List<String> = listOf("All Places", "Cafe", "Restaurant", "Games lounge", "Badminton", "Padel", "Tennis"),
    val isLoading: Boolean = false,
    val isOnline: Boolean = true,
    val userLocation: UserLocation = LocationHelper.defaultLocation(),
    val isGpsDetecting: Boolean = false,
    val locationSuggestions: List<PhotonPlace> = emptyList(),
    val isSearchingLocation: Boolean = false
)

class ExploreViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BoothRepository(application)

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()
    private var locationUpdatesHandle: LocationHelper.LocationUpdatesHandle? = null
    private var locationSearchJob: Job? = null
    private var mapPickJob: Job? = null
    private var geocodeJob: Job? = null
    private var latestFix: Location? = null
    private var pendingUseCurrentLocation: Boolean = false

    init {
        LocationHelper.getSavedLocation(getApplication())?.let { saved ->
            _uiState.update { it.copy(userLocation = saved) }
        }
        loadVenues()
        if (!_uiState.value.userLocation.isManual) detectLocation()
    }

    /** Keep GPS/network fixes flowing while Explore is open, even if the chosen location is manual. */
    fun startLocationUpdates() {
        if (locationUpdatesHandle != null) return
        locationUpdatesHandle = LocationHelper.startLocationUpdates(getApplication()) { fix ->
            onLocationFix(fix)
        }
    }

    fun stopLocationUpdates() {
        locationUpdatesHandle?.stop()
        locationUpdatesHandle = null
    }

    private fun onLocationFix(fix: Location) {
        latestFix = fix
        if (_uiState.value.userLocation.isManual && !pendingUseCurrentLocation) return
        geocodeFix(fix, showSpinner = pendingUseCurrentLocation)
    }

    private fun geocodeFix(fix: Location, showSpinner: Boolean = false) {
        geocodeJob?.cancel()
        geocodeJob = viewModelScope.launch {
            val thisJob = coroutineContext[Job]
            if (showSpinner) _uiState.update { it.copy(isGpsDetecting = true) }
            try {
                delay(400)
                val label = PhotonGeocoder.reverse(fix.latitude, fix.longitude)
                    ?: String.format(java.util.Locale.US, "%.5f, %.5f", fix.latitude, fix.longitude)
                if (_uiState.value.userLocation.isManual && !pendingUseCurrentLocation) return@launch
                val currentFix = latestFix
                if (currentFix != null && (currentFix.latitude != fix.latitude || currentFix.longitude != fix.longitude)) return@launch
                pendingUseCurrentLocation = false
                applySelectedLocation(
                    UserLocation(
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        addressName = label,
                        isManual = false
                    )
                )
            } finally {
                if (geocodeJob === thisJob) {
                    pendingUseCurrentLocation = false
                    _uiState.update { it.copy(isGpsDetecting = false) }
                }
            }
        }
    }

    fun detectLocation() {
        useCurrentLocation()
    }

    fun useCurrentLocation() {
        mapPickJob?.cancel()
        pendingUseCurrentLocation = true
        startLocationUpdates()
        val application = getApplication<Application>()
        val fix = latestFix ?: LocationHelper.getLastKnownLocation(application)
        if (fix != null) {
            latestFix = fix
            geocodeFix(fix, showSpinner = true)
        } else {
            viewModelScope.launch {
                refreshLocation()
            }
        }
    }

    private suspend fun refreshLocation() {
        if (_uiState.value.userLocation.isManual && !pendingUseCurrentLocation) return
        _uiState.update { it.copy(isGpsDetecting = true) }
        val location = LocationHelper.getCurrentLocation(getApplication())
        if (location == null || (_uiState.value.userLocation.isManual && !pendingUseCurrentLocation)) {
            _uiState.update { it.copy(isGpsDetecting = false) }
            pendingUseCurrentLocation = false
            return
        }
        pendingUseCurrentLocation = false
        applySelectedLocation(location)
    }

    override fun onCleared() {
        stopLocationUpdates()
        geocodeJob?.cancel()
        mapPickJob?.cancel()
        locationSearchJob?.cancel()
        super.onCleared()
    }

    fun searchLocations(query: String) {
        locationSearchJob?.cancel()
        if (query.trim().length < 3) {
            _uiState.update { it.copy(locationSuggestions = emptyList(), isSearchingLocation = false) }
            return
        }
        locationSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingLocation = true) }
            delay(350)
            val results = PhotonGeocoder.search(query)
            _uiState.update { it.copy(locationSuggestions = results, isSearchingLocation = false) }
        }
    }

    fun clearLocationSearch() {
        locationSearchJob?.cancel()
        _uiState.update { it.copy(locationSuggestions = emptyList(), isSearchingLocation = false) }
    }

    fun selectLocation(place: PhotonPlace) {
        mapPickJob?.cancel()
        geocodeJob?.cancel()
        pendingUseCurrentLocation = false
        applyPlace(place)
        clearLocationSearch()
    }

    fun selectMapPoint(latitude: Double, longitude: Double) {
        mapPickJob?.cancel()
        geocodeJob?.cancel()
        pendingUseCurrentLocation = false
        mapPickJob = viewModelScope.launch {
            val label = PhotonGeocoder.reverse(latitude, longitude)
                ?: String.format(java.util.Locale.US, "%.5f, %.5f", latitude, longitude)
            val place = PhotonPlace(
                label = label,
                address = label,
                latitude = latitude,
                longitude = longitude
            )
            applyPlace(place)
            clearLocationSearch()
        }
    }

    private fun applyPlace(place: PhotonPlace) {
        val location = UserLocation(
            latitude = place.latitude,
            longitude = place.longitude,
            addressName = place.label.ifBlank { place.address },
            isManual = true
        )
        applySelectedLocation(location)
    }

    private fun applySelectedLocation(location: UserLocation) {
        LocationHelper.saveLocation(getApplication(), location)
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
            val dist = if (LocationHelper.isValidCoordinatePair(venue.latitude, venue.longitude)) {
                LocationHelper.calculateDistanceKm(
                    location.latitude,
                    location.longitude,
                    venue.latitude,
                    venue.longitude
                )
            } else {
                venue.distanceKm
            }
            venue.copy(distanceKm = dist)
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
                "All Places" -> true
                "Cafe" -> venue.category.contains("cafe", ignoreCase = true) || venue.category.contains("coffee", ignoreCase = true)
                "Restaurant" -> venue.category.contains("restaurant", ignoreCase = true)
                "Games lounge" -> listOf("game", "board", "mahjong").any { venue.category.contains(it, ignoreCase = true) }
                "Badminton" -> venue.category.contains("badminton", ignoreCase = true)
                "Padel" -> venue.category.contains("padel", ignoreCase = true)
                "Tennis" -> venue.category.contains("tennis", ignoreCase = true)
                else -> venue.category.equals(category, ignoreCase = true)
            }
            val q = query.trim()
            val matchesQuery = q.isBlank() ||
                venue.name.contains(q, ignoreCase = true) ||
                venue.address.contains(q, ignoreCase = true) ||
                venue.category.contains(q, ignoreCase = true) ||
                venue.tableCategories.any { it.contains(q, ignoreCase = true) } ||
                venue.amenities.any { it.contains(q, ignoreCase = true) }
            matchesCat && matchesQuery
        }
    }

    private fun categoriesFor(venues: List<Venue>): List<String> {
        return listOf("All Places", "Cafe", "Restaurant", "Games lounge", "Badminton", "Padel", "Tennis")
    }
}
