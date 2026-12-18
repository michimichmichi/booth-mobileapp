package org.umn.booth.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.umn.booth.data.model.ReservationTicket
import org.umn.booth.data.model.MenuItem
import org.umn.booth.data.model.TableMember
import org.umn.booth.data.model.TableSession
import org.umn.booth.data.model.Venue
import org.umn.booth.data.model.capacity

class BoothDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    data class PendingOperation(val id: String, val type: String, val payload: String, val attempts: Int = 0)

    companion object {
        private const val DATABASE_NAME = "booth_offline.db"
        private const val DATABASE_VERSION = 11

        const val TABLE_VENUES = "venues"
        const val TABLE_SESSIONS = "table_sessions"
        const val TABLE_RESERVATIONS = "reservations"
        const val TABLE_MENU_ITEMS = "menu_items"
        const val TABLE_PENDING_OPERATIONS = "pending_operations"
        const val TABLE_PENDING_REVIEWS = "pending_reviews"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_VENUES (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                category TEXT NOT NULL,
                address TEXT NOT NULL,
                distance_km REAL NOT NULL,
                rating REAL NOT NULL,
                review_count INTEGER NOT NULL,
                price_range TEXT NOT NULL,
                operating_hours TEXT NOT NULL,
                image_res INTEGER NOT NULL,
                image_url TEXT,
                amenities TEXT NOT NULL,
                active_booths_count INTEGER NOT NULL,
                is_verified_partner INTEGER NOT NULL DEFAULT 0,
                latitude REAL NOT NULL DEFAULT -6.2558,
                longitude REAL NOT NULL DEFAULT 106.6293
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_MENU_ITEMS (
                id TEXT PRIMARY KEY,
                venue_id TEXT NOT NULL,
                name TEXT NOT NULL,
                category TEXT NOT NULL,
                description TEXT NOT NULL,
                price INTEGER NOT NULL,
                image_res INTEGER NOT NULL,
                image_url TEXT
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_SESSIONS (
                id TEXT PRIMARY KEY,
                venue_id TEXT NOT NULL,
                table_number TEXT NOT NULL,
                location_area TEXT NOT NULL,
                title TEXT NOT NULL,
                circle_type TEXT NOT NULL,
                host_user_id TEXT,
                host_name TEXT NOT NULL,
                host_role TEXT NOT NULL,
                host_initials TEXT NOT NULL,
                total_seats INTEGER NOT NULL,
                filled_seats INTEGER NOT NULL,
                visibility TEXT NOT NULL DEFAULT 'PUBLIC',
                description TEXT NOT NULL DEFAULT '',
                opened_at TEXT,
                closed_at TEXT,
                is_sport INTEGER NOT NULL DEFAULT 0,
                court_price INTEGER NOT NULL DEFAULT 0,
                player_limit INTEGER NOT NULL DEFAULT 0,
                pricing_mode TEXT NOT NULL DEFAULT 'PER_HOUR',
                availability_start TEXT NOT NULL DEFAULT '',
                availability_end TEXT NOT NULL DEFAULT '',
                tags TEXT NOT NULL,
                members TEXT NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_RESERVATIONS (
                id TEXT PRIMARY KEY,
                ticket_code TEXT NOT NULL,
                venue_name TEXT NOT NULL,
                area_name TEXT NOT NULL,
                arrival_time TEXT NOT NULL,
                assigned_seat TEXT NOT NULL,
                is_paid INTEGER NOT NULL DEFAULT 0,
                total_amount INTEGER NOT NULL,
                items_summary TEXT NOT NULL,
                owner_id TEXT,
                venue_id TEXT,
                sync_status TEXT NOT NULL DEFAULT 'SYNCED',
                sync_attempts INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL DEFAULT 'ACTIVE',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_PENDING_OPERATIONS (
                id TEXT PRIMARY KEY,
                operation_type TEXT NOT NULL,
                payload TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                attempts INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_PENDING_REVIEWS (
                reservation_id TEXT PRIMARY KEY,
                venue_id TEXT NOT NULL,
                rating INTEGER NOT NULL,
                body TEXT NOT NULL,
                tags TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 7) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS $TABLE_PENDING_OPERATIONS (" +
                    "id TEXT PRIMARY KEY, operation_type TEXT NOT NULL, payload TEXT NOT NULL, created_at INTEGER NOT NULL, attempts INTEGER NOT NULL DEFAULT 0)"
            )
        }
        if (oldVersion < 10) {
            runCatching { db.execSQL("ALTER TABLE $TABLE_PENDING_OPERATIONS ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN pricing_mode TEXT NOT NULL DEFAULT 'PER_HOUR'") }
            runCatching { db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN availability_start TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN availability_end TEXT NOT NULL DEFAULT ''") }
        }
        if (oldVersion < 11) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS $TABLE_PENDING_REVIEWS (" +
                    "reservation_id TEXT PRIMARY KEY, venue_id TEXT NOT NULL, rating INTEGER NOT NULL, " +
                    "body TEXT NOT NULL, tags TEXT NOT NULL, created_at INTEGER NOT NULL)"
            )
        }
        if (oldVersion < 8) {
            runCatching { db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN opened_at TEXT") }
            runCatching { db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN closed_at TEXT") }
        }
        if (oldVersion < 9) {
            runCatching { db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN is_sport INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN court_price INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN player_limit INTEGER NOT NULL DEFAULT 0") }
        }
    }

    fun getAllVenues(): List<Venue> {
        val venues = mutableListOf<Venue>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_VENUES", null)
        cursor.use { c ->
            val idIdx = c.getColumnIndexOrThrow("id")
            val nameIdx = c.getColumnIndexOrThrow("name")
            val catIdx = c.getColumnIndexOrThrow("category")
            val addrIdx = c.getColumnIndexOrThrow("address")
            val distIdx = c.getColumnIndexOrThrow("distance_km")
            val ratingIdx = c.getColumnIndexOrThrow("rating")
            val revIdx = c.getColumnIndexOrThrow("review_count")
            val priceIdx = c.getColumnIndexOrThrow("price_range")
            val opIdx = c.getColumnIndexOrThrow("operating_hours")
            val imgIdx = c.getColumnIndexOrThrow("image_res")
            val amenIdx = c.getColumnIndexOrThrow("amenities")
            val boothsIdx = c.getColumnIndexOrThrow("active_booths_count")
            val verIdx = c.getColumnIndexOrThrow("is_verified_partner")
            val latIdx = c.getColumnIndex("latitude")
            val lngIdx = c.getColumnIndex("longitude")

            while (c.moveToNext()) {
                val amenities = c.getString(amenIdx).split("|||").filter { it.isNotEmpty() }
                val lat = if (latIdx != -1 && !c.isNull(latIdx)) c.getDouble(latIdx) else -6.2558
                val lng = if (lngIdx != -1 && !c.isNull(lngIdx)) c.getDouble(lngIdx) else 106.6293
                venues.add(
                    Venue(
                        id = c.getString(idIdx),
                        name = c.getString(nameIdx),
                        category = c.getString(catIdx),
                        address = c.getString(addrIdx),
                        distanceKm = c.getDouble(distIdx),
                        rating = c.getDouble(ratingIdx),
                        reviewCount = c.getInt(revIdx),
                        priceRange = c.getString(priceIdx),
                        operatingHours = c.getString(opIdx),
                        imageRes = c.getInt(imgIdx),
                        imageUrl = c.getString(c.getColumnIndexOrThrow("image_url")),
                        amenities = amenities,
                        activeBoothsCount = c.getInt(boothsIdx),
                        isVerifiedPartner = c.getInt(verIdx) == 1,
                        latitude = lat,
                        longitude = lng
                    )
                )
            }
        }
        return venues
    }

    fun deleteVenuesExcept(keepIds: Set<String>) {
        val db = writableDatabase
        val ids = mutableListOf<String>()
        db.rawQuery("SELECT id FROM $TABLE_VENUES", null).use { c ->
            while (c.moveToNext()) ids.add(c.getString(0))
        }
        ids.filter { it !in keepIds }.forEach { id ->
            db.delete(TABLE_VENUES, "id = ?", arrayOf(id))
        }
    }

    fun deleteTableSessionsExcept(keepIds: Set<String>, venueId: String? = null) {
        val db = writableDatabase
        val ids = mutableListOf<String>()
        val query = if (venueId != null) {
            db.rawQuery("SELECT id FROM $TABLE_SESSIONS WHERE venue_id = ?", arrayOf(venueId))
        } else {
            db.rawQuery("SELECT id FROM $TABLE_SESSIONS", null)
        }
        query.use { c ->
            while (c.moveToNext()) ids.add(c.getString(0))
        }
        ids.filter { it !in keepIds }.forEach { id ->
            db.delete(TABLE_SESSIONS, "id = ?", arrayOf(id))
        }
    }

    fun deleteMenuItemsForVenueExcept(venueId: String, keepIds: Set<String>) {
        val db = writableDatabase
        val ids = mutableListOf<String>()
        db.rawQuery("SELECT id FROM $TABLE_MENU_ITEMS WHERE venue_id = ?", arrayOf(venueId)).use { c ->
            while (c.moveToNext()) ids.add(c.getString(0))
        }
        ids.filter { it !in keepIds }.forEach { id ->
            db.delete(TABLE_MENU_ITEMS, "id = ?", arrayOf(id))
        }
    }

    fun upsertVenue(venue: Venue) {
        val values = ContentValues().apply {
            put("id", venue.id)
            put("name", venue.name)
            put("category", venue.category)
            put("address", venue.address)
            put("distance_km", venue.distanceKm)
            put("rating", venue.rating)
            put("review_count", venue.reviewCount)
            put("price_range", venue.priceRange)
            put("operating_hours", venue.operatingHours)
            put("image_res", venue.imageRes)
            put("image_url", venue.imageUrl)
            put("amenities", venue.amenities.joinToString("|||"))
            put("active_booths_count", venue.activeBoothsCount)
            put("is_verified_partner", if (venue.isVerifiedPartner) 1 else 0)
            put("latitude", venue.latitude)
            put("longitude", venue.longitude)
        }
        writableDatabase.insertWithOnConflict(TABLE_VENUES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun upsertMenuItem(item: MenuItem) {
        val values = ContentValues().apply {
            put("id", item.id)
            put("venue_id", item.venueId)
            put("name", item.name)
            put("category", item.category)
            put("description", item.description)
            put("price", item.price)
            put("image_res", item.imageRes)
            put("image_url", item.imageUrl)
        }
        writableDatabase.insertWithOnConflict(TABLE_MENU_ITEMS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteMenuItem(itemId: String) {
        writableDatabase.delete(TABLE_MENU_ITEMS, "id = ?", arrayOf(itemId))
    }

    fun enqueueOperation(id: String, type: String, payload: String) {
        val values = ContentValues().apply {
            put("id", id)
            put("operation_type", type)
            put("payload", payload)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(TABLE_PENDING_OPERATIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getPendingOperations(): List<PendingOperation> {
        val operations = mutableListOf<PendingOperation>()
        readableDatabase.rawQuery(
            "SELECT id, operation_type, payload, attempts FROM $TABLE_PENDING_OPERATIONS ORDER BY created_at ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                operations += PendingOperation(cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getInt(3))
            }
        }
        return operations
    }

    fun getPendingOperationCount(): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM $TABLE_PENDING_OPERATIONS", null
    ).use { cursor ->
        if (cursor.moveToFirst()) cursor.getInt(0) else 0
    }

    fun getPendingOperationFailureCount(minAttempts: Int): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM $TABLE_PENDING_OPERATIONS WHERE attempts >= ?",
        arrayOf(minAttempts.toString())
    ).use { cursor ->
        if (cursor.moveToFirst()) cursor.getInt(0) else 0
    }

    fun removeOperation(id: String) {
        writableDatabase.delete(TABLE_PENDING_OPERATIONS, "id = ?", arrayOf(id))
    }

    fun recordOperationFailure(id: String): Int {
        val db = writableDatabase
        db.execSQL("UPDATE $TABLE_PENDING_OPERATIONS SET attempts = attempts + 1 WHERE id = ?", arrayOf(id))
        return db.rawQuery(
            "SELECT attempts FROM $TABLE_PENDING_OPERATIONS WHERE id = ? LIMIT 1",
            arrayOf(id)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
    }

    fun clearPrivateUserData() {
        writableDatabase.delete(TABLE_RESERVATIONS, null, null)
        writableDatabase.delete(TABLE_PENDING_OPERATIONS, null, null)
    }

    fun getMenuItemsForVenue(venueId: String): List<MenuItem> {
        val result = mutableListOf<MenuItem>()
        readableDatabase.rawQuery("SELECT * FROM $TABLE_MENU_ITEMS WHERE venue_id = ? ORDER BY name", arrayOf(venueId)).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    MenuItem(
                        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                        name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                        category = cursor.getString(cursor.getColumnIndexOrThrow("category")),
                        description = cursor.getString(cursor.getColumnIndexOrThrow("description")),
                        price = cursor.getInt(cursor.getColumnIndexOrThrow("price")),
                        imageRes = cursor.getInt(cursor.getColumnIndexOrThrow("image_res")),
                        venueId = cursor.getString(cursor.getColumnIndexOrThrow("venue_id")),
                        imageUrl = cursor.getString(cursor.getColumnIndexOrThrow("image_url"))
                    )
                )
            }
        }
        return result
    }

    fun getVenueById(venueId: String): Venue? {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_VENUES WHERE id = ?", arrayOf(venueId))
        cursor.use { c ->
            if (c.moveToFirst()) {
                val amenities = c.getString(c.getColumnIndexOrThrow("amenities")).split("|||").filter { it.isNotEmpty() }
                val latIdx = c.getColumnIndex("latitude")
                val lngIdx = c.getColumnIndex("longitude")
                val lat = if (latIdx != -1 && !c.isNull(latIdx)) c.getDouble(latIdx) else -6.2558
                val lng = if (lngIdx != -1 && !c.isNull(lngIdx)) c.getDouble(lngIdx) else 106.6293
                return Venue(
                    id = c.getString(c.getColumnIndexOrThrow("id")),
                    name = c.getString(c.getColumnIndexOrThrow("name")),
                    category = c.getString(c.getColumnIndexOrThrow("category")),
                    address = c.getString(c.getColumnIndexOrThrow("address")),
                    distanceKm = c.getDouble(c.getColumnIndexOrThrow("distance_km")),
                    rating = c.getDouble(c.getColumnIndexOrThrow("rating")),
                    reviewCount = c.getInt(c.getColumnIndexOrThrow("review_count")),
                    priceRange = c.getString(c.getColumnIndexOrThrow("price_range")),
                    operatingHours = c.getString(c.getColumnIndexOrThrow("operating_hours")),
                    imageRes = c.getInt(c.getColumnIndexOrThrow("image_res")),
                    imageUrl = c.getString(c.getColumnIndexOrThrow("image_url")),
                    amenities = amenities,
                    activeBoothsCount = c.getInt(c.getColumnIndexOrThrow("active_booths_count")),
                    isVerifiedPartner = c.getInt(c.getColumnIndexOrThrow("is_verified_partner")) == 1,
                    latitude = lat,
                    longitude = lng
                )
            }
        }
        return null
    }

    fun getTableSessionsByVenue(venueId: String): List<TableSession> {
        val sessions = mutableListOf<TableSession>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_SESSIONS WHERE venue_id = ?", arrayOf(venueId))
        cursor.use { c ->
            val idIdx = c.getColumnIndexOrThrow("id")
            val vIdIdx = c.getColumnIndexOrThrow("venue_id")
            val tblIdx = c.getColumnIndexOrThrow("table_number")
            val locIdx = c.getColumnIndexOrThrow("location_area")
            val titleIdx = c.getColumnIndexOrThrow("title")
            val circIdx = c.getColumnIndexOrThrow("circle_type")
            val hNameIdx = c.getColumnIndexOrThrow("host_name")
            val hRoleIdx = c.getColumnIndexOrThrow("host_role")
            val hInitIdx = c.getColumnIndexOrThrow("host_initials")
            val totIdx = c.getColumnIndexOrThrow("total_seats")
            val filIdx = c.getColumnIndexOrThrow("filled_seats")
            val hostUserIdx = c.getColumnIndexOrThrow("host_user_id")
            val visibilityIdx = c.getColumnIndexOrThrow("visibility")
            val descriptionIdx = c.getColumnIndexOrThrow("description")
            val openedAtIdx = c.getColumnIndexOrThrow("opened_at")
            val closedAtIdx = c.getColumnIndexOrThrow("closed_at")
            val sportIdx = c.getColumnIndexOrThrow("is_sport")
            val courtPriceIdx = c.getColumnIndexOrThrow("court_price")
            val playerLimitIdx = c.getColumnIndexOrThrow("player_limit")
            val pricingModeIdx = c.getColumnIndexOrThrow("pricing_mode")
            val availabilityStartIdx = c.getColumnIndexOrThrow("availability_start")
            val availabilityEndIdx = c.getColumnIndexOrThrow("availability_end")
            val tagIdx = c.getColumnIndexOrThrow("tags")
            val memIdx = c.getColumnIndexOrThrow("members")

            while (c.moveToNext()) {
                val tags = c.getString(tagIdx).split("|||").filter { it.isNotEmpty() }
                val membersRaw = c.getString(memIdx).split(";;;").filter { it.isNotEmpty() }
                val members = membersRaw.mapNotNull { m ->
                    val parts = m.split(":::")
                    if (parts.size >= 4) {
                        TableMember(
                            name = parts[0],
                            initials = parts[1],
                            isHost = parts[2].toBoolean(),
                            seatNumber = parts[3].toIntOrNull() ?: 1,
                            paymentStatus = parts.getOrNull(4) ?: "PENDING",
                            userId = parts.getOrNull(5)?.takeIf { it.isNotBlank() }
                        )
                    } else null
                }

                sessions.add(
                    TableSession(
                        id = c.getString(idIdx),
                        venueId = c.getString(vIdIdx),
                        tableNumber = c.getString(tblIdx),
                        locationArea = c.getString(locIdx),
                        title = c.getString(titleIdx),
                        circleType = c.getString(circIdx),
                        hostName = c.getString(hNameIdx),
                        hostRole = c.getString(hRoleIdx),
                        hostInitials = c.getString(hInitIdx),
                        totalSeats = c.getInt(totIdx),
                        filledSeats = c.getInt(filIdx),
                        tags = tags,
                        members = members,
                        hostUserId = c.getString(hostUserIdx),
                        visibility = c.getString(visibilityIdx),
                        description = c.getString(descriptionIdx),
                        openedAt = c.getString(openedAtIdx),
                        closedAt = c.getString(closedAtIdx),
                        isSport = c.getInt(sportIdx) != 0,
                        courtPrice = c.getInt(courtPriceIdx),
                        playerLimit = c.getInt(playerLimitIdx),
                        pricingMode = c.getString(pricingModeIdx),
                        availabilityStart = c.getString(availabilityStartIdx),
                        availabilityEnd = c.getString(availabilityEndIdx)
                    )
                )
            }
        }
        return sessions
    }

    fun getTableSessionById(sessionId: String): TableSession? {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_SESSIONS WHERE id = ?", arrayOf(sessionId))
        cursor.use { c ->
            if (c.moveToFirst()) {
                val tags = c.getString(c.getColumnIndexOrThrow("tags")).split("|||").filter { it.isNotEmpty() }
                val membersRaw = c.getString(c.getColumnIndexOrThrow("members")).split(";;;").filter { it.isNotEmpty() }
                val members = membersRaw.mapNotNull { m ->
                    val parts = m.split(":::")
                    if (parts.size >= 4) {
                        TableMember(
                            name = parts[0],
                            initials = parts[1],
                            isHost = parts[2].toBoolean(),
                            seatNumber = parts[3].toIntOrNull() ?: 1,
                            paymentStatus = parts.getOrNull(4) ?: "PENDING",
                            userId = parts.getOrNull(5)?.takeIf { it.isNotBlank() }
                        )
                    } else null
                }

                return TableSession(
                    id = c.getString(c.getColumnIndexOrThrow("id")),
                    venueId = c.getString(c.getColumnIndexOrThrow("venue_id")),
                    tableNumber = c.getString(c.getColumnIndexOrThrow("table_number")),
                    locationArea = c.getString(c.getColumnIndexOrThrow("location_area")),
                    title = c.getString(c.getColumnIndexOrThrow("title")),
                    circleType = c.getString(c.getColumnIndexOrThrow("circle_type")),
                    hostName = c.getString(c.getColumnIndexOrThrow("host_name")),
                    hostRole = c.getString(c.getColumnIndexOrThrow("host_role")),
                    hostInitials = c.getString(c.getColumnIndexOrThrow("host_initials")),
                    totalSeats = c.getInt(c.getColumnIndexOrThrow("total_seats")),
                    filledSeats = c.getInt(c.getColumnIndexOrThrow("filled_seats")),
                    tags = tags,
                    members = members,
                    hostUserId = c.getString(c.getColumnIndexOrThrow("host_user_id")),
                    visibility = c.getString(c.getColumnIndexOrThrow("visibility")),
                    description = c.getString(c.getColumnIndexOrThrow("description")),
                    openedAt = c.getString(c.getColumnIndexOrThrow("opened_at")),
                    closedAt = c.getString(c.getColumnIndexOrThrow("closed_at")),
                    isSport = c.getInt(c.getColumnIndexOrThrow("is_sport")) != 0,
                    courtPrice = c.getInt(c.getColumnIndexOrThrow("court_price")),
                    playerLimit = c.getInt(c.getColumnIndexOrThrow("player_limit")),
                    pricingMode = c.getString(c.getColumnIndexOrThrow("pricing_mode")),
                    availabilityStart = c.getString(c.getColumnIndexOrThrow("availability_start")),
                    availabilityEnd = c.getString(c.getColumnIndexOrThrow("availability_end"))
                )
            }
        }
        return null
    }

    fun insertOrUpdateReservation(ticket: ReservationTicket, syncStatus: String = "SYNCED", status: String = ticket.status) {
        val db = writableDatabase
        val existingCreatedAt = db.rawQuery(
            "SELECT created_at FROM $TABLE_RESERVATIONS WHERE ticket_code = ? LIMIT 1",
            arrayOf(ticket.ticketCode)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
        val cv = ContentValues().apply {
            put("id", ticket.ticketCode)
            put("ticket_code", ticket.ticketCode)
            put("venue_name", ticket.venueName)
            put("area_name", ticket.areaName)
            put("arrival_time", ticket.arrivalTime)
            put("assigned_seat", ticket.assignedSeat)
            put("is_paid", if (ticket.isPaid) 1 else 0)
            put("total_amount", ticket.totalAmount)
            put("items_summary", ticket.itemsSummary)
            put("owner_id", ticket.userId)
            put("venue_id", ticket.venueId)
            put("sync_status", syncStatus)
            put("status", status)
            put("created_at", ticket.createdAtMillis ?: existingCreatedAt ?: System.currentTimeMillis())
        }
        db.insertWithOnConflict(TABLE_RESERVATIONS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun markReservationPaid(ticketCode: String, amount: Int, itemsSummary: String) {
        val values = ContentValues().apply {
            put("is_paid", 1)
            put("total_amount", amount)
            put("items_summary", itemsSummary)
        }
        writableDatabase.update(TABLE_RESERVATIONS, values, "ticket_code = ?", arrayOf(ticketCode))
    }

    fun markReservationCheckedIn(ticketCode: String) {
        val values = ContentValues().apply { put("status", "CHECKED_IN") }
        writableDatabase.update(TABLE_RESERVATIONS, values, "ticket_code = ?", arrayOf(ticketCode))
    }

    fun finishReservation(ticketCode: String) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("status", "COMPLETED")
        }
        db.update(TABLE_RESERVATIONS, cv, "ticket_code = ?", arrayOf(ticketCode))
    }

    fun finishReservationsForTable(venueId: String, areaName: String) {
        val values = ContentValues().apply { put("status", "COMPLETED") }
        writableDatabase.update(
            TABLE_RESERVATIONS,
            values,
            "venue_id = ? AND area_name = ? AND status IN ('ACTIVE', 'CHECKED_IN')",
            arrayOf(venueId, areaName)
        )
    }

    fun getAllTableSessions(): List<TableSession> {
        val sessions = mutableListOf<TableSession>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_SESSIONS", null)
        cursor.use { c ->
            val idIdx = c.getColumnIndexOrThrow("id")
            val vIdIdx = c.getColumnIndexOrThrow("venue_id")
            val tblIdx = c.getColumnIndexOrThrow("table_number")
            val locIdx = c.getColumnIndexOrThrow("location_area")
            val titleIdx = c.getColumnIndexOrThrow("title")
            val circIdx = c.getColumnIndexOrThrow("circle_type")
            val hNameIdx = c.getColumnIndexOrThrow("host_name")
            val hRoleIdx = c.getColumnIndexOrThrow("host_role")
            val hInitIdx = c.getColumnIndexOrThrow("host_initials")
            val totIdx = c.getColumnIndexOrThrow("total_seats")
            val filIdx = c.getColumnIndexOrThrow("filled_seats")
            val tagIdx = c.getColumnIndexOrThrow("tags")
            val memIdx = c.getColumnIndexOrThrow("members")
            val openedAtIdx = c.getColumnIndexOrThrow("opened_at")
            val closedAtIdx = c.getColumnIndexOrThrow("closed_at")
            val sportIdx = c.getColumnIndexOrThrow("is_sport")
            val courtPriceIdx = c.getColumnIndexOrThrow("court_price")
            val playerLimitIdx = c.getColumnIndexOrThrow("player_limit")

            while (c.moveToNext()) {
                val tags = c.getString(tagIdx).split("|||").filter { it.isNotEmpty() }
                val membersRaw = c.getString(memIdx).split(";;;").filter { it.isNotEmpty() }
                val members = membersRaw.mapNotNull { m ->
                    val parts = m.split(":::")
                    if (parts.size >= 4) {
                        TableMember(
                            name = parts[0],
                            initials = parts[1],
                            isHost = parts[2].toBoolean(),
                            seatNumber = parts[3].toIntOrNull() ?: 1,
                            paymentStatus = parts.getOrNull(4) ?: "PENDING",
                            userId = parts.getOrNull(5)?.takeIf { it.isNotBlank() }
                        )
                    } else null
                }

                sessions.add(
                    TableSession(
                        id = c.getString(idIdx),
                        venueId = c.getString(vIdIdx),
                        tableNumber = c.getString(tblIdx),
                        locationArea = c.getString(locIdx),
                        title = c.getString(titleIdx),
                        circleType = c.getString(circIdx),
                        hostName = c.getString(hNameIdx),
                        hostRole = c.getString(hRoleIdx),
                        hostInitials = c.getString(hInitIdx),
                        totalSeats = c.getInt(totIdx),
                        filledSeats = c.getInt(filIdx),
                        tags = tags,
                        members = members,
                        hostUserId = c.getString(c.getColumnIndexOrThrow("host_user_id")),
                        visibility = c.getString(c.getColumnIndexOrThrow("visibility")),
                        description = c.getString(c.getColumnIndexOrThrow("description")),
                        openedAt = c.getString(openedAtIdx),
                        closedAt = c.getString(closedAtIdx),
                        isSport = c.getInt(sportIdx) != 0,
                        courtPrice = c.getInt(courtPriceIdx),
                        playerLimit = c.getInt(playerLimitIdx)
                    )
                )
            }
        }
        return sessions
    }

    fun getLatestReservation(): ReservationTicket? {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_RESERVATIONS ORDER BY created_at DESC LIMIT 1", null)
        cursor.use { c ->
            if (c.moveToFirst()) {
                return parseReservationRow(c)
            }
        }
        return null
    }

    fun getReservationByCode(ticketCode: String): ReservationTicket? {
        val db = readableDatabase
        db.rawQuery(
            "SELECT * FROM $TABLE_RESERVATIONS WHERE ticket_code = ? LIMIT 1",
            arrayOf(ticketCode)
        ).use { cursor ->
            if (cursor.moveToFirst()) return parseReservationRow(cursor)
        }
        return null
    }

    fun getActiveReservation(): ReservationTicket? {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_RESERVATIONS WHERE status IN ('ACTIVE', 'CHECKED_IN') ORDER BY created_at DESC LIMIT 1", null)
        cursor.use { c ->
            if (c.moveToFirst()) {
                return parseReservationRow(c)
            }
        }
        return null
    }

    fun getReservationHistory(): List<ReservationTicket> {
        val list = mutableListOf<ReservationTicket>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_RESERVATIONS WHERE status = 'COMPLETED' ORDER BY created_at DESC", null)
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(parseReservationRow(c))
            }
        }
        return list
    }

    fun getAllReservations(): List<ReservationTicket> {
        val list = mutableListOf<ReservationTicket>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_RESERVATIONS ORDER BY created_at DESC", null)
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(parseReservationRow(c))
            }
        }
        return list
    }

    fun getReservationsForVenueId(venueId: String): List<ReservationTicket> {
        val list = mutableListOf<ReservationTicket>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_RESERVATIONS WHERE venue_id = ? ORDER BY created_at DESC", arrayOf(venueId))
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(parseReservationRow(c))
            }
        }
        return list
    }

    private fun parseReservationRow(c: android.database.Cursor): ReservationTicket {
        return ReservationTicket(
            ticketCode = c.getString(c.getColumnIndexOrThrow("ticket_code")),
            venueName = c.getString(c.getColumnIndexOrThrow("venue_name")),
            areaName = c.getString(c.getColumnIndexOrThrow("area_name")),
            arrivalTime = c.getString(c.getColumnIndexOrThrow("arrival_time")),
            assignedSeat = c.getString(c.getColumnIndexOrThrow("assigned_seat")),
            isPaid = c.getInt(c.getColumnIndexOrThrow("is_paid")) == 1,
            totalAmount = c.getInt(c.getColumnIndexOrThrow("total_amount")),
            itemsSummary = c.getString(c.getColumnIndexOrThrow("items_summary")),
            status = c.getString(c.getColumnIndexOrThrow("status")),
            userId = c.getString(c.getColumnIndexOrThrow("owner_id")),
            venueId = c.getString(c.getColumnIndexOrThrow("venue_id"))
        )
    }

    fun updateTableStatus(sessionId: String, status: String, circleTitle: String?) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("circle_type", status)
            if (circleTitle != null) {
                put("title", circleTitle)
            }
            if (status == "Available") {
                put("filled_seats", 0)
                put("members", "")
                putNull("host_user_id")
                put("host_name", "")
                put("host_initials", "")
                put("host_role", "Waiting for first booker")
                putNull("opened_at")
                putNull("closed_at")
                put("tags", "")
                put("is_sport", 0)
                put("player_limit", 0)
                put("court_price", 0)
            }
        }
        db.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(sessionId))
    }

    fun updateTableTags(sessionId: String, tags: List<String>) {
        val values = ContentValues().apply { put("tags", tags.joinToString("|||")) }
        writableDatabase.update(TABLE_SESSIONS, values, "id = ?", arrayOf(sessionId))
    }

    fun updateSportsSettings(sessionId: String, playerLimit: Int, courtPrice: Int) {
        val values = ContentValues().apply {
            put("is_sport", 1)
            put("player_limit", playerLimit.coerceAtLeast(1))
            put("court_price", courtPrice.coerceAtLeast(0))
        }
        writableDatabase.update(TABLE_SESSIONS, values, "id = ?", arrayOf(sessionId))
    }

    fun addTableSession(session: TableSession) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("id", session.id)
            put("venue_id", session.venueId)
            put("table_number", session.tableNumber)
            put("location_area", session.locationArea)
            put("title", session.title)
            put("circle_type", session.circleType)
            put("host_user_id", session.hostUserId)
            put("host_name", session.hostName)
            put("host_role", session.hostRole)
            put("host_initials", session.hostInitials)
            put("total_seats", session.totalSeats)
            put("filled_seats", session.filledSeats)
            put("visibility", session.visibility)
            put("description", session.description)
            put("opened_at", session.openedAt)
            put("closed_at", session.closedAt)
            put("is_sport", if (session.isSport) 1 else 0)
            put("court_price", session.courtPrice)
            put("player_limit", session.playerLimit)
            put("pricing_mode", session.pricingMode)
            put("availability_start", session.availabilityStart)
            put("availability_end", session.availabilityEnd)
            put("tags", session.tags.joinToString("|||"))
            put("members", session.members.joinToString(";;;") { "${it.name}:::${it.initials}:::${it.isHost}:::${it.seatNumber}:::${it.paymentStatus}:::${it.userId.orEmpty()}" })
        }
        db.insertWithOnConflict(TABLE_SESSIONS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun bookSeat(sessionId: String, seatNumber: Int, guestName: String, guestInitials: String, hostUserId: String? = null): TableSession? {
        val session = getTableSessionById(sessionId) ?: return null
        val capacity = if (session.isSport && session.playerLimit > 0) session.playerLimit else session.totalSeats
        if (session.circleType == "Booked" || session.closedAt != null || session.filledSeats >= capacity) return null
        val updatedMembers = session.members.toMutableList()
        updatedMembers.removeAll { it.seatNumber == seatNumber }
        val becomesHost = session.hostName.isBlank() && updatedMembers.isEmpty()
        updatedMembers.add(
            TableMember(
                name = guestName,
                initials = guestInitials,
                isHost = becomesHost,
                seatNumber = seatNumber,
                userId = hostUserId
            )
        )
        val newFilledSeats = updatedMembers.size.coerceAtMost(capacity)
        val updatedSession = session.copy(
            members = updatedMembers,
            filledSeats = newFilledSeats,
            circleType = if (session.circleType == "Available") "Active Circle" else session.circleType,
            hostName = if (becomesHost) guestName else session.hostName,
            hostInitials = if (becomesHost) guestInitials else session.hostInitials,
            hostRole = if (becomesHost) "Table host" else session.hostRole,
            hostUserId = if (becomesHost) hostUserId else session.hostUserId,
            openedAt = if (becomesHost) java.time.Instant.now().toString() else session.openedAt
        )

        val db = writableDatabase
        val cv = ContentValues().apply {
            put("filled_seats", newFilledSeats)
            put("circle_type", updatedSession.circleType)
            put("host_name", updatedSession.hostName)
            put("host_initials", updatedSession.hostInitials)
            put("host_role", updatedSession.hostRole)
            put("host_user_id", updatedSession.hostUserId)
            put("opened_at", updatedSession.openedAt)
            put("members", updatedMembers.joinToString(";;;") { "${it.name}:::${it.initials}:::${it.isHost}:::${it.seatNumber}:::${it.paymentStatus}:::${it.userId.orEmpty()}" })
        }
        db.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(sessionId))
        return updatedSession
    }

    fun removeSeatReservation(sessionId: String, seatNumber: Int): TableSession? {
        val session = getTableSessionById(sessionId) ?: return null
        val updatedMembers = session.members.filterNot { it.seatNumber == seatNumber }
        if (updatedMembers.size == session.members.size) return session
        val updated = session.copy(
            members = updatedMembers,
            filledSeats = updatedMembers.size,
            circleType = if (updatedMembers.isEmpty()) "Available" else session.circleType,
            hostUserId = if (updatedMembers.isEmpty()) null else session.hostUserId,
            hostName = if (updatedMembers.isEmpty()) "" else session.hostName,
            hostInitials = if (updatedMembers.isEmpty()) "" else session.hostInitials,
            hostRole = if (updatedMembers.isEmpty()) "Waiting for first booker" else session.hostRole
        )
        val values = ContentValues().apply {
            put("filled_seats", updated.filledSeats)
            put("circle_type", updated.circleType)
            put("host_user_id", updated.hostUserId)
            put("host_name", updated.hostName)
            put("host_initials", updated.hostInitials)
            put("host_role", updated.hostRole)
            put("members", updatedMembers.joinToString(";;;") { "${it.name}:::${it.initials}:::${it.isHost}:::${it.seatNumber}:::${it.paymentStatus}:::${it.userId.orEmpty()}" })
        }
        writableDatabase.update(TABLE_SESSIONS, values, "id = ?", arrayOf(sessionId))
        return updated
    }

    fun markMemberPaid(sessionId: String, seatNumber: Int): TableSession? {
        val session = getTableSessionById(sessionId) ?: return null
        val updatedMembers = session.members.map {
            if (it.seatNumber == seatNumber) it.copy(paymentStatus = "PAID") else it
        }
        val cv = ContentValues().apply {
            put("members", updatedMembers.joinToString(";;;") { "${it.name}:::${it.initials}:::${it.isHost}:::${it.seatNumber}:::${it.paymentStatus}:::${it.userId.orEmpty()}" })
        }
        writableDatabase.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(sessionId))
        return getTableSessionById(sessionId)
    }

    fun getPendingReservations(): List<ReservationTicket> {
        val list = mutableListOf<ReservationTicket>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_RESERVATIONS WHERE sync_status = 'PENDING' AND sync_attempts < 5", null)
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(parseReservationRow(c))
            }
        }
        return list
    }

    fun getPendingReservationCount(): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM $TABLE_RESERVATIONS WHERE sync_status = 'PENDING'", null
    ).use { cursor ->
        if (cursor.moveToFirst()) cursor.getInt(0) else 0
    }

    fun getPendingReservationFailureCount(minAttempts: Int): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM $TABLE_RESERVATIONS WHERE sync_status = 'PENDING' AND sync_attempts >= ?",
        arrayOf(minAttempts.toString())
    ).use { cursor ->
        if (cursor.moveToFirst()) cursor.getInt(0) else 0
    }

    fun savePendingReview(venueId: String, reservationId: String, rating: Int, body: String, tags: List<String>) {
        val values = ContentValues().apply {
            put("reservation_id", reservationId)
            put("venue_id", venueId)
            put("rating", rating.coerceIn(1, 5))
            put("body", body)
            put("tags", tags.joinToString("|||"))
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(TABLE_PENDING_REVIEWS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removePendingReview(reservationId: String) {
        writableDatabase.delete(TABLE_PENDING_REVIEWS, "reservation_id = ?", arrayOf(reservationId))
    }

    fun markReservationSynced(ticketCode: String) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("sync_status", "SYNCED")
        }
        db.update(TABLE_RESERVATIONS, cv, "ticket_code = ?", arrayOf(ticketCode))
    }

    fun recordReservationSyncFailure(ticketCode: String) {
        writableDatabase.execSQL(
            "UPDATE $TABLE_RESERVATIONS SET sync_attempts = sync_attempts + 1 WHERE ticket_code = ?",
            arrayOf(ticketCode)
        )
    }
}
