package org.umn.booth.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.umn.booth.data.model.ReservationTicket
import org.umn.booth.data.model.MenuItem
import org.umn.booth.data.model.TableSession
import org.umn.booth.data.model.capacity
import org.umn.booth.data.model.formatOperatingHours
import org.umn.booth.data.model.normalizeTime
import org.umn.booth.data.model.parseOperatingHours
import org.umn.booth.data.model.isSportCategory
import org.umn.booth.data.location.LocationHelper
import org.umn.booth.data.location.PhotonGeocoder
import org.umn.booth.data.location.PhotonPlace
import org.umn.booth.data.repository.BoothRepository
import org.umn.booth.ui.components.InitialsAvatar
import org.umn.booth.ui.components.OsmMapView
import org.umn.booth.ui.theme.BoothPrimary
import org.umn.booth.ui.theme.BoothSuccess
import org.umn.booth.viewmodel.MerchantDashboardViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import java.util.Locale
import java.util.UUID

private val MERCHANT_PLACE_CATEGORIES = listOf("Cafe", "Restaurant", "Games lounge", "Badminton", "Padel", "Tennis", "Sports venue")
private val MENU_CATEGORIES = listOf("Food", "Drinks", "Dessert", "Bakery", "Equipment", "Other")
private val VENUE_PRICE_BUCKETS = listOf("Rp 0 - 50k", "Rp 50k - 100k", "Rp 100k - 200k", "Rp 200k+")

private fun decodeSampledBitmap(context: android.content.Context, uri: android.net.Uri, maxDim: Int = 1024): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }.getOrNull()
}

@Composable
fun MerchantDashboardScreen(
    venueId: String,
    onNavigateBack: () -> Unit,
    onSwitchToCustomer: () -> Unit,
    onSwitchBranch: () -> Unit = onNavigateBack,
    onLogout: () -> Unit = onNavigateBack,
    setupMode: Boolean = false,
    onSetupComplete: () -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { BoothRepository(context) }
    val merchantViewModel: MerchantDashboardViewModel = viewModel()
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    // Merchant navigation starts on the floor plan; the old Overview tab was removed.
    var bottomTab by remember { mutableIntStateOf(1) }
    var venue by remember { mutableStateOf<org.umn.booth.data.model.Venue?>(null) }
    var tables by remember { mutableStateOf<List<TableSession>>(emptyList()) }
    var orders by remember { mutableStateOf<List<ReservationTicket>>(emptyList()) }
    var menuItems by remember { mutableStateOf<List<MenuItem>>(emptyList()) }
    var scanMessage by remember { mutableStateOf<String?>(null) }
    var scannedCustomerPhotoUrl by remember { mutableStateOf<String?>(null) }
    var scannedCustomerLabel by remember { mutableStateOf<String?>(null) }
    var showMenuEditor by remember { mutableStateOf(false) }
    var editingMenu by remember { mutableStateOf<MenuItem?>(null) }
    var draftMenuImageUrl by remember { mutableStateOf<String?>(null) }
    var draftMenuImageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var draftVenueImageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showTableEditor by remember { mutableStateOf(false) }
    var showProfileEditor by remember(setupMode) { mutableStateOf(setupMode) }
    var isLoading by remember { mutableStateOf(true) }
    var isSavingTable by remember { mutableStateOf(false) }
    var isSavingMenu by remember { mutableStateOf(false) }
    var isSavingProfile by remember { mutableStateOf(false) }
    var menuEditorError by remember { mutableStateOf<String?>(null) }
    var profileEditorError by remember { mutableStateOf<String?>(null) }
    var pricingModeExpanded by remember { mutableStateOf(false) }
    var pricingMode by remember { mutableStateOf("PER_HOUR") }

    val venueImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) { decodeSampledBitmap(context, uri) }
                if (bitmap != null) {
                    draftVenueImageBitmap = bitmap
                } else {
                    profileEditorError = "That image could not be opened. Choose another photo."
                }
            }
        }
    }
    val menuImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) { decodeSampledBitmap(context, uri) }
                if (bitmap != null) {
                    draftMenuImageBitmap = bitmap
                } else {
                    menuEditorError = "That image could not be opened. Choose another photo."
                }
            }
        }
    }

    fun refreshData() {
        scope.launch {
            repository.getVenues()
            val currentVenue = repository.getVenueById(venueId)
            val venueTables = repository.getTableSessionsForVenue(venueId)
            val venueOrders = currentVenue?.let { repository.getReservationsForVenue(it.name) } ?: emptyList()
            val venueMenu = repository.getMenuItemsForVenue(venueId)
            venue = currentVenue
            tables = venueTables
            orders = venueOrders
            menuItems = venueMenu
            isLoading = false
        }
    }

    fun scanReservationQr() {
        scanMessage = null
        scannedCustomerLabel = null
        scannedCustomerPhotoUrl = null
        val started = runCatching {
            val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).build()
            GmsBarcodeScanning.getClient(context, options).startScan()
        }.getOrNull()
        if (started == null) {
            scanMessage = "Scanner unavailable: could not start the scanner"
            return
        }
        started
            .addOnSuccessListener { result ->
                scope.launch {
                    val ticketCode = result.rawValue.orEmpty()
                    merchantViewModel.checkIn(ticketCode, venueId) { ok, ticket, photoUrl ->
                    if (ok) {
                        scannedCustomerLabel = ticket?.userId?.let { "Customer ${it.take(8)}" } ?: "Customer checked in"
                        scannedCustomerPhotoUrl = photoUrl
                        scanMessage = "Checked in $ticketCode"
                    } else {
                        scannedCustomerLabel = null
                        scannedCustomerPhotoUrl = null
                        scanMessage = "Ticket not found or could not be checked in"
                    }
                    }
                }
            }
            .addOnCanceledListener { scanMessage = "Scan cancelled" }
            .addOnFailureListener { scanMessage = "Scanner unavailable: ${it.message ?: "try again"}" }
    }

    LaunchedEffect(venueId) {
        refreshData()
    }

    BackHandler(enabled = showProfileEditor && venue != null && !showTableEditor && !showMenuEditor) {
        if (!isSavingProfile) {
            if (setupMode) onLogout() else showProfileEditor = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (setupMode) return@Scaffold
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 8.dp) {
                val navItems = listOf(
                    Triple("Floor Plan", Icons.Default.GridOn, 1),
                    Triple("Menu", Icons.Default.MenuBook, 2),
                    Triple("Scan", Icons.Default.QrCodeScanner, 3),
                    Triple("Reservations", Icons.Default.CalendarMonth, 4),
                    Triple("Profile", Icons.Default.Person, 5)
                )
                navItems.forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = bottomTab == index,
                        onClick = {
                            when (index) {
                                1 -> { bottomTab = 1; selectedTab = 0 }
                                2 -> { bottomTab = 2; selectedTab = 3 }
                                3 -> { if (!isLoading) scanReservationQr() }
                                4 -> { bottomTab = 4; selectedTab = 2 }
                                5 -> {
                                    if (venue != null) {
                                        draftVenueImageBitmap = null
                                        profileEditorError = null
                                        showProfileEditor = true
                                    } else {
                                        scanMessage = "Still loading venue details. Try again in a moment."
                                    }
                                }
                            }
                        },
                        icon = {
                            if (index == 3) {
                                Box(
                                    modifier = Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) { Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(21.dp)) }
                            } else Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
                        },
                        label = { Text(label, fontSize = 9.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }
        },
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = venue?.name ?: "Merchant",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = venue?.address?.takeIf { it.isNotBlank() } ?: "Add your address",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { refreshData() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Stats Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Default.TableRestaurant, contentDescription = null, tint = BoothPrimary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(if (isLoading) "…" else "${tables.count { it.circleType == "Active Circle" }} Active", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Circle Tables", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = BoothSuccess, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(if (isLoading) "…" else "${tables.count { it.circleType == "Available" }} Free", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Open Tables", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Default.Coffee, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(if (isLoading) "…" else "${orders.count { it.status.uppercase() in setOf("ACTIVE", "CHECKED_IN") }} Live", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Pre-Orders", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            item {
                scanMessage?.let { message -> Text(message, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp)) }
                scannedCustomerLabel?.let { label ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (scannedCustomerPhotoUrl.isNullOrBlank()) {
                                InitialsAvatar(initials = label.takeLast(2).uppercase(), size = 52.dp, backgroundColor = BoothPrimary)
                            } else {
                                AsyncImage(
                                    model = scannedCustomerPhotoUrl,
                                    contentDescription = "Customer profile photo",
                                    modifier = Modifier.size(52.dp).clip(CircleShape)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Checked-in customer", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (scannedCustomerPhotoUrl.isNullOrBlank()) "No profile photo uploaded" else "Profile photo loaded", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            // TAB 0: INTERACTIVE MERCHANT FLOOR PLAN MAP
            if (bottomTab != 0 && selectedTab == 0) {
                item {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Venue Floor Plan Grid",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text("${tables.size} spaces", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Floor Plan Legend
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).background(BoothSuccess, CircleShape))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Available", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).background(BoothPrimary, CircleShape))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Active Circle", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).background(Color(0xFFF59E0B), CircleShape))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Booked", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        tables.chunked(2).forEach { rowTables ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowTables.forEach { table ->
                                    val statusColor = when (table.circleType) {
                                        "Active Circle" -> BoothPrimary
                                        "Booked" -> Color(0xFFF59E0B)
                                        else -> BoothSuccess
                                    }

                                    Card(
                                        modifier = Modifier
                                            .weight(1f),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(2.dp, statusColor.copy(alpha = 0.6f))
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = table.tableNumber,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )

                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = statusColor.copy(alpha = 0.15f)
                                                ) {
                                                    Text(
                                                        text = table.circleType,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = statusColor,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = table.locationArea,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )

                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = table.title,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )

                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${table.filledSeats}/${table.capacity()} seats",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (table.filledSeats >= table.capacity()) Color.Red else MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(modifier = Modifier.width(1.dp))
                                            }
                                        }
                                    }
                                }
                                if (rowTables.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = { showTableEditor = true },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add space to floor plan", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            // TAB 2: LIVE ORDERS (from real SQLite reservations)
            if (bottomTab != 0 && selectedTab == 2) {
                val liveOrders = orders.filter { it.status.uppercase() in setOf("ACTIVE", "CHECKED_IN") }
                if (liveOrders.isEmpty() && !isLoading) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("No pre-orders yet", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Orders from customer seat bookings will appear here live.", fontSize = 12.sp, color = Color.Gray)
                            }
                        }
                    }
                }

                items(liveOrders) { order ->
                    val orderStatusColor = if (order.status.uppercase() == "CHECKED_IN") BoothSuccess else BoothPrimary
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = order.ticketCode,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "(${order.assignedSeat})",
                                        fontSize = 12.sp,
                                        color = BoothPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = order.areaName,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = order.itemsSummary,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Rp ${String.format("%,d", order.totalAmount).replace(',', '.')}",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = orderStatusColor,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = order.status.replace('_', ' '),
                                        fontSize = 10.5.sp,
                                        color = orderStatusColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (bottomTab != 0 && selectedTab == 3) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Published menu", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Button(onClick = { editingMenu = null; draftMenuImageUrl = null; draftMenuImageBitmap = null; menuEditorError = null; showMenuEditor = true }, modifier = Modifier.height(36.dp)) { Icon(Icons.Default.Add, null, Modifier.size(15.dp)); Text("Add item") }
                    }
                }
                val groupedMenu = menuItems.groupBy { it.category.ifBlank { "Other" } }
                groupedMenu.toSortedMap().forEach { (categoryName, categoryItems) ->
                    item { Text(categoryName, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp)) }
                    items(categoryItems) { menuItem ->
                        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (!menuItem.imageUrl.isNullOrBlank()) {
                                    AsyncImage(model = menuItem.imageUrl, contentDescription = menuItem.name, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)))
                                } else {
                                    Box(modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(menuItem.name, fontWeight = FontWeight.Bold)
                                    Text("Rp ${String.format("%,d", menuItem.price).replace(',', '.')}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(menuItem.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                                Row {
                                    IconButton(onClick = { editingMenu = menuItem; draftMenuImageUrl = menuItem.imageUrl; draftMenuImageBitmap = null; showMenuEditor = true }) { Icon(Icons.Default.Edit, "Edit") }
                                    IconButton(onClick = { scope.launch { repository.removeMenuItem(menuItem); refreshData() } }) { Icon(Icons.Default.DeleteOutline, "Archive") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTableEditor) {
        var tableName by remember(showTableEditor) { mutableStateOf("") }
        var location by remember(showTableEditor) { mutableStateOf("") }
        var capacity by remember(showTableEditor) { mutableStateOf("") }
        var courtPrice by remember(showTableEditor) { mutableStateOf("") }
        var availabilityStart by remember(showTableEditor) { mutableStateOf("") }
        var availabilityEnd by remember(showTableEditor) { mutableStateOf("") }
        var tableEditorError by remember(showTableEditor) { mutableStateOf<String?>(null) }
        val isSportVenue = venue?.category?.let(::isSportCategory) == true
        AlertDialog(
            onDismissRequest = { if (!isSavingTable) showTableEditor = false },
            title = { Text("Add floor-plan space") },
            text = {
                Column(modifier = Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(tableName, { tableName = it; tableEditorError = null }, label = { Text(if (isSportVenue) "Court name or number" else "Table name or number") }, singleLine = true)
                    OutlinedTextField(location, { location = it; tableEditorError = null }, label = { Text("Area / location") }, placeholder = { Text("e.g. Main floor") }, singleLine = true)
                    OutlinedTextField(capacity, { capacity = it.filter(Char::isDigit) }, label = { Text("Capacity") }, placeholder = { Text("e.g. 4") }, singleLine = true)
                    if (isSportVenue) {
                        Box {
                            OutlinedButton(onClick = { pricingModeExpanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (pricingMode == "PER_PERSON") "Price per person" else "Price per hour")
                                    Text("▾", fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            DropdownMenu(expanded = pricingModeExpanded, onDismissRequest = { pricingModeExpanded = false }) {
                                DropdownMenuItem(text = { Text("Price per hour") }, onClick = { pricingMode = "PER_HOUR"; pricingModeExpanded = false })
                                DropdownMenuItem(text = { Text("Price per person") }, onClick = { pricingMode = "PER_PERSON"; pricingModeExpanded = false })
                            }
                        }
                        OutlinedTextField(courtPrice, { courtPrice = it.filter(Char::isDigit) }, label = { Text("${if (pricingMode == "PER_PERSON") "Price per person" else "Court price per hour"} (IDR)") }, singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(availabilityStart, { availabilityStart = it.filter { c -> c.isDigit() || c == ':' }.take(5) }, label = { Text("Start time") }, placeholder = { Text("13:00") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(availabilityEnd, { availabilityEnd = it.filter { c -> c.isDigit() || c == ':' }.take(5) }, label = { Text("End time") }, placeholder = { Text("14:00") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                    tableEditorError?.let { error ->
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (isSavingTable) return@Button
                    val resolvedTableName = tableName.trim().ifBlank { "${if (isSportVenue) "Court" else "Table"} ${tables.size + 1}" }
                    val resolvedLocation = location.trim().ifBlank { "Main floor" }
                    val duplicateExists = tables.any {
                        it.tableNumber.trim().equals(resolvedTableName, ignoreCase = true) &&
                            it.locationArea.trim().equals(resolvedLocation, ignoreCase = true)
                    }
                    if (duplicateExists) {
                        tableEditorError = "This ${if (isSportVenue) "court" else "table"} already exists in $resolvedLocation. Use a different number or area."
                        return@Button
                    }
                    isSavingTable = true
                    val newSession = TableSession(
                        id = "tbl-${venueId.take(5)}-${UUID.randomUUID().toString().take(8)}",
                        venueId = venueId,
                        tableNumber = resolvedTableName,
                        locationArea = resolvedLocation,
                        title = if (isSportVenue) "Court" else "Table",
                        circleType = "Available",
                        hostName = "",
                        hostRole = "Waiting for first booker",
                        hostInitials = "",
                        totalSeats = capacity.toIntOrNull()?.coerceIn(1, 100) ?: 4,
                        filledSeats = 0,
                        tags = listOf("Published"),
                        members = emptyList(),
                        isSport = isSportVenue,
                        courtPrice = courtPrice.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                        pricingMode = pricingMode,
                        availabilityStart = availabilityStart,
                        availabilityEnd = availabilityEnd
                    )
                    scope.launch {
                        val synced = repository.addTableSession(newSession)
                        scanMessage = when {
                            synced -> "Space published for customers"
                            !repository.isOnline() -> "Space saved offline; it will appear to customers after Supabase sync"
                            else -> "Could not add this space. Check that the table/court number and area are unique."
                        }
                        tableEditorError = if (!synced && repository.isOnline()) scanMessage else null
                        isSavingTable = false
                        if (synced) showTableEditor = false
                        refreshData()
                    }
                }) { Text("Add space") }
            },
            dismissButton = { OutlinedButton(onClick = { showTableEditor = false }, enabled = !isSavingTable) { Text("Cancel") } }
        )
    }

    if (showMenuEditor) {
        var name by remember(showMenuEditor, editingMenu) { mutableStateOf(editingMenu?.name.orEmpty()) }
        var category by remember(showMenuEditor, editingMenu) { mutableStateOf(editingMenu?.category.orEmpty()) }
        var categoryMenuExpanded by remember(showMenuEditor, editingMenu) { mutableStateOf(false) }
        var description by remember(showMenuEditor, editingMenu) { mutableStateOf(editingMenu?.description.orEmpty()) }
        var price by remember(showMenuEditor, editingMenu) { mutableStateOf(editingMenu?.price?.toString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { if (!isSavingMenu) showMenuEditor = false },
            title = { Text(if (editingMenu == null) "Add menu item" else "Edit menu item") },
            text = {
                Column(modifier = Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") })
                    Box {
                        OutlinedButton(
                            onClick = { categoryMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(category.ifBlank { "Select menu category" }, color = if (category.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                                Text("▾", fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        DropdownMenu(expanded = categoryMenuExpanded, onDismissRequest = { categoryMenuExpanded = false }) {
                            MENU_CATEGORIES.forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = { category = option; categoryMenuExpanded = false })
                            }
                        }
                    }
                    OutlinedTextField(description, { description = it }, label = { Text("Description") })
                    OutlinedTextField(price, { price = it.filter(Char::isDigit) }, label = { Text("Price (IDR)") })
                    if (draftMenuImageBitmap != null) {
                        Image(
                            bitmap = draftMenuImageBitmap!!.asImageBitmap(),
                            contentDescription = "Menu item preview",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(12.dp))
                        )
                    } else if (!draftMenuImageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = draftMenuImageUrl,
                            contentDescription = "Menu item preview",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(12.dp))
                        )
                    }
                    OutlinedButton(onClick = { menuImagePicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (draftMenuImageUrl == null && draftMenuImageBitmap == null) "Upload item photo" else "Replace item photo")
                    }
                    menuEditorError?.let { Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (isSavingMenu) return@Button
                    isSavingMenu = true
                    val bitmap = draftMenuImageBitmap
                    val editing = editingMenu
                    scope.launch {
                        try {
                            val imageUrl = if (bitmap != null) {
                                org.umn.booth.data.network.SupabaseClient.uploadBusinessImage(
                                    "menu-images", "$venueId/menu-${editing?.id ?: UUID.randomUUID()}", bitmap
                                ) ?: run {
                                    menuEditorError = "Menu image upload failed. Check your connection and try again."
                                    return@launch
                                }
                            } else draftMenuImageUrl
                            val item = MenuItem(editing?.id ?: "menu-${UUID.randomUUID()}", name.trim(), category.trim(), description.trim(), price.toIntOrNull() ?: 0, org.umn.booth.R.drawable.ic_launcher_foreground, venueId, imageUrl)
                            val saved = if (editing == null) repository.saveMenuItem(item) else repository.updateMenuItem(item)
                            if (saved) {
                                showMenuEditor = false
                                refreshData()
                            } else {
                                menuEditorError = "Menu item could not be saved. Check your connection and try again."
                            }
                        } catch (error: Exception) {
                            menuEditorError = error.message ?: "Menu item could not be saved."
                        } finally {
                            isSavingMenu = false
                        }
                    }
                }, enabled = !isSavingMenu && name.isNotBlank() && category.isNotBlank() && (price.toIntOrNull() ?: -1) >= 0) { Text("Save") }
            },
            dismissButton = { OutlinedButton(onClick = { showMenuEditor = false }, enabled = !isSavingMenu) { Text("Cancel") } }
        )
    }

    if (showProfileEditor && venue != null) {
        val current = venue!!
        var name by remember(showProfileEditor, current.id) { mutableStateOf(current.name) }
        var category by remember(showProfileEditor, current.id) { mutableStateOf(current.category) }
        var categoryMenuExpanded by remember(showProfileEditor, current.id) { mutableStateOf(false) }
        var address by remember(showProfileEditor, current.id) { mutableStateOf(current.address) }
        val parsedHours = remember(showProfileEditor, current.id) { parseOperatingHours(current.operatingHours) }
        var openingHour by remember(showProfileEditor, current.id) { mutableStateOf(parsedHours.first) }
        var closingHour by remember(showProfileEditor, current.id) { mutableStateOf(parsedHours.second) }
        var priceRange by remember(showProfileEditor, current.id) { mutableStateOf(current.priceRange) }
        var priceMenuExpanded by remember(showProfileEditor, current.id) { mutableStateOf(false) }
        var latitude by remember(showProfileEditor, current.id) { mutableStateOf(current.latitude.toString()) }
        var longitude by remember(showProfileEditor, current.id) { mutableStateOf(current.longitude.toString()) }
        var isFindingLocation by remember(showProfileEditor, current.id) { mutableStateOf(false) }
        var locationMessage by remember(showProfileEditor, current.id) { mutableStateOf<String?>(null) }
        var suggestions by remember(showProfileEditor, current.id) { mutableStateOf<List<PhotonPlace>>(emptyList()) }
        var searchJob by remember(showProfileEditor, current.id) { mutableStateOf<Job?>(null) }
        var reverseJob by remember(showProfileEditor, current.id) { mutableStateOf<Job?>(null) }
        val mapLat = latitude.toDoubleOrNull()
        val mapLng = longitude.toDoubleOrNull()
        val hasValidCoordinates = LocationHelper.isValidCoordinatePair(mapLat, mapLng)
        val normalizedOpening = normalizeTime(openingHour)
        val normalizedClosing = normalizeTime(closingHour)
        val hoursValid = normalizedOpening != null && normalizedClosing != null &&
            normalizedOpening != normalizedClosing && normalizedOpening < normalizedClosing
        Surface(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Venue profile", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Column(
                    modifier = Modifier.weight(1f).imePadding().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(name, { name = it }, label = { Text("Business name") }, singleLine = true)
                    Box {
                        OutlinedTextField(
                            value = category,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Place type") },
                            placeholder = { Text("Select place type") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(modifier = Modifier.matchParentSize().clickable { categoryMenuExpanded = true })
                        DropdownMenu(
                            expanded = categoryMenuExpanded,
                            onDismissRequest = { categoryMenuExpanded = false }
                        ) {
                            MERCHANT_PLACE_CATEGORIES.forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = { category = option; categoryMenuExpanded = false })
                            }
                        }
                    }
                    OutlinedTextField(
                        value = address,
                        onValueChange = { value ->
                            address = value
                            latitude = ""
                            longitude = ""
                            profileEditorError = null
                            suggestions = emptyList()
                            searchJob?.cancel()
                            reverseJob?.cancel()
                            val term = value.trim()
                            if (term.length >= 3) {
                                searchJob = scope.launch {
                                    delay(350)
                                    val results = PhotonGeocoder.search(term)
                                    if (address.trim() == term) suggestions = results
                                }
                            }
                        },
                        label = { Text("Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (suggestions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            suggestions.forEach { place ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            searchJob?.cancel()
                                            reverseJob?.cancel()
                                            address = place.address
                                            latitude = String.format(Locale.US, "%.6f", place.latitude)
                                            longitude = String.format(Locale.US, "%.6f", place.longitude)
                                            suggestions = emptyList()
                                            locationMessage = "Location found on OpenStreetMap"
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                        Text(
                                            text = place.label,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (place.address.isNotBlank() && place.address != place.label) {
                                            Text(
                                                text = place.address,
                                                fontSize = 10.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            searchJob?.cancel()
                            reverseJob?.cancel()
                            isFindingLocation = true
                            locationMessage = null
                            scope.launch {
                                val result = PhotonGeocoder.search(address).firstOrNull()
                                isFindingLocation = false
                                if (result != null) {
                                    latitude = String.format(Locale.US, "%.6f", result.latitude)
                                    longitude = String.format(Locale.US, "%.6f", result.longitude)
                                    suggestions = emptyList()
                                    locationMessage = "Location found on OpenStreetMap. Tap the map to fine-tune the pin."
                                } else {
                                    locationMessage = "Location not found. Check your connection, pick a suggestion, or tap the map to set the pin."
                                }
                            }
                        },
                        enabled = address.isNotBlank() && !isFindingLocation,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isFindingLocation) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text("Find location")
                    }
                    OsmMapView(
                        latitude = if (hasValidCoordinates) mapLat!! else LocationHelper.DEFAULT_UMN_LAT,
                        longitude = if (hasValidCoordinates) mapLng!! else LocationHelper.DEFAULT_UMN_LNG,
                        title = name,
                        onTap = { tapLat, tapLng ->
                            searchJob?.cancel()
                            reverseJob?.cancel()
                            suggestions = emptyList()
                            latitude = String.format(Locale.US, "%.6f", tapLat)
                            longitude = String.format(Locale.US, "%.6f", tapLng)
                            locationMessage = null
                            reverseJob = scope.launch {
                                val lookedUp = PhotonGeocoder.reverseAddress(tapLat, tapLng)
                                if (lookedUp != null) {
                                    address = lookedUp
                                    locationMessage = "Address updated from the map pin."
                                } else {
                                    locationMessage = "Address lookup failed. Check your connection, or tap Find location to retry."
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Text(
                        text = "Pick an address suggestion, or tap the map to place the pin exactly.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!hasValidCoordinates) {
                        Text(
                            text = "Find the address or tap the map so customers see an accurate distance.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    locationMessage?.let { Text(it, fontSize = 11.sp, color = if (it.startsWith("Location found")) BoothSuccess else MaterialTheme.colorScheme.error) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            openingHour,
                            { openingHour = it },
                            label = { Text("Opening Hour") },
                            placeholder = { Text("e.g. 08:00") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            closingHour,
                            { closingHour = it },
                            label = { Text("Closing Hour") },
                            placeholder = { Text("e.g. 22:00") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!hoursValid) {
                        val hoursEmpty = openingHour.isBlank() && closingHour.isBlank()
                        Text(
                            text = if (hoursEmpty) "Enter opening and closing hours, e.g. 08:00 and 22:00."
                            else "Use HH:MM format and make sure closing is after opening, e.g. 08:00 and 22:00.",
                            fontSize = 11.sp,
                            color = if (hoursEmpty) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                        )
                    }
                    Box {
                        OutlinedTextField(
                            value = priceRange,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Price range") },
                            placeholder = { Text("Select price range") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(modifier = Modifier.matchParentSize().clickable { priceMenuExpanded = true })
                        DropdownMenu(
                            expanded = priceMenuExpanded,
                            onDismissRequest = { priceMenuExpanded = false }
                        ) {
                            VENUE_PRICE_BUCKETS.forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = { priceRange = option; priceMenuExpanded = false })
                            }
                        }
                    }
                    if (priceRange.isBlank() || priceRange.trim().equals("Set your price range", ignoreCase = true)) {
                        Text(
                            text = "Select a price range bucket.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (draftVenueImageBitmap != null) {
                        Image(
                            bitmap = draftVenueImageBitmap!!.asImageBitmap(),
                            contentDescription = "Venue photo preview",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp))
                        )
                    } else if (!current.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = current.imageUrl,
                            contentDescription = "Venue photo preview",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp))
                        )
                    }
                    OutlinedButton(onClick = { venueImagePicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                        Text("Upload venue photo")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { if (!isSavingProfile) { if (setupMode) onLogout() else showProfileEditor = false } },
                        enabled = !isSavingProfile,
                        modifier = Modifier.weight(1f)
                    ) { Text("Cancel") }
                    Button(onClick = {
                    if (isSavingProfile) return@Button
                    isSavingProfile = true
                    profileEditorError = null
                    val bitmap = draftVenueImageBitmap
                    scope.launch {
                        val imageUrl = if (draftVenueImageBitmap != null) {
                            org.umn.booth.data.network.SupabaseClient.uploadBusinessImage("venue-images", "$venueId/cover", draftVenueImageBitmap!!)
                        } else current.imageUrl
                        val edited = current.copy(
                            name = name.trim(), category = category.trim(), address = address.trim(),
                            operatingHours = formatOperatingHours(normalizedOpening!!, normalizedClosing!!),
                            priceRange = priceRange.trim(),
                            latitude = latitude.toDoubleOrNull() ?: current.latitude,
                            longitude = longitude.toDoubleOrNull() ?: current.longitude,
                            imageUrl = imageUrl
                        )
                        val saved = repository.updateVenueProfile(edited)
                        scanMessage = if (saved) "Venue profile saved" else "Could not save venue profile"
                        if (saved) {
                            venue = edited
                            if (setupMode) onSetupComplete() else showProfileEditor = false
                        }
                    }
                    }, enabled = !isSavingProfile && name.isNotBlank() && category.isNotBlank() && address.isNotBlank() && hasValidCoordinates && hoursValid && priceRange.isNotBlank() && !priceRange.trim().equals("Set your price range", ignoreCase = true), modifier = Modifier.weight(1f)) { Text("Save") }
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            org.umn.booth.data.network.SupabaseClient.signOut()
                            showProfileEditor = false
                            onLogout()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Log out")
                }
            }
        }
    }
}
