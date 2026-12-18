package org.umn.booth.data.network

import android.net.Uri
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import org.json.JSONArray
import org.json.JSONObject
import org.umn.booth.data.model.ReservationTicket
import org.umn.booth.data.model.isValidEmail
import org.umn.booth.data.model.MerchantBusinessType
import org.umn.booth.data.model.TableMember
import org.umn.booth.data.model.TableSession
import org.umn.booth.data.model.MenuItem
import org.umn.booth.data.model.CommunityCircle
import org.umn.booth.data.model.TableInvitation
import org.umn.booth.data.model.FriendProfile
import org.umn.booth.R
import org.umn.booth.BuildConfig
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.util.UUID

data class SupabaseVenueDto(
    val id: String,
    val name: String,
    val category: String,
    val address: String,
    val distanceKm: Double,
    val rating: Double,
    val reviewCount: Int,
    val priceRange: String,
    val operatingHours: String,
    val imageUrl: String? = null,
    val amenities: List<String> = emptyList(),
    val activeBoothsCount: Int = 0,
    val isVerifiedPartner: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

data class MerchantAccountInfo(
    val venueId: String,
    val businessType: MerchantBusinessType
)

object SupabaseClient {
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val supabaseAnonKey = BuildConfig.SUPABASE_ANON_KEY

    private val httpClient by lazy {
        HttpClient(Android) {
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 15_000
            }
        }
    }
    private var authPrefs: SharedPreferences? = null
    private val refreshMutex = Mutex()
    var lastAuthError: String? = null
        private set
    var lastTableInvitationError: String? = null
        private set

    fun initialize(context: Context) {
        authPrefs = context.applicationContext.getSharedPreferences("booth_auth", Context.MODE_PRIVATE)
    }

    private fun bearerToken(): String = authPrefs?.getString("access_token", null)?.takeIf { it.isNotBlank() } ?: supabaseAnonKey
    fun isAuthenticated(): Boolean = !authPrefs?.getString("access_token", null).isNullOrBlank()
    fun currentUserId(): String? = authPrefs?.getString("user_id", null)

    suspend fun getCurrentProfile(): Pair<String, String>? {
        val userId = currentUserId() ?: return null
        if (!isConfigured()) return null
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/profiles?id=eq.$userId&select=full_name,email&limit=1") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return null
            val rows = JSONArray(response.bodyAsText())
            if (rows.length() == 0) null else {
                val row = rows.getJSONObject(0)
                Pair(row.optString("full_name"), row.optString("email"))
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    suspend fun saveFcmToken(token: String): Boolean {
        val userId = currentUserId() ?: return false
        if (!isConfigured() || token.isBlank()) return false
        return try {
            val response = httpClient.post("$supabaseUrl/rest/v1/user_device_tokens?on_conflict=token") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "resolution=merge-duplicates,return=minimal")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().apply {
                    put("user_id", userId)
                    put("token", token)
                    put("platform", "android")
                }.toString())
            }
            response.status.value in 200..299
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun updateCurrentProfile(fullName: String, email: String): Boolean {
        val userId = currentUserId() ?: return false
        val trimmedEmail = email.trim()
        if (!isConfigured() || fullName.isBlank() || !isValidEmail(trimmedEmail)) return false
        return try {
            val originalEmail = getCurrentProfile()?.second?.takeIf { it.isNotBlank() }
            val response = httpClient.patch("$supabaseUrl/rest/v1/profiles?id=eq.$userId") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().apply {
                    put("full_name", fullName.trim())
                    put("email", trimmedEmail)
                }.toString())
            }
            val profileSaved = response.status.value in 200..299 && JSONArray(response.bodyAsText()).length() > 0
            if (!profileSaved) return false
            if (originalEmail == null || !originalEmail.equals(trimmedEmail, ignoreCase = true)) {
                val authResponse = httpClient.patch("$supabaseUrl/auth/v1/user") {
                    header("apikey", supabaseAnonKey)
                    header("Authorization", "Bearer ${bearerToken()}")
                    contentType(ContentType.Application.Json)
                    setBody(JSONObject().put("email", trimmedEmail).toString())
                }
                if (authResponse.status.value !in 200..299) {
                    if (originalEmail != null) {
                        httpClient.patch("$supabaseUrl/rest/v1/profiles?id=eq.$userId") {
                            header("apikey", supabaseAnonKey)
                            header("Authorization", "Bearer ${bearerToken()}")
                            header("Prefer", "return=minimal")
                            contentType(ContentType.Application.Json)
                            setBody(JSONObject().put("email", originalEmail).toString())
                        }
                    }
                    return false
                }
            }
            true
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun getCurrentProfileAvatarUrl(): String? {
        val userId = currentUserId() ?: return null
        return getProfileAvatarUrl(userId)
    }

    suspend fun getProfileAvatarUrl(userId: String): String? {
        if (userId.isBlank()) return null
        if (!isConfigured()) return null
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/profiles?id=eq.$userId&select=avatar_url&limit=1") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return null
            val rows = JSONArray(response.bodyAsText())
            if (rows.length() == 0) null else nullableString(rows.getJSONObject(0), "avatar_url")
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    suspend fun getCurrentProfileFaceVerified(): Boolean? {
        val userId = currentUserId() ?: return null
        if (!isConfigured()) return null
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/profiles?id=eq.$userId&select=face_verified&limit=1") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return null
            val rows = JSONArray(response.bodyAsText())
            if (rows.length() == 0) null else rows.getJSONObject(0).optBoolean("face_verified", false)
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    suspend fun downloadImageBitmap(url: String): Bitmap? {
        if (url.isBlank()) return null
        return try {
            val response = httpClient.get(url)
            if (response.status.value !in 200..299) null else {
                val bytes: ByteArray = response.body()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    fun signOut() {
        authPrefs?.edit()?.clear()?.apply()
    }

    suspend fun refreshSession(): Boolean = refreshMutex.withLock {
        val refreshToken = authPrefs?.getString("refresh_token", null) ?: return@withLock isAuthenticated()
        if (!isConfigured()) return@withLock false
        try {
            val response = httpClient.post("$supabaseUrl/auth/v1/token?grant_type=refresh_token") {
                header("apikey", supabaseAnonKey); contentType(ContentType.Application.Json)
                setBody(JSONObject().put("refresh_token", refreshToken).toString())
            }
            if (response.status.value !in 200..299) {
                if (authPrefs?.getString("refresh_token", null) == refreshToken) signOut()
                return@withLock false
            }
            val json = JSONObject(response.bodyAsText())
            if (authPrefs?.getString("refresh_token", null) != refreshToken) return@withLock false
            authPrefs?.edit()?.apply { putString("access_token", json.optString("access_token")); putString("refresh_token", json.optString("refresh_token", refreshToken)); apply() }
            true
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun linkMerchantVenue(venueId: String): Boolean {
        val userId = authPrefs?.getString("user_id", null) ?: return false
        if (!isConfigured() || venueId.isBlank()) return false
        return try {
            val response = httpClient.post("$supabaseUrl/rest/v1/merchant_accounts") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "resolution=merge-duplicates,return=minimal")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().apply { put("user_id", userId); put("venue_id", venueId); put("role", "manager") }.toString())
            }
            response.status.value in 200..299
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun linkMerchantVenueForEmail(email: String): String? {
        return claimNextMerchantVenue()
    }

    suspend fun claimNextMerchantVenue(): String? {
        if (!isConfigured() || !isAuthenticated()) return null
        return try {
            val response = httpClient.post("$supabaseUrl/rest/v1/rpc/claim_next_merchant_venue") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                contentType(ContentType.Application.Json)
                setBody("{}")
            }
            if (response.status.value !in 200..299) null else response.bodyAsText().trim().trim('"').takeIf { it.isNotBlank() && it != "null" }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    suspend fun createMerchantVenue(name: String, businessType: String = MerchantBusinessType.RESTAURANT.storageValue): String? {
        if (!isConfigured() || !isAuthenticated() || name.isBlank()) return null
        return try {
            val response = httpClient.post("$supabaseUrl/rest/v1/rpc/create_merchant_venue") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().apply {
                    put("venue_name", name.trim())
                    put("venue_business_type", businessType)
                }.toString())
            }
            if (response.status.value !in 200..299) null else response.bodyAsText().trim().trim('"').takeIf { it.isNotBlank() && it != "null" }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    suspend fun bookTableSession(sessionId: String, seatNumber: Int, guestName: String, guestInitials: String): Boolean {
        if (!isConfigured() || !isAuthenticated()) return false
        return try {
            val response = httpClient.post("$supabaseUrl/rest/v1/rpc/book_table_session") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().apply { put("p_session_id", sessionId); put("p_seat_number", seatNumber); put("p_guest_name", guestName); put("p_guest_initials", guestInitials) }.toString())
            }
            response.status.value in 200..299 && response.bodyAsText().trim() == "true"
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun getLinkedMerchantVenue(): String? {
        return getLinkedMerchantAccount()?.venueId
    }

    suspend fun getLinkedMerchantAccount(): MerchantAccountInfo? {
        val userId = authPrefs?.getString("user_id", null) ?: return null
        if (!isConfigured()) return null
        return try {
            val rpcResponse = httpClient.post("$supabaseUrl/rest/v1/rpc/get_my_merchant_account") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                contentType(ContentType.Application.Json)
                setBody("{}")
            }
            if (rpcResponse.status.value in 200..299) {
                val rpcRows = JSONArray(rpcResponse.bodyAsText())
                if (rpcRows.length() > 0) {
                    val row = rpcRows.getJSONObject(0)
                    val rpcVenueId = row.optString("venue_id")
                    if (rpcVenueId.isNotBlank()) {
                        val rpcType = row.optString("business_type", MerchantBusinessType.RESTAURANT.storageValue)
                        return MerchantAccountInfo(
                            venueId = rpcVenueId,
                            businessType = MerchantBusinessType.entries.firstOrNull { it.storageValue == rpcType }
                                ?: MerchantBusinessType.RESTAURANT
                        )
                    }
                }
            }
            val response = httpClient.get("$supabaseUrl/rest/v1/merchant_accounts?user_id=eq.$userId&select=venue_id,business_type&limit=1") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return null
            val rows = JSONArray(response.bodyAsText())
            if (rows.length() == 0) return null
            val row = rows.getJSONObject(0)
            val rawType = row.optString("business_type", MerchantBusinessType.RESTAURANT.storageValue)
            MerchantAccountInfo(
                venueId = row.optString("venue_id"),
                businessType = MerchantBusinessType.entries.firstOrNull { it.storageValue == rawType }
                    ?: MerchantBusinessType.RESTAURANT
            )
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    fun isConfigured(): Boolean = supabaseUrl.isNotBlank() && supabaseAnonKey.isNotBlank()

    suspend fun getVenues(): List<SupabaseVenueDto>? {
        if (!isConfigured()) return null
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/venues?select=*") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return null
            val body = response.bodyAsText()
            val jsonArray = JSONArray(body)
            val list = mutableListOf<SupabaseVenueDto>()

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val amenitiesArray = obj.optJSONArray("amenities")
                val amenitiesList = mutableListOf<String>()
                if (amenitiesArray != null) {
                    for (j in 0 until amenitiesArray.length()) {
                        amenitiesList.add(amenitiesArray.getString(j))
                    }
                }

                list.add(
                    SupabaseVenueDto(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        category = obj.optString("category"),
                        address = obj.optString("address"),
                        distanceKm = obj.optDouble("distance_km", 0.0),
                        rating = obj.optDouble("rating", 0.0),
                        reviewCount = obj.optInt("review_count", 0),
                        priceRange = obj.optString("price_range", ""),
                        operatingHours = obj.optString("operating_hours", ""),
                        imageUrl = nullableString(obj, "image_url"),
                        amenities = amenitiesList,
                        activeBoothsCount = obj.optInt("active_booths_count", 0),
                        isVerifiedPartner = obj.optBoolean("is_verified_partner", false),
                        latitude = obj.optDouble("latitude", 0.0),
                        longitude = obj.optDouble("longitude", 0.0)
                    )
                )
            }
            list
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (e: Exception) {
            null
        }
    }

    suspend fun updateVenue(venueId: String, name: String, category: String, address: String,
                            operatingHours: String, priceRange: String, latitude: Double,
                            longitude: Double, amenities: List<String>, imageUrl: String? = null): Boolean {
        if (!isConfigured() || !isAuthenticated() || venueId.isBlank()) return false
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/venues?id=eq.$venueId") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().apply {
                    put("name", name.trim()); put("category", category.trim()); put("address", address.trim())
                    put("operating_hours", operatingHours.trim()); put("price_range", priceRange.trim())
                    put("latitude", latitude); put("longitude", longitude); put("amenities", JSONArray(amenities))
                    imageUrl?.let { put("image_url", it) }
                }.toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun signUp(email: String, password: String, fullName: String, phone: String): Boolean {
        lastAuthError = null
        if (!isConfigured()) { lastAuthError = "The service is not configured yet."; return false }
        if (email.isBlank() || password.isBlank()) { lastAuthError = "Email and password are required."; return false }
        return try {
            val body = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
                put("data", JSONObject().apply {
                    put("full_name", fullName.trim())
                    put("phone", phone.trim())
                })
            }
            val response = httpClient.post("$supabaseUrl/auth/v1/signup") {
                header("apikey", supabaseAnonKey)
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            if (response.status.value !in 200..299) {
                lastAuthError = runCatching { JSONObject(response.bodyAsText()).let { it.optString("msg").ifBlank { it.optString("message") } } }.getOrNull()
                return false
            }
            val json = response.bodyAsText().takeIf { it.isNotBlank() }?.let { JSONObject(it) }
            json?.optString("access_token")?.takeIf { it.isNotBlank() }?.let { token ->
                authPrefs?.edit()?.apply {
                    putString("access_token", token)
                    putString("refresh_token", json.optString("refresh_token"))
                    putString("user_id", json.optJSONObject("user")?.optString("id"))
                    apply()
                }
            }
            true
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (error: Exception) {
            lastAuthError = error.message
            false
        }
    }

    suspend fun signIn(email: String, password: String): Boolean {
        lastAuthError = null
        if (!isConfigured()) { lastAuthError = "The service is not configured yet."; return false }
        if (email.isBlank() || password.isBlank()) { lastAuthError = "Email and password are required."; return false }
        return try {
            val response = httpClient.post("$supabaseUrl/auth/v1/token?grant_type=password") {
                header("apikey", supabaseAnonKey)
                contentType(ContentType.Application.Json)
                setBody(JSONObject().apply { put("email", email.trim()); put("password", password) }.toString())
            }
            if (response.status.value !in 200..299) {
                lastAuthError = runCatching { JSONObject(response.bodyAsText()).let { it.optString("error_description").ifBlank { it.optString("msg") } } }.getOrNull()
                return false
            }
            val json = JSONObject(response.bodyAsText())
            authPrefs?.edit()?.apply {
                putString("access_token", json.optString("access_token"))
                putString("refresh_token", json.optString("refresh_token"))
                putString("user_id", json.optJSONObject("user")?.optString("id"))
                apply()
            }
            true
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (error: Exception) {
            lastAuthError = error.message
            false
        }
    }

    suspend fun uploadProfileImage(storageKey: String, bitmap: Bitmap): String? {
        val userId = currentUserId() ?: return null
        if (!isConfigured()) return null
        return try {
            val bytes = ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)
                output.toByteArray()
            }
            val path = "$userId/profile.jpg"
            val response = httpClient.post("$supabaseUrl/storage/v1/object/profile-images/$path") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Content-Type", "image/jpeg")
                header("x-upsert", "true")
                setBody(bytes)
            }
            if (response.status.value !in 200..299) return null
            "$supabaseUrl/storage/v1/object/public/profile-images/$path"
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) {
            null
        }
    }

    suspend fun uploadBusinessImage(bucket: String, storageKey: String, bitmap: Bitmap): String? {
        if (!isConfigured() || !isAuthenticated() || bucket !in setOf("venue-images", "menu-images") || storageKey.isBlank()) return null
        return try {
            val bytes = ByteArrayOutputStream().use { output -> bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output); output.toByteArray() }
            val path = storageKey.split('/')
                .filter { it.isNotBlank() && it != "." && it != ".." }
                .joinToString("/") { it.replace(Regex("[^A-Za-z0-9._-]"), "_") }
                .plus(".jpg")
            val response = httpClient.post("$supabaseUrl/storage/v1/object/$bucket/$path") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Content-Type", "image/jpeg"); header("x-upsert", "true"); setBody(bytes)
            }
            if (response.status.value !in 200..299) null else "$supabaseUrl/storage/v1/object/public/$bucket/$path"
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    suspend fun saveProfileAvatar(url: String): Boolean {
        val userId = currentUserId() ?: return false
        if (!isConfigured() || url.isBlank()) return false
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/profiles?id=eq.$userId") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}"); header("Prefer", "return=representation")
                contentType(ContentType.Application.Json); setBody(JSONObject().put("avatar_url", url).toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun markFaceVerified(): Boolean {
        val userId = currentUserId() ?: return false
        if (!isConfigured()) return false
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/profiles?id=eq.$userId") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation"); contentType(ContentType.Application.Json)
                setBody(JSONObject().put("face_verified", true).toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun getTableSessions(): List<TableSession>? {
        if (!isConfigured()) return null
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/table_sessions?select=*") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return null
            val rows = JSONArray(response.bodyAsText())
            buildList {
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    val tags = row.optJSONArray("tags")?.let { array ->
                        (0 until array.length()).map { array.getString(it) }
                    } ?: emptyList()
                    val members = row.optJSONArray("members")?.let { array ->
                        (0 until array.length()).mapNotNull { memberIndex ->
                            memberFromJson(array.optJSONObject(memberIndex))
                        }
                    } ?: emptyList()
                    add(
                        TableSession(
                            id = row.optString("id"),
                            venueId = row.optString("venue_id"),
                            tableNumber = row.optString("table_number"),
                            locationArea = row.optString("location_area"),
                            title = row.optString("title"),
                            circleType = row.optString("circle_type"),
                            hostName = row.optString("host_name"),
                            hostRole = row.optString("host_role"),
                            hostInitials = row.optString("host_initials"),
                            totalSeats = row.optInt("total_seats"),
                            filledSeats = row.optInt("filled_seats"),
                            tags = tags,
                            members = members,
                            hostUserId = nullableString(row, "host_user_id"),
                            visibility = nullableString(row, "visibility") ?: "PUBLIC",
                            description = nullableString(row, "description") ?: "",
                            openedAt = nullableString(row, "opened_at"),
                            closedAt = nullableString(row, "closed_at"),
                            isSport = row.optBoolean("is_sport", false),
                            courtPrice = row.optInt("court_price", 0),
                            playerLimit = row.optInt("player_limit", 0),
                            pricingMode = row.optString("pricing_mode", "PER_HOUR"),
                            availabilityStart = row.optString("availability_start", ""),
                            availabilityEnd = row.optString("availability_end", "")
                        )
                    )
                }
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) {
            null
        }
    }

    private fun memberFromJson(value: JSONObject?): TableMember? {
        if (value == null) return null
        return TableMember(
            name = value.optString("name"),
            initials = value.optString("initials"),
            isHost = value.optBoolean("is_host"),
            seatNumber = value.optInt("seat_number"),
            paymentStatus = value.optString("payment_status", "PENDING"),
            userId = nullableString(value, "user_id")
        )
    }

    private fun nullableString(value: JSONObject, key: String): String? {
        val raw = value.opt(key) ?: return null
        if (raw == JSONObject.NULL) return null
        return raw.toString().takeIf { it.isNotBlank() && it != "null" }
    }

    suspend fun getMenuItems(venueId: String): List<MenuItem>? {
        if (!isConfigured()) return null
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/menu_items?select=*&venue_id=eq.$venueId&is_active=eq.true") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return null
            val rows = JSONArray(response.bodyAsText())
            buildList {
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    add(MenuItem(
                        id = row.optString("id"),
                        name = row.optString("name"),
                        category = nullableString(row, "category") ?: "",
                        description = nullableString(row, "description") ?: "",
                        price = row.optInt("price"),
                        imageRes = R.drawable.ic_launcher_foreground,
                        venueId = venueId,
                        imageUrl = nullableString(row, "image_url")
                    ))
                }
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) {
            null
        }
    }

    suspend fun getCommunityByInviteCode(code: String): CommunityCircle? {
        if (!isConfigured() || code.isBlank()) return null
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/communities?invite_code=eq.${Uri.encode(code.trim())}&select=*&limit=1") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return null
            val rows = JSONArray(response.bodyAsText())
            if (rows.length() == 0) return null
            communityFromJson(rows.getJSONObject(0))
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) {
            null
        }
    }

    private fun communityFromJson(row: JSONObject): CommunityCircle = CommunityCircle(
                id = row.optString("id"),
                inviteCode = row.optString("invite_code"),
                name = row.optString("name"),
                venueId = row.optString("venue_id"),
                tableSessionId = row.optString("table_session_id"),
                venueName = row.optString("venue_name"),
                hostName = row.optString("host_name"),
                hostInitials = row.optString("host_initials"),
                circleType = row.optString("circle_type"),
                memberCount = row.optInt("member_count"),
                nextSession = row.optString("next_session")
            )

    suspend fun getJoinedCommunityIds(): List<String> {
        val userId = currentUserId() ?: return emptyList()
        if (!isConfigured()) return emptyList()
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/community_members?user_id=eq.$userId&select=community_id") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return emptyList()
            val rows = JSONArray(response.bodyAsText())
            (0 until rows.length()).map { rows.getJSONObject(it).optString("community_id") }.filter { it.isNotBlank() }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { emptyList() }
    }

    suspend fun getCommunityById(id: String): CommunityCircle? {
        if (!isConfigured() || id.isBlank()) return null
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/communities?id=eq.$id&select=*&limit=1") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return null
            val rows = JSONArray(response.bodyAsText())
            if (rows.length() == 0) null else communityFromJson(rows.getJSONObject(0))
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    suspend fun joinCommunity(communityId: String): Boolean {
        val userId = currentUserId() ?: return false
        if (!isConfigured() || communityId.isBlank()) return false
        return try {
            val response = httpClient.post("$supabaseUrl/rest/v1/community_members") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "resolution=ignore-duplicates,return=minimal")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().apply { put("community_id", communityId); put("user_id", userId) }.toString())
            }
            response.status.value in 200..299
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun createFriendInvite(inviterKey: String): String? {
        val authenticatedUser = currentUserId() ?: return null
        if (!isConfigured()) return null
        return try {
            val code = "FR-${UUID.randomUUID().toString().replace("-", "").take(8).uppercase()}"
            val body = JSONObject().apply {
                put("code", code)
                put("inviter_key", authenticatedUser)
                put("status", "PENDING")
            }
            val response = httpClient.post("$supabaseUrl/rest/v1/friend_invites") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=minimal")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            if (response.status.value in 200..299) code else null
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) {
            null
        }
    }

    suspend fun friendInviteExists(code: String): Boolean {
        if (!isConfigured() || code.isBlank()) return false
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/friend_invites?code=eq.${Uri.encode(code.trim())}&status=eq.PENDING&select=code&limit=1") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
            }
            response.status.value in 200..299 && JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) {
            false
        }
    }

    suspend fun acceptFriendInvite(code: String, inviteeKey: String): Boolean {
        val authenticatedUser = currentUserId() ?: return false
        if (!isConfigured() || code.isBlank()) return false
        return try {
            val lookup = httpClient.get("$supabaseUrl/rest/v1/friend_invites?code=eq.${Uri.encode(code.trim())}&status=eq.PENDING&select=inviter_key&limit=1") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
            }
            if (lookup.status.value !in 200..299) return false
            val rows = JSONArray(lookup.bodyAsText())
            if (rows.length() == 0) return false
            val inviter = rows.getJSONObject(0).optString("inviter_key")
            if (inviter == authenticatedUser) return false
            val userA = minOf(inviter, authenticatedUser)
            val userB = maxOf(inviter, authenticatedUser)
            val friendship = JSONObject().apply { put("user_a", userA); put("user_b", userB); put("status", "ACCEPTED") }
            val inserted = httpClient.post("$supabaseUrl/rest/v1/friendships") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}"); header("Prefer", "resolution=ignore-duplicates,return=minimal")
                contentType(ContentType.Application.Json); setBody(friendship.toString())
            }
            if (inserted.status.value !in 200..299) return false
            val updated = httpClient.patch("$supabaseUrl/rest/v1/friend_invites?code=eq.${Uri.encode(code.trim())}") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}"); header("Prefer", "return=minimal")
                contentType(ContentType.Application.Json); setBody(JSONObject().apply { put("invitee_key", authenticatedUser); put("status", "ACCEPTED"); put("accepted_at", java.time.Instant.now().toString()) }.toString())
            }
            updated.status.value in 200..299
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun getFriendUserIds(): List<String> {
        val userId = currentUserId() ?: return emptyList()
        if (!isConfigured()) return emptyList()
        return try {
            val response = httpClient.get(
                "$supabaseUrl/rest/v1/friendships?select=user_a,user_b&status=eq.ACCEPTED&or=(user_a.eq.$userId,user_b.eq.$userId)"
            ) {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return emptyList()
            val rows = JSONArray(response.bodyAsText())
            buildList {
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    val other = if (row.optString("user_a") == userId) row.optString("user_b") else row.optString("user_a")
                    if (other.isNotBlank()) add(other)
                }
            }.distinct()
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { emptyList() }
    }

    suspend fun getFriendProfiles(): Map<String, FriendProfile> {
        val ids = getFriendUserIds()
        if (ids.isEmpty() || !isConfigured()) return emptyMap()
        return try {
            val filter = ids.joinToString(",")
            val response = httpClient.get("$supabaseUrl/rest/v1/profiles?id=in.($filter)&select=id,full_name,email,avatar_url") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return emptyMap()
            val rows = JSONArray(response.bodyAsText())
            buildMap {
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    val id = row.optString("id")
                    if (id.isNotBlank()) {
                        put(id, FriendProfile(row.optString("full_name"), row.optString("email"), nullableString(row, "avatar_url")))
                    }
                }
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { emptyMap() }
    }

    suspend fun createTableInvitation(
        inviteeId: String,
        tableSessionId: String,
        venueId: String,
        venueName: String,
        tableLabel: String,
        hostName: String,
        hostInitials: String
    ): Boolean {
        lastTableInvitationError = null
        val inviterId = currentUserId() ?: return false
        if (!isConfigured()) {
            lastTableInvitationError = "The service is not configured."
            return false
        }
        if (inviteeId.isBlank() || tableSessionId.isBlank()) {
            lastTableInvitationError = "The friend or table is missing."
            return false
        }
        return try {
            val body = JSONObject().apply {
                put("inviter_id", inviterId)
                put("invitee_id", inviteeId)
                put("table_session_id", tableSessionId)
                put("venue_id", venueId)
                put("venue_name", venueName)
                put("table_label", tableLabel)
                put("host_name", hostName)
                put("host_initials", hostInitials)
                put("status", "PENDING")
            }
            val response = httpClient.post("$supabaseUrl/rest/v1/table_invitations") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "resolution=ignore-duplicates,return=minimal")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            if (response.status.value in 200..299) {
                true
            } else {
                val body = response.bodyAsText()
                val serverMessage = runCatching {
                    JSONObject(body).optString("message")
                        .ifBlank { JSONObject(body).optString("details") }
                }.getOrNull().orEmpty()
                lastTableInvitationError = if (serverMessage.contains("row-level security", ignoreCase = true)) {
                    "Invite an accepted friend from your active table."
                } else {
                    serverMessage.takeIf { it.isNotBlank() }
                        ?: "Couldn’t send the invitation."
                }
                false
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun getPendingTableInvitations(): List<TableInvitation> {
        val userId = currentUserId() ?: return emptyList()
        if (!isConfigured()) return emptyList()
        return try {
            val response = httpClient.get(
                "$supabaseUrl/rest/v1/table_invitations?invitee_id=eq.$userId&status=eq.PENDING&select=*&order=created_at.desc"
            ) {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return emptyList()
            val rows = JSONArray(response.bodyAsText())
            buildList {
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    add(TableInvitation(
                        id = row.optString("id"),
                        inviterId = row.optString("inviter_id"),
                        inviteeId = row.optString("invitee_id"),
                        tableSessionId = row.optString("table_session_id"),
                        venueId = row.optString("venue_id"),
                        venueName = row.optString("venue_name"),
                        tableLabel = row.optString("table_label"),
                        hostName = row.optString("host_name"),
                        hostInitials = row.optString("host_initials"),
                        status = row.optString("status", "PENDING"),
                        createdAt = row.optString("created_at")
                    ))
                }
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { emptyList() }
    }

    suspend fun respondToTableInvitation(invitationId: String, accepted: Boolean): Boolean {
        val userId = currentUserId() ?: return false
        if (!isConfigured() || invitationId.isBlank()) return false
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/table_invitations?id=eq.${Uri.encode(invitationId)}&invitee_id=eq.$userId&status=eq.PENDING") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=minimal")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().apply {
                    put("status", if (accepted) "ACCEPTED" else "DECLINED")
                    put("responded_at", java.time.Instant.now().toString())
                }.toString())
            }
            response.status.value in 200..299
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun createReservation(ticket: ReservationTicket): Boolean {
        if (!isConfigured()) return false
        return try {
            val jsonBody = JSONObject().apply {
                put("id", ticket.ticketCode)
                put("ticket_code", ticket.ticketCode)
                put("venue_name", ticket.venueName)
                put("area_name", ticket.areaName)
                put("arrival_time", ticket.arrivalTime)
                put("assigned_seat", ticket.assignedSeat)
                put("is_paid", ticket.isPaid)
                put("total_amount", ticket.totalAmount)
                put("items_summary", ticket.itemsSummary)
                put("status", ticket.status)
                ticket.userId?.let { put("owner_id", it) }
                ticket.venueId?.let { put("venue_id", it) }
            }

            val response = httpClient.post("$supabaseUrl/rest/v1/reservations") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                contentType(ContentType.Application.Json)
                setBody(jsonBody.toString())
            }
            response.status.value in 200..299
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (e: Exception) {
            false
        }
    }

    suspend fun finishReservation(ticketCode: String): Boolean {
        if (!isConfigured() || ticketCode.isBlank()) return false
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/reservations?ticket_code=eq.${Uri.encode(ticketCode.trim())}&status=in.(ACTIVE,CHECKED_IN)") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().put("status", "COMPLETED").toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun finishReservationsForTable(venueId: String, areaName: String): Boolean {
        if (!isConfigured() || venueId.isBlank() || areaName.isBlank()) return false
        return try {
            val response = httpClient.patch(
                "$supabaseUrl/rest/v1/reservations?venue_id=eq.${Uri.encode(venueId)}&area_name=eq.${Uri.encode(areaName)}&status=in.(ACTIVE,CHECKED_IN)"
            ) {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=minimal")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().put("status", "COMPLETED").toString())
            }
            response.status.value in 200..299
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun createReview(venueId: String, reservationId: String, rating: Int, bodyText: String, tags: List<String>): Boolean {
        val userId = currentUserId() ?: return false
        if (!isConfigured() || venueId.isBlank() || reservationId.isBlank()) return false
        return try {
            val response = httpClient.post("$supabaseUrl/rest/v1/reviews?on_conflict=user_id,reservation_id") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "resolution=merge-duplicates,return=minimal")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().apply { put("venue_id", venueId); put("user_id", userId); put("reservation_id", reservationId); put("rating", rating.coerceIn(1, 5)); put("body", bodyText); put("tags", JSONArray(tags)) }.toString())
            }
            response.status.value in 200..299
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun getReservations(): List<ReservationTicket>? {
        if (!isConfigured()) return null
        return try {
            val response = httpClient.get("$supabaseUrl/rest/v1/reservations?select=*&order=created_at.desc") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
            }
            if (response.status.value !in 200..299) return null
            val rows = JSONArray(response.bodyAsText())
            buildList {
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    add(
                        ReservationTicket(
                            ticketCode = row.optString("ticket_code", row.optString("id")),
                            venueName = row.optString("venue_name"),
                            areaName = row.optString("area_name"),
                            arrivalTime = row.optString("arrival_time"),
                            assignedSeat = row.optString("assigned_seat"),
                            isPaid = row.optBoolean("is_paid"),
                            totalAmount = row.optInt("total_amount"),
                            itemsSummary = row.optString("items_summary"),
                            status = nullableString(row, "status") ?: "ACTIVE",
                            userId = nullableString(row, "owner_id"),
                            venueId = nullableString(row, "venue_id"),
                            createdAtMillis = nullableString(row, "created_at")?.let { raw ->
                                runCatching { java.time.OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()
                            }
                        )
                    )
                }
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) {
            null
        }
    }

    suspend fun updateTableStatus(sessionId: String, status: String, title: String?): Boolean {
        if (!isConfigured()) return false
        return try {
            val body = JSONObject().apply {
                put("circle_type", status)
                if (title != null) put("title", title)
                if (status == "Available") {
                    put("filled_seats", 0)
                    put("members", JSONArray())
                    put("host_user_id", JSONObject.NULL)
                    put("host_name", "")
                    put("host_initials", "")
                    put("host_role", "Waiting for first booker")
                    put("opened_at", JSONObject.NULL)
                    put("closed_at", JSONObject.NULL)
                    put("tags", JSONArray())
                    put("is_sport", false)
                    put("player_limit", 0)
                    put("court_price", 0)
                }
            }
            val response = httpClient.patch("$supabaseUrl/rest/v1/table_sessions?id=eq.$sessionId") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) {
            false
        }
    }

    suspend fun updateTableTags(sessionId: String, tags: List<String>): Boolean {
        if (!isConfigured() || sessionId.isBlank()) return false
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/table_sessions?id=eq.$sessionId") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().put("tags", JSONArray(tags.distinct())).toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun updateSportsSettings(sessionId: String, playerLimit: Int, courtPrice: Int): Boolean {
        if (!isConfigured() || sessionId.isBlank()) return false
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/table_sessions?id=eq.$sessionId") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation"); contentType(ContentType.Application.Json)
                setBody(JSONObject().apply {
                    put("is_sport", true)
                    put("player_limit", playerLimit.coerceAtLeast(1))
                    put("court_price", courtPrice.coerceAtLeast(0))
                }.toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun updateTableMembers(sessionId: String, members: List<TableMember>): Boolean {
        if (!isConfigured() || sessionId.isBlank()) return false
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/table_sessions?id=eq.$sessionId") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=minimal"); contentType(ContentType.Application.Json)
                setBody(JSONObject().put("members", JSONArray(members.map { member ->
                    JSONObject().apply {
                        put("name", member.name); put("initials", member.initials)
                        put("is_host", member.isHost); put("seat_number", member.seatNumber)
                        put("payment_status", member.paymentStatus)
                    }
                })).toString())
            }
            response.status.value in 200..299
        } catch (_: Exception) { false }
    }

    suspend fun markTableMemberPaid(sessionId: String, seatNumber: Int): Boolean {
        if (!isConfigured() || sessionId.isBlank()) return false
        return try {
            val lookup = httpClient.get("$supabaseUrl/rest/v1/table_sessions?id=eq.$sessionId&select=members&limit=1") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
            }
            val rows = JSONArray(lookup.bodyAsText())
            if (rows.length() == 0) return false
            val members = rows.getJSONObject(0).optJSONArray("members") ?: JSONArray()
            for (index in 0 until members.length()) {
                val member = members.optJSONObject(index) ?: continue
                if (member.optInt("seat_number") == seatNumber) member.put("payment_status", "PAID")
            }
            val response = httpClient.patch("$supabaseUrl/rest/v1/table_sessions?id=eq.$sessionId") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=minimal"); contentType(ContentType.Application.Json)
                setBody(JSONObject().put("members", members).toString())
            }
            response.status.value in 200..299
        } catch (_: Exception) { false }
    }

    suspend fun markReservationPaid(ticketCode: String, amount: Int, itemsSummary: String): Boolean {
        if (!isConfigured()) return false
        return try {
            val body = JSONObject().apply {
                put("is_paid", true)
                put("total_amount", amount)
                put("items_summary", itemsSummary)
                put("status", "ACTIVE")
            }
            val response = httpClient.patch("$supabaseUrl/rest/v1/reservations?ticket_code=eq.${Uri.encode(ticketCode.trim())}") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) {
            false
        }
    }

    suspend fun checkInReservation(ticketCode: String, venueId: String? = null): Boolean {
        if (!isConfigured() || ticketCode.isBlank()) return false
        val venueFilter = venueId?.takeIf { it.isNotBlank() }?.let { "&venue_id=eq.${Uri.encode(it)}" }.orEmpty()
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/reservations?ticket_code=eq.${Uri.encode(ticketCode.trim())}&status=eq.ACTIVE$venueFilter") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(JSONObject().put("status", "CHECKED_IN").toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun createMenuItem(item: MenuItem): Boolean {
        if (!isConfigured()) return false
        return try {
            val body = JSONObject().apply {
                put("id", item.id); put("venue_id", item.venueId); put("name", item.name)
                put("category", item.category); put("description", item.description)
                put("price", item.price); put("is_active", true); item.imageUrl?.let { put("image_url", it) }
            }
            val response = httpClient.post("$supabaseUrl/rest/v1/menu_items") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "resolution=merge-duplicates,return=minimal")
                contentType(ContentType.Application.Json); setBody(body.toString())
            }
            response.status.value in 200..299
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun updateMenuItem(item: MenuItem): Boolean {
        if (!isConfigured()) return false
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/menu_items?id=eq.${item.id}") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation"); contentType(ContentType.Application.Json)
                setBody(JSONObject().apply { put("name", item.name); put("category", item.category); put("description", item.description); put("price", item.price); item.imageUrl?.let { put("image_url", it) } }.toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun deleteMenuItem(id: String): Boolean {
        if (!isConfigured() || id.isBlank()) return false
        return try {
            val response = httpClient.patch("$supabaseUrl/rest/v1/menu_items?id=eq.$id") {
                header("apikey", supabaseAnonKey); header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "return=representation"); contentType(ContentType.Application.Json)
                setBody(JSONObject().put("is_active", false).toString())
            }
            if (response.status.value !in 200..299) false
            else JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) { false }
    }

    suspend fun createTableSession(session: TableSession): Boolean {
        if (!isConfigured()) return false
        return try {
            val body = JSONObject().apply {
                put("id", session.id)
                put("venue_id", session.venueId)
                put("table_number", session.tableNumber)
                put("location_area", session.locationArea)
                put("title", session.title)
                put("circle_type", session.circleType)
                session.hostUserId?.let { put("host_user_id", it) }
                put("visibility", session.visibility)
                put("description", session.description)
                put("host_name", session.hostName)
                put("host_role", session.hostRole)
                put("host_initials", session.hostInitials)
                put("total_seats", session.totalSeats)
                put("filled_seats", session.filledSeats)
                put("opened_at", session.openedAt?.let { it } ?: JSONObject.NULL)
                put("closed_at", session.closedAt?.let { it } ?: JSONObject.NULL)
                put("is_sport", session.isSport)
                put("court_price", session.courtPrice)
                put("player_limit", session.playerLimit)
                put("pricing_mode", session.pricingMode)
                put("availability_start", session.availabilityStart)
                put("availability_end", session.availabilityEnd)
                put("tags", JSONArray(session.tags))
                put("members", JSONArray(session.members.map { member ->
                    JSONObject().apply {
                        put("name", member.name)
                        put("initials", member.initials)
                        put("is_host", member.isHost)
                        put("seat_number", member.seatNumber)
                        put("payment_status", member.paymentStatus)
                        member.userId?.let { put("user_id", it) }
                    }
                }))
            }
            val response = httpClient.post("$supabaseUrl/rest/v1/table_sessions") {
                header("apikey", supabaseAnonKey)
                header("Authorization", "Bearer ${bearerToken()}")
                header("Prefer", "resolution=merge-duplicates,return=representation")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            response.status.value in 200..299 && JSONArray(response.bodyAsText()).length() > 0
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel } catch (_: Exception) {
            false
        }
    }
}
