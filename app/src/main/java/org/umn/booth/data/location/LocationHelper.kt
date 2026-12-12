package org.umn.booth.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import java.util.Locale

data class UserLocation(
    val latitude: Double,
    val longitude: Double,
    val addressName: String,
    val isRealGps: Boolean
)

object LocationHelper {


    const val DEFAULT_UMN_LAT = -6.2575
    const val DEFAULT_UMN_LNG = 106.6183
    const val DEFAULT_LOCATION_NAME = "Gading Serpong (Near UMN)"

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

    fun getCurrentLocation(context: Context): UserLocation {
        if (!hasLocationPermission(context)) {
            return UserLocation(
                latitude = DEFAULT_UMN_LAT,
                longitude = DEFAULT_UMN_LNG,
                addressName = DEFAULT_LOCATION_NAME,
                isRealGps = false
            )
        }

        try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            var bestLocation: Location? = null

            if (locationManager != null) {

                if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    bestLocation = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                }

                if (bestLocation == null && locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    bestLocation = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                }

                if (bestLocation == null) {
                    bestLocation = locationManager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
                }
            }

            if (bestLocation != null) {
                val address = resolveAddressName(context, bestLocation.latitude, bestLocation.longitude)
                return UserLocation(
                    latitude = bestLocation.latitude,
                    longitude = bestLocation.longitude,
                    addressName = address,
                    isRealGps = true
                )
            }
        } catch (e: SecurityException) {
            // Permission revoked or not granted
        } catch (e: Exception) {
            // Location service temporarily unavailable
        }

        return UserLocation(
            latitude = DEFAULT_UMN_LAT,
            longitude = DEFAULT_UMN_LNG,
            addressName = DEFAULT_LOCATION_NAME,
            isRealGps = false
        )
    }

    fun resolveAddressName(context: Context, latitude: Double, longitude: Double): String {
        return try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = geocoder.getFromLocation(latitude, longitude, 1)
            if (!addresses.isNullOrEmpty()) {
                val addr = addresses[0]
                val subLocality = addr.subLocality ?: addr.locality ?: addr.subAdminArea
                val adminArea = addr.adminArea ?: ""
                if (!subLocality.isNullOrBlank()) {
                    "$subLocality, $adminArea".trim().removeSuffix(",")
                } else {
                    addr.getAddressLine(0) ?: "Lat: ${String.format(Locale.US, "%.3f", latitude)}, Lng: ${String.format(Locale.US, "%.3f", longitude)}"
                }
            } else {
                "Gading Serpong, Tangerang"
            }
        } catch (e: Exception) {
            "Gading Serpong, Tangerang"
        }
    }

    //Calculates distance between user and venue in Kilometers.

    fun calculateDistanceKm(userLat: Double, userLng: Double, venueLat: Double, venueLng: Double): Double {
        val results = FloatArray(1)
        Location.distanceBetween(userLat, userLng, venueLat, venueLng, results)
        val distanceInKm = results[0] / 1000.0
        // Round to 1 decimal place
        return Math.round(distanceInKm * 10.0) / 10.0
    }
}
