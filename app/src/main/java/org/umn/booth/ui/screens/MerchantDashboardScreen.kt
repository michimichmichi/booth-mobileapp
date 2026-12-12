package org.umn.booth.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch
import org.umn.booth.data.model.ReservationTicket
import org.umn.booth.data.model.MenuItem
import org.umn.booth.data.model.TableSession
import org.umn.booth.data.location.GoogleMapsGeocoder
import org.umn.booth.data.repository.BoothRepository
import org.umn.booth.ui.components.InitialsAvatar
import org.umn.booth.ui.theme.BoothPrimary
import org.umn.booth.ui.theme.BoothSuccess
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import java.util.UUID

@Composable
fun MerchantDashboardScreen(
    venueId: String,
    onNavigateBack: () -> Unit,
    onSwitchToCustomer: () -> Unit,
    onSwitchBranch: () -> Unit = onNavigateBack
) {
    val context = LocalContext.current
    val repository = remember { BoothRepository(context) }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var bottomTab by remember { mutableIntStateOf(0) }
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
    var showProfileEditor by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }

    val venueImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bitmap != null) {
                    draftVenueImageBitmap = bitmap
                    val uploadedUrl = org.umn.booth.data.network.SupabaseClient.uploadBusinessImage(
                        "venue-images", "$venueId/cover", bitmap
                    )
                    val current = venue
                    if (uploadedUrl != null && current != null) {
                        val edited = current.copy(imageUrl = uploadedUrl)
                        if (repository.updateVenueProfile(edited)) {
                            venue = edited
                            scanMessage = "Venue photo saved"
                        }
                    }
                }
            }
        }
    }
    val menuImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bitmap != null) {
                    draftMenuImageBitmap = bitmap
                    val uploadedUrl = org.umn.booth.data.network.SupabaseClient.uploadBusinessImage(
                        "menu-images", "$venueId/menu-${UUID.randomUUID()}", bitmap
                    )
                    if (uploadedUrl != null) draftMenuImageUrl = uploadedUrl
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
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { result ->
                scope.launch {
                    val ticketCode = result.rawValue.orEmpty()
                    val ok = repository.checkInReservation(ticketCode, venueId)
                    if (ok) {
                        val ticket = repository.getReservationByCode(ticketCode)
                        scannedCustomerLabel = ticket?.userId?.let { "Customer ${it.take(8)}" } ?: "Customer checked in"
                        scannedCustomerPhotoUrl = ticket?.userId?.let { org.umn.booth.data.network.SupabaseClient.getProfileAvatarUrl(it) }
                        scanMessage = "Checked in $ticketCode"
                    } else {
                        scannedCustomerLabel = null
                        scannedCustomerPhotoUrl = null
                        scanMessage = "Ticket not found or could not be checked in"
                    }
                    refreshData()
                }
            }
            .addOnCanceledListener { scanMessage = "Scan cancelled" }
            .addOnFailureListener { scanMessage = "Scanner unavailable: ${it.message ?: "try again"}" }
    }

    LaunchedEffect(venueId) {
        refreshData()
    }

    fun toggleTableStatus(table: TableSession) {
        val nextStatus = when (table.circleType) {
            "Available" -> "Active Circle"
            "Active Circle" -> "Booked"
            else -> "Available"
        }
        val nextTitle = when (nextStatus) {
            "Active Circle" -> "Open Social Circle"
            "Booked" -> "Reserved Table"
            else -> "Available for Walk-ins"
        }
        scope.launch {
            repository.updateTableStatus(table.id, nextStatus, nextTitle)
            refreshData()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 8.dp) {
                val navItems = listOf(
                    Triple("Overview", Icons.Default.Home, 0),
                    Triple("Floor Plan", Icons.Default.GridOn, 1),
                    Triple("Menu", Icons.Default.MenuBook, 2),
                    Triple("Reservations", Icons.Default.CalendarMonth, 3),
                    Triple("Profile", Icons.Default.Person, 4)
                )
                navItems.forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = bottomTab == index,
                        onClick = {
                            bottomTab = index
                            when (index) {
                                1 -> selectedTab = 0
                                2 -> selectedTab = 3
                                3 -> selectedTab = 2
                                4 -> { bottomTab = 0; draftVenueImageBitmap = null; showProfileEditor = true }
                            }
                        },
                        icon = { Icon(icon, contentDescription = label) },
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
                                    text = "BOOTH Merchant",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = venue?.name ?: "Partner Cafe",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${venue?.category ?: "Venue"} • ${venue?.address ?: "Live Tables"}",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(shape = RoundedCornerShape(10.dp), color = BoothSuccess.copy(alpha = 0.16f)) {
                                Text("Online • Synced", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = BoothSuccess, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { refreshData() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { draftVenueImageBitmap = null; showProfileEditor = true }, enabled = venue != null) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit venue profile", tint = MaterialTheme.colorScheme.primary)
                        }
                        OutlinedButton(
                            onClick = onSwitchBranch,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(34.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("Switch Cafe", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = onSwitchToCustomer,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.height(34.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("Customer", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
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
                            Text("${tables.count { it.circleType == "Active Circle" }} Active", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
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
                            Text("${tables.count { it.circleType == "Available" }} Free", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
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
                            Text("${orders.size} Live", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Pre-Orders", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (bottomTab == 0) {
                item {
                    Text("Quick actions", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { scanReservationQr() }, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.QrCodeScanner, null, Modifier.size(15.dp)); Spacer(Modifier.width(3.dp)); Text("Scan QR", fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = { showTableEditor = true }, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.Add, null, Modifier.size(15.dp)); Spacer(Modifier.width(3.dp)); Text("Add space", fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = { editingMenu = null; draftMenuImageUrl = null; draftMenuImageBitmap = null; showMenuEditor = true }, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.MenuBook, null, Modifier.size(15.dp)); Spacer(Modifier.width(3.dp)); Text("Menu", fontSize = 10.sp)
                        }
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent reservations", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("${orders.size} total", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (orders.isEmpty()) {
                    item { Text("Reservations scanned at this venue will appear here.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    items(orders.take(3)) { order ->
                        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shape = RoundedCornerShape(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(order.ticketCode, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("${order.areaName} · ${order.assignedSeat}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = if (order.status == "CHECKED_IN") BoothSuccess.copy(alpha = .18f) else MaterialTheme.colorScheme.primaryContainer) {
                                    Text(order.status.replace('_', ' '), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (order.status == "CHECKED_IN") BoothSuccess else BoothPrimary, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Tab Selector
            item {
                if (bottomTab != 0) {
                OutlinedButton(onClick = { scanReservationQr() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan customer QR to check in")
                }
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
            }

            // Tab Selector
            item {
                if (bottomTab != 0) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Floor Plan Map", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Tables List (${tables.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Live Orders (${orders.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                    )
                    Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Menu", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) })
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
                            Text(
                                text = "Tap table to toggle status",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                                            .weight(1f)
                                            .clickable { toggleTableStatus(table) },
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
                                                    text = "${table.filledSeats}/${table.totalSeats} seats",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (table.filledSeats >= table.totalSeats) Color.Red else MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "Tap to switch ↻",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = statusColor
                                                )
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

            // TAB 1: TABLES LIST
            if (bottomTab != 0 && selectedTab == 1) {
                items(tables) { table ->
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
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = table.tableNumber,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "• ${table.locationArea}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = table.title,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Occupancy: ${table.filledSeats}/${table.totalSeats} seats",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (table.filledSeats >= table.totalSeats) Color.Red else BoothSuccess
                                )
                            }

                            Button(
                                onClick = { toggleTableStatus(table) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = when (table.circleType) {
                                        "Active Circle" -> BoothPrimary
                                        "Booked" -> Color(0xFFF59E0B)
                                        else -> BoothSuccess
                                    }
                                ),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(
                                    text = table.circleType,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // TAB 2: LIVE ORDERS (from real SQLite reservations)
            if (bottomTab != 0 && selectedTab == 2) {
                if (orders.isEmpty()) {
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

                items(orders) { order ->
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
                                        tint = BoothSuccess,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = order.status.replace('_', ' '),
                                        fontSize = 10.5.sp,
                                        color = BoothSuccess,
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
                        Button(onClick = { editingMenu = null; draftMenuImageUrl = null; draftMenuImageBitmap = null; showMenuEditor = true }, modifier = Modifier.height(36.dp)) { Icon(Icons.Default.Add, null, Modifier.size(15.dp)); Text("Add item") }
                    }
                }
                items(menuItems) { item ->
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) { Text(item.name, fontWeight = FontWeight.Bold); Text("${item.category} · Rp ${String.format("%,d", item.price).replace(',', '.')}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(item.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Row { IconButton(onClick = { editingMenu = item; draftMenuImageUrl = item.imageUrl; draftMenuImageBitmap = null; showMenuEditor = true }) { Icon(Icons.Default.Edit, "Edit") }; IconButton(onClick = { scope.launch { repository.removeMenuItem(item); refreshData() } }) { Icon(Icons.Default.DeleteOutline, "Archive") } }
                        }
                    }
                }
            }
        }
    }

    if (showTableEditor) {
        var tableName by remember(showTableEditor) { mutableStateOf("") }
        var location by remember(showTableEditor) { mutableStateOf("Main floor") }
        var capacity by remember(showTableEditor) { mutableStateOf("4") }
        var purpose by remember(showTableEditor) { mutableStateOf("") }
        var categories by remember(showTableEditor) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTableEditor = false },
            title = { Text("Add floor-plan space") },
            text = {
                Column(modifier = Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(tableName, { tableName = it }, label = { Text("Name or number") }, singleLine = true)
                    OutlinedTextField(location, { location = it }, label = { Text("Area / location") }, singleLine = true)
                    OutlinedTextField(capacity, { capacity = it.filter(Char::isDigit) }, label = { Text("Capacity") }, singleLine = true)
                    OutlinedTextField(purpose, { purpose = it }, label = { Text("What is this space for?") }, singleLine = true)
                    OutlinedTextField(categories, { categories = it }, label = { Text("Categories for Explore (comma separated)") }, placeholder = { Text("Study, WFC, Quiet") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newSession = TableSession(
                        id = "tbl-${venueId.take(5)}-${UUID.randomUUID().toString().take(8)}",
                        venueId = venueId,
                        tableNumber = tableName.trim().ifBlank { "Table ${tables.size + 1}" },
                        locationArea = location.trim().ifBlank { "Main floor" },
                        title = purpose.trim().ifBlank { "Table" },
                        circleType = "Available",
                        hostName = "",
                        hostRole = "Waiting for first booker",
                        hostInitials = "",
                        totalSeats = capacity.toIntOrNull()?.coerceIn(1, 100) ?: 4,
                        filledSeats = 0,
                        tags = listOf("Published") + categories.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct(),
                        members = emptyList()
                    )
                    scope.launch {
                        val synced = repository.addTableSession(newSession)
                        scanMessage = if (synced) {
                            "Space published for customers"
                        } else {
                            "Space saved offline; it will appear to customers after Supabase sync"
                        }
                        showTableEditor = false
                        refreshData()
                    }
                }) { Text("Add space") }
            },
            dismissButton = { OutlinedButton(onClick = { showTableEditor = false }) { Text("Cancel") } }
        )
    }

    if (showMenuEditor) {
        var name by remember(showMenuEditor, editingMenu) { mutableStateOf(editingMenu?.name.orEmpty()) }
        var category by remember(showMenuEditor, editingMenu) { mutableStateOf(editingMenu?.category.orEmpty()) }
        var description by remember(showMenuEditor, editingMenu) { mutableStateOf(editingMenu?.description.orEmpty()) }
        var price by remember(showMenuEditor, editingMenu) { mutableStateOf(editingMenu?.price?.toString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { showMenuEditor = false },
            title = { Text(if (editingMenu == null) "Add menu item" else "Edit menu item") },
            text = {
                Column(modifier = Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") })
                    OutlinedTextField(category, { category = it }, label = { Text("Category") })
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
                }
            },
            confirmButton = {
                Button(onClick = {
                    val item = MenuItem(editingMenu?.id ?: "menu-${UUID.randomUUID()}", name.trim(), category.trim(), description.trim(), price.toIntOrNull() ?: 0, org.umn.booth.R.drawable.ic_launcher_foreground, venueId, draftMenuImageUrl)
                    scope.launch {
                        if (editingMenu == null) repository.saveMenuItem(item) else repository.updateMenuItem(item)
                        showMenuEditor = false
                        refreshData()
                    }
                }, enabled = name.isNotBlank() && (price.toIntOrNull() ?: -1) >= 0) { Text("Save") }
            },
            dismissButton = { OutlinedButton(onClick = { showMenuEditor = false }) { Text("Cancel") } }
        )
    }

    if (showProfileEditor && venue != null) {
        val current = venue!!
        var name by remember(showProfileEditor, current.id) { mutableStateOf(current.name) }
        var category by remember(showProfileEditor, current.id) { mutableStateOf(current.category) }
        var address by remember(showProfileEditor, current.id) { mutableStateOf(current.address) }
        var hours by remember(showProfileEditor, current.id) { mutableStateOf(current.operatingHours) }
        var priceRange by remember(showProfileEditor, current.id) { mutableStateOf(current.priceRange) }
        var latitude by remember(showProfileEditor, current.id) { mutableStateOf(current.latitude.toString()) }
        var longitude by remember(showProfileEditor, current.id) { mutableStateOf(current.longitude.toString()) }
        var isFindingLocation by remember(showProfileEditor, current.id) { mutableStateOf(false) }
        var locationMessage by remember(showProfileEditor, current.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showProfileEditor = false },
            title = { Text("Venue profile") },
            text = {
                Column(
                    modifier = Modifier.imePadding().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(name, { name = it }, label = { Text("Business name") }, singleLine = true)
                    OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedTextField(address, { address = it }, label = { Text("Address") }, singleLine = true)
                    OutlinedButton(
                        onClick = {
                            isFindingLocation = true
                            locationMessage = null
                            scope.launch {
                                val result = GoogleMapsGeocoder.geocode(address)
                                isFindingLocation = false
                                if (result != null) {
                                    address = result.formattedAddress
                                    latitude = result.latitude.toString()
                                    longitude = result.longitude.toString()
                                    locationMessage = "Location found on Google Maps"
                                } else {
                                    locationMessage = "Location not found. Check the address or Maps API key."
                                }
                            }
                        },
                        enabled = address.isNotBlank() && !isFindingLocation,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isFindingLocation) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text("Find location on Google Maps")
                    }
                    locationMessage?.let { Text(it, fontSize = 11.sp, color = if (it.startsWith("Location found")) BoothSuccess else MaterialTheme.colorScheme.error) }
                    OutlinedTextField(hours, { hours = it }, label = { Text("Operating hours") }, singleLine = true)
                    OutlinedTextField(priceRange, { priceRange = it }, label = { Text("Price range") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(latitude, { latitude = it }, label = { Text("Latitude") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(longitude, { longitude = it }, label = { Text("Longitude") }, singleLine = true, modifier = Modifier.weight(1f))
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
                    val mapPoint = LatLng(latitude.toDoubleOrNull() ?: current.latitude, longitude.toDoubleOrNull() ?: current.longitude)
                    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(mapPoint, 15f) }
                    LaunchedEffect(mapPoint) {
                        camera.position = CameraPosition.fromLatLngZoom(mapPoint, 15f)
                    }
                    GoogleMap(
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        cameraPositionState = camera,
                        properties = MapProperties(isBuildingEnabled = true),
                        uiSettings = MapUiSettings(zoomControlsEnabled = false, mapToolbarEnabled = false)
                    ) { Marker(state = MarkerState(position = mapPoint), title = name) }
                    Text("Enter an address and tap Find location to place the venue automatically.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val edited = current.copy(
                        name = name.trim(), category = category.trim(), address = address.trim(),
                        operatingHours = hours.trim(), priceRange = priceRange.trim(),
                        latitude = latitude.toDoubleOrNull() ?: current.latitude,
                        longitude = longitude.toDoubleOrNull() ?: current.longitude
                    )
                    scope.launch {
                        val saved = repository.updateVenueProfile(edited)
                        scanMessage = if (saved) "Venue profile saved" else "Could not save venue profile"
                        if (saved) venue = edited
                        showProfileEditor = false
                    }
                }, enabled = name.isNotBlank() && address.isNotBlank()) { Text("Save") }
            },
            dismissButton = { OutlinedButton(onClick = { showProfileEditor = false }) { Text("Cancel") } }
        )
    }
}
