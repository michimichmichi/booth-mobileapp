package org.umn.booth.data.location

import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import org.json.JSONObject
import org.umn.booth.BuildConfig
import java.net.URLEncoder

data class GeocodedVenueLocation(
    val formattedAddress: String,
    val latitude: Double,
    val longitude: Double
)

/** Google Geocoding API client used by merchant venue setup. */
object GoogleMapsGeocoder {
    private val httpClient by lazy { HttpClient(Android) }

    suspend fun geocode(address: String): GeocodedVenueLocation? {
        val query = address.trim()
        val key = BuildConfig.MAPS_API_KEY.trim()
        if (query.isBlank() || key.isBlank()) return null

        return try {
            val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
            val response = httpClient.get(
                "https://maps.googleapis.com/maps/api/geocode/json?address=$encoded&key=$key"
            )
            if (response.status.value !in 200..299) return null
            val root = JSONObject(response.bodyAsText())
            if (root.optString("status") != "OK") return null
            val first = root.optJSONArray("results")?.optJSONObject(0) ?: return null
            val geometry = first.optJSONObject("geometry") ?: return null
            val location = geometry.optJSONObject("location") ?: return null
            GeocodedVenueLocation(
                formattedAddress = first.optString("formatted_address", query),
                latitude = location.optDouble("lat"),
                longitude = location.optDouble("lng")
            )
        } catch (_: Exception) {
            null
        }
    }
}
