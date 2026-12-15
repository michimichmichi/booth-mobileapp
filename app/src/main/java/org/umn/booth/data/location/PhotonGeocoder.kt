package org.umn.booth.data.location

import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class PhotonPlace(
    val label: String,
    val address: String,
    val latitude: Double,
    val longitude: Double
)

/** OpenStreetMap geocoding: Photon first, Nominatim as a fallback. */
object PhotonGeocoder {
    private const val TAG = "PhotonGeocoder"
    private const val PHOTON_URL = "https://photon.komoot.io"
    private const val NOMINATIM_URL = "https://nominatim.openstreetmap.org"
    private const val USER_AGENT = "BoothMobileApp/1.0 (Android venue address picker)"

    private val searchCache = ConcurrentHashMap<String, List<PhotonPlace>>()

    private val httpClient by lazy {
        HttpClient(Android) {
            install(HttpTimeout) {
                requestTimeoutMillis = 6_000
                connectTimeoutMillis = 6_000
                socketTimeoutMillis = 6_000
            }
        }
    }

    suspend fun search(query: String): List<PhotonPlace> {
        val term = query.trim()
        if (term.length < 3) return emptyList()
        val cacheKey = term.lowercase(Locale.ROOT)
        searchCache[cacheKey]?.let { return it }

        val variants = queryVariants(term)
        var places = emptyList<PhotonPlace>()
        for (variant in variants) {
            val result = searchPhoton(variant) ?: break
            if (result.isNotEmpty()) {
                places = result
                break
            }
        }
        if (places.isEmpty()) {
            for (variant in variants.take(2)) {
                val result = searchNominatim(variant) ?: break
                if (result.isNotEmpty()) {
                    places = result
                    break
                }
            }
        }
        if (places.isNotEmpty()) {
            if (searchCache.size >= 50) searchCache.clear()
            searchCache[cacheKey] = places
        }
        return places
    }

    /** Returns null when the request itself failed, so callers stop instead of timing out per variant. */
    private suspend fun searchPhoton(term: String): List<PhotonPlace>? {
        return try {
            val response = httpClient.get("$PHOTON_URL/api/") {
                header("Accept", "application/json")
                header("User-Agent", USER_AGENT)
                parameter("q", term)
                parameter("limit", 8)
                parameter("lat", LocationHelper.DEFAULT_UMN_LAT)
                parameter("lon", LocationHelper.DEFAULT_UMN_LNG)
            }
            if (response.status.value !in 200..299) {
                Log.w(TAG, "Photon search HTTP ${response.status.value}")
                return null
            }
            parsePhotonPlaces(response.bodyAsText())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Photon search failed", e)
            null
        }
    }

    private suspend fun searchNominatim(term: String): List<PhotonPlace>? {
        return try {
            val response = httpClient.get("$NOMINATIM_URL/search") {
                header("Accept", "application/json")
                header("User-Agent", USER_AGENT)
                parameter("q", term)
                parameter("format", "jsonv2")
                parameter("countrycodes", "id")
                parameter("limit", 5)
                parameter("accept-language", "id")
            }
            if (response.status.value !in 200..299) {
                Log.w(TAG, "Nominatim search HTTP ${response.status.value}")
                return null
            }
            parseNominatimPlaces(response.bodyAsText())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Nominatim search failed", e)
            null
        }
    }

    suspend fun reverse(latitude: Double, longitude: Double): String? {
        return reversePhotonPlace(latitude, longitude)?.label ?: reverseNominatim(latitude, longitude)
    }

    suspend fun reverseAddress(latitude: Double, longitude: Double): String? {
        val place = reversePhotonPlace(latitude, longitude)
        if (place != null) return place.address.ifBlank { place.label }
        return reverseNominatim(latitude, longitude, full = true)
    }

    private suspend fun reversePhotonPlace(latitude: Double, longitude: Double): PhotonPlace? {
        return try {
            val response = httpClient.get("$PHOTON_URL/reverse") {
                header("Accept", "application/json")
                header("User-Agent", USER_AGENT)
                parameter("lat", latitude)
                parameter("lon", longitude)
                parameter("limit", 1)
            }
            if (response.status.value !in 200..299) {
                Log.w(TAG, "Photon reverse HTTP ${response.status.value}")
                return null
            }
            parsePhotonPlaces(response.bodyAsText(), limit = 1).firstOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Photon reverse failed", e)
            null
        }
    }

    private suspend fun reverseNominatim(latitude: Double, longitude: Double, full: Boolean = false): String? {
        return try {
            val response = httpClient.get("$NOMINATIM_URL/reverse") {
                header("Accept", "application/json")
                header("User-Agent", USER_AGENT)
                parameter("lat", latitude)
                parameter("lon", longitude)
                parameter("format", "jsonv2")
                parameter("accept-language", "id")
            }
            if (response.status.value !in 200..299) {
                Log.w(TAG, "Nominatim reverse HTTP ${response.status.value}")
                return null
            }
            val obj = JSONObject(response.bodyAsText())
            val display = obj.optString("display_name").trim()
            val name = obj.optString("name").trim()
            val label = name.ifBlank { display.substringBefore(",").trim() }
            (if (full) display.ifBlank { label } else label).takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Nominatim reverse failed", e)
            null
        }
    }
}

internal fun queryVariants(term: String): List<String> {
    val variants = mutableListOf<String>()
    fun add(candidate: String) {
        val cleaned = candidate.replace(Regex("\\s+"), " ").trim().trim(',').trim()
        if (cleaned.length >= 3 && variants.none { it.equals(cleaned, ignoreCase = true) }) variants.add(cleaned)
    }

    add(term)
    val beforeComma = term.substringBefore(',').trim()
    add(beforeComma)
    val withoutUnit = term
        .replace(Regex("(?i)\\b(?:blk|blok|block)\\.?\\s*[a-z0-9-]+"), " ")
        .replace(Regex("(?i)\\b(?:no|nomor|unit)\\.?\\s*\\d+[a-z]?\\b"), " ")
    add(withoutUnit)
    add(beforeComma.replace(Regex("(?i)\\b(?:blk|blok|block)\\.?\\s*[a-z0-9-]+"), " "))
    return variants
}

internal fun parsePhotonPlaces(body: String, limit: Int = 5): List<PhotonPlace> {
    return try {
        val features = JSONObject(body).optJSONArray("features") ?: return emptyList()
        parsePhotonFeatures(features, limit)
    } catch (_: Exception) {
        emptyList()
    }
}

private fun parsePhotonFeatures(features: JSONArray, limit: Int): List<PhotonPlace> {
    val places = mutableListOf<PhotonPlace>()
    for (i in 0 until features.length()) {
        if (places.size >= limit) break
        val feature = features.optJSONObject(i) ?: continue
        val props = feature.optJSONObject("properties") ?: continue
        if (!props.optString("countrycode").equals("ID", ignoreCase = true)) continue
        val coords = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
        if (coords.length() < 2) continue
        val lng = coords.optDouble(0, Double.NaN)
        val lat = coords.optDouble(1, Double.NaN)
        if (!LocationHelper.isValidCoordinatePair(lat, lng)) continue

        fun clean(key: String): String = props.optString(key).trim().takeIf { it != "null" } ?: ""
        val name = clean("name")
        val street = listOf(clean("street"), clean("housenumber"))
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val district = clean("district")
        val city = clean("city")
        val state = clean("state")
        val postcode = clean("postcode")

        val label = listOf(name, street, district, city).firstOrNull { it.isNotBlank() } ?: continue
        val parts = mutableListOf<String>()
        for (part in listOf(name, street, district, city, state, postcode)) {
            if (part.isNotBlank() && parts.none { it.contains(part, ignoreCase = true) }) parts.add(part)
        }
        places.add(PhotonPlace(label = label, address = parts.joinToString(", "), latitude = lat, longitude = lng))
    }
    return places
}

internal fun parseNominatimPlaces(body: String, limit: Int = 5): List<PhotonPlace> {
    return try {
        val array = JSONArray(body)
        val places = mutableListOf<PhotonPlace>()
        for (i in 0 until array.length()) {
            if (places.size >= limit) break
            val obj = array.optJSONObject(i) ?: continue
            val lat = obj.optString("lat").toDoubleOrNull() ?: continue
            val lon = obj.optString("lon").toDoubleOrNull() ?: continue
            if (!LocationHelper.isValidCoordinatePair(lat, lon)) continue
            val display = obj.optString("display_name").trim().takeIf { it != "null" } ?: ""
            val name = obj.optString("name").trim().takeIf { it != "null" } ?: ""
            val label = name.ifBlank { display.substringBefore(",").trim() }
            if (label.isBlank()) continue
            places.add(PhotonPlace(label = label, address = display.ifBlank { label }, latitude = lat, longitude = lon))
        }
        places
    } catch (_: Exception) {
        emptyList()
    }
}
