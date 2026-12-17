package org.umn.booth.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class UserLocation(
    val latitude: Double,
    val longitude: Double,
    val addressName: String,
    val isManual: Boolean = false
)

object LocationHelper {
    const val DEFAULT_UMN_LAT = -6.2575
    const val DEFAULT_UMN_LNG = 106.6183
    const val DEFAULT_LOCATION_NAME = "Gading Serpong (Near UMN)"

    private const val PREFS_NAME = "booth_selected_location"
    private const val KEY_LAT = "latitude_bits"
    private const val KEY_LNG = "longitude_bits"
    private const val KEY_NAME = "address_name"
    private const val KEY_MANUAL = "is_manual"

    fun hasLocationPermission(context: Context): Boolean {
        val fineLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fineLocation || coarseLocation
    }

    fun defaultLocation(): UserLocation = UserLocation(
        latitude = DEFAULT_UMN_LAT,
        longitude = DEFAULT_UMN_LNG,
        addressName = DEFAULT_LOCATION_NAME,
        isManual = false
    )

    fun getSavedLocation(context: Context): UserLocation? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_LAT) || !prefs.contains(KEY_LNG)) return null
        return UserLocation(
            latitude = Double.fromBits(prefs.getLong(KEY_LAT, DEFAULT_UMN_LAT.toRawBits())),
            longitude = Double.fromBits(prefs.getLong(KEY_LNG, DEFAULT_UMN_LNG.toRawBits())),
            addressName = prefs.getString(KEY_NAME, null) ?: DEFAULT_LOCATION_NAME,
            isManual = prefs.getBoolean(KEY_MANUAL, false)
        )
    }

    fun saveLocation(context: Context, location: UserLocation) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAT, location.latitude.toRawBits())
            .putLong(KEY_LNG, location.longitude.toRawBits())
            .putString(KEY_NAME, location.addressName)
            .putBoolean(KEY_MANUAL, location.isManual)
            .apply()
    }

    fun getLastKnownLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        return try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return null
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            ).mapNotNull { provider ->
                try {
                    if (!locationManager.isProviderEnabled(provider)) return@mapNotNull null
                    locationManager.getLastKnownLocation(provider)
                } catch (_: SecurityException) {
                    null
                } catch (_: Exception) {
                    null
                }
            }.maxByOrNull { it.time }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getCurrentLocation(context: Context): UserLocation? {
        if (!hasLocationPermission(context)) return null

        try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (locationManager != null) {
                val lastKnown = getLastKnownLocation(context)
                val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                    .filter { provider ->
                        try {
                            locationManager.isProviderEnabled(provider)
                        } catch (_: Exception) {
                            false
                        }
                    }
                val fresh = providers.firstNotNullOfOrNull { provider -> requestFreshLocation(locationManager, provider) }
                val bestLocation = listOfNotNull(fresh, lastKnown).maxByOrNull { it.time }
                if (bestLocation != null) {
                    val label = PhotonGeocoder.reverse(bestLocation.latitude, bestLocation.longitude)
                        ?: String.format(Locale.US, "%.5f, %.5f", bestLocation.latitude, bestLocation.longitude)
                    return UserLocation(
                        latitude = bestLocation.latitude,
                        longitude = bestLocation.longitude,
                        addressName = label,
                        isManual = false
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission revoked or not granted
        } catch (_: Exception) {
            // Location service temporarily unavailable
        }

        return null
    }

    class LocationUpdatesHandle internal constructor(
        private val locationManager: LocationManager,
        private val listener: LocationListener
    ) {
        fun stop() {
            runCatching { locationManager.removeUpdates(listener) }
        }
    }

    fun startLocationUpdates(context: Context, onLocation: (Location) -> Unit): LocationUpdatesHandle? {
        if (!hasLocationPermission(context)) return null
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onLocation(location)
            }

            override fun onProviderDisabled(provider: String) {}

            override fun onProviderEnabled(provider: String) {}

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        var registered = false
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                if (!locationManager.isProviderEnabled(provider)) continue
                locationManager.requestLocationUpdates(provider, 2_000L, 3f, listener, Looper.getMainLooper())
                registered = true
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
        return if (registered) LocationUpdatesHandle(locationManager, listener) else null
    }

    private suspend fun requestFreshLocation(locationManager: LocationManager, provider: String): Location? {
        return withTimeoutOrNull(3_000L) {
            suspendCancellableCoroutine { continuation ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (continuation.isActive) continuation.resume(location)
                    }

                    override fun onProviderDisabled(provider: String) {
                        if (continuation.isActive) continuation.resume(null)
                    }

                    override fun onProviderEnabled(provider: String) {}

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                }
                try {
                    locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                    continuation.invokeOnCancellation {
                        runCatching { locationManager.removeUpdates(listener) }
                    }
                } catch (_: SecurityException) {
                    if (continuation.isActive) continuation.resume(null)
                } catch (_: Exception) {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        }
    }

    fun isValidCoordinatePair(latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return false
        return !(latitude == 0.0 && longitude == 0.0)
    }

    /** Great-circle distance in kilometers on the WGS-84 ellipsoid. */
    fun calculateDistanceKm(userLat: Double, userLng: Double, venueLat: Double, venueLng: Double): Double {
        val results = FloatArray(1)
        Location.distanceBetween(userLat, userLng, venueLat, venueLng, results)
        return results[0] / 1000.0
    }

    fun formatDistanceKm(distanceKm: Double): String {
        if (distanceKm < 1.0) return "${(distanceKm * 1000).roundToInt()} m"
        return String.format(Locale.US, "%.1f km", distanceKm)
    }
}
