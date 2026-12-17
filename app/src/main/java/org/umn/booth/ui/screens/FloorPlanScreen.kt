package org.umn.booth.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import org.umn.booth.data.model.TableSession
import org.umn.booth.data.model.capacity
import org.umn.booth.data.model.isSportCategory
import org.umn.booth.data.model.memberAtSeat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.umn.booth.data.network.SupabaseClient
import org.umn.booth.ui.components.InitialsAvatar
import org.umn.booth.ui.theme.BoothPrimary
import org.umn.booth.ui.theme.BoothSuccess
import org.umn.booth.viewmodel.FloorPlanViewModel

@Composable
fun FloorPlanScreen(
    venueId: String,
    userInitials: String = "AR",
    userName: String = "Guest",
    onNavigateBack: () -> Unit,
    onProceedToPreOrder: (String) -> Unit,
    viewModel: FloorPlanViewModel = viewModel()
) {
    LaunchedEffect(venueId) {
        viewModel.loadTableAndVenue(venueId)
    }

    val uiState by viewModel.uiState.collectAsState()
    BackHandler(enabled = uiState.isSubmitting) { }
    val allSessions = uiState.availableSessions
    val currentSession = uiState.session
    val currentVenue = uiState.venue
    if (uiState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (currentSession == null || currentVenue == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(uiState.errorMessage ?: "No tables are available at this venue yet.")
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = { viewModel.loadTableAndVenue(venueId) }) { Text("Retry") }
                OutlinedButton(onClick = onNavigateBack) { Text("Go back") }
            }
        }
        return
    }
    fun capacityFor(session: TableSession): Int = session.capacity()
    val selectedSeatNumber = uiState.selectedSeatNumber
    val isCurrentUserHost = currentSession.hostUserId == SupabaseClient.currentUserId()

    var selectedZone by remember { mutableStateOf("All Zones") }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var activityDescription by remember { mutableStateOf("") }
    var sportPlayerLimit by remember { mutableStateOf("") }
    val isSportSession = currentSession.isSport || isSportCategory(currentVenue.category)
    val zones = listOf("All Zones", "Glasshouse", "Indoor Lounge", "Outdoor Canopy")

    val subtotal = uiState.subtotal

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (isCurrentUserHost) {
                        OutlinedButton(
                            onClick = { viewModel.endHostedSession(onNavigateBack) },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            Text("End hosted session")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Selected: ${currentSession.tableNumber} • Seat #$selectedSeatNumber",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val playersNow = (currentSession.filledSeats + 1).coerceAtLeast(1)
                            val courtShareNow = if (isSportSession && currentSession.courtPrice > 0) {
                                (currentSession.courtPrice + playersNow - 1) / playersNow
                            } else 0
                            Text(
                                text = "Estimated total: Rp ${String.format("%,d", subtotal + courtShareNow).replace(',', '.')}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (courtShareNow > 0) {
                                Text(
                                    text = "Court share now: Rp ${String.format("%,d", courtShareNow).replace(',', '.')} / player",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            uiState.errorMessage?.let { message ->
                                Text(message, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }

                        Button(
                            onClick = {
                                val needsSportLimit = isSportSession && currentSession.playerLimit <= 0 && sportPlayerLimit.isBlank()
                                if ((currentSession.hostUserId == null && currentSession.hostName.isBlank()) || needsSportLimit) {
                                    showCategoryDialog = true
                                } else {
                                    viewModel.confirmReservation(
                                        guestName = userName.ifBlank { "Guest ($userInitials)" },
                                        guestInitials = userInitials,
                                        sportPlayerLimit = sportPlayerLimit.toIntOrNull()
                                    ) { onProceedToPreOrder(currentSession.id) }
                                }
                            },
                            enabled = !uiState.isSubmitting,
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            if (uiState.isSubmitting) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = "Book Seat & Confirm →",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            // Header Image & Navigation
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            ) {
                AsyncImage(
                    model = currentVenue.imageUrl ?: currentVenue.imageRes,
                    contentDescription = currentVenue.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        enabled = !uiState.isSubmitting,
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Black.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(BoothSuccess, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Live Floor Plan",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = currentVenue.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "📍 ${currentVenue.address}",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            Column(modifier = Modifier.padding(16.dp)) {

                // SECTION 1: INTERACTIVE FLOOR PLAN MAP (Choose Table)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Interactive Floor Plan Map",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 19.sp
                        )
                        Text(
                            text = "Tap any table below to view its live seats & circle",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${allSessions.size} Tables",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Zone Filter
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(zones) { zone ->
                        val isSelected = selectedZone == zone
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedZone = zone },
                            label = { Text(zone, fontSize = 11.5.sp, fontWeight = FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Floor Plan Tables Grid (Visual Layout)
                val filteredSessions = if (selectedZone == "All Zones") {
                    allSessions
                } else {
                    allSessions.filter { it.locationArea.contains(selectedZone, ignoreCase = true) }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    filteredSessions.chunked(2).forEach { rowTables ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowTables.forEach { session ->
                                val isSelected = session.id == currentSession.id
                                val isFull = session.filledSeats >= capacityFor(session)

                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(enabled = !uiState.isSubmitting) { viewModel.selectTable(session) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = session.tableNumber,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )

                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isFull) Color(0xFFFEE2E2) else if (isSelected) MaterialTheme.colorScheme.primary else BoothSuccess.copy(alpha = 0.15f)
                                            ) {
                                                Text(
                                                    text = if (isFull) "Full" else "${session.filledSeats}/${capacityFor(session)}",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isFull) Color(0xFFDC2626) else if (isSelected) MaterialTheme.colorScheme.onPrimary else BoothSuccess,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = session.locationArea,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = session.title,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (rowTables.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // SECTION 2: TABLE & REAL-TIME SEAT SELECTOR
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.TableRestaurant,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${currentSession.tableNumber} • ${currentSession.locationArea}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = currentSession.title,
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = currentSession.circleType,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Visual Round Table Diagram with Seats
                        val seatCount = capacityFor(currentSession)
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            val seatSize = if (seatCount > 8) 30.dp else 42.dp
                            val radiusX = (maxWidth / 2 - seatSize).coerceAtLeast(0.dp)
                            val radiusY = (maxHeight / 2 - seatSize).coerceAtLeast(0.dp)
                            val centerX = maxWidth / 2 - seatSize / 2
                            val centerY = maxHeight / 2 - seatSize / 2

                            // Center Table
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(90.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = currentSession.tableNumber,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${currentSession.filledSeats}/${capacityFor(currentSession)}",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            (1..seatCount).forEach { seatNum ->
                                val member = currentSession.memberAtSeat(seatNum)
                                val isOccupied = member != null
                                val isSelectedByMe = selectedSeatNumber == seatNum
                                val angle = (-90.0 + 360.0 * (seatNum - 1) / seatCount) * PI / 180.0
                                val x = centerX + radiusX * cos(angle).toFloat()
                                val y = centerY + radiusY * sin(angle).toFloat()

                                Box(
                                    modifier = Modifier
                                        .offset(x = x, y = y)
                                        .size(seatSize)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSelectedByMe -> MaterialTheme.colorScheme.primary
                                                isOccupied -> Color(0xFF334155)
                                                else -> BoothSuccess.copy(alpha = 0.15f)
                                            }
                                        )
                                        .border(
                                            width = if (isSelectedByMe) 2.dp else 1.dp,
                                            color = when {
                                                isSelectedByMe -> MaterialTheme.colorScheme.primary
                                                isOccupied -> Color.Transparent
                                                else -> BoothSuccess
                                            },
                                            shape = CircleShape
                                        )
                                        .clickable(enabled = !uiState.isSubmitting) {
                                            if (!isOccupied) {
                                                viewModel.selectSeat(seatNum)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isOccupied) {
                                        Text(
                                            text = member?.initials ?: "P",
                                            fontSize = if (seatCount > 8) 9.sp else 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    } else if (isSelectedByMe) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(if (seatCount > 8) 14.dp else 18.dp)
                                        )
                                    } else {
                                        Text(
                                            text = "#$seatNum",
                                            fontSize = if (seatCount > 8) 8.sp else 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = BoothSuccess
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Interactive Seat Picker Pills
                        Text(
                            text = "Choose Your Seat:",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            (1..capacityFor(currentSession)).toList().chunked(4).forEach { seatRow ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    seatRow.forEach { seatNum ->
                                        val member = currentSession.memberAtSeat(seatNum)
                                        val isOccupied = member != null
                                        val isSelected = selectedSeatNumber == seatNum

                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable(enabled = !isOccupied && !uiState.isSubmitting) {
                                                    viewModel.selectSeat(seatNum)
                                                },
                                            shape = RoundedCornerShape(10.dp),
                                            color = when {
                                                isSelected -> MaterialTheme.colorScheme.primary
                                                isOccupied -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                                else -> MaterialTheme.colorScheme.surface
                                            },
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(
                                                    text = "Seat #$seatNum",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else if (isOccupied) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = if (isOccupied) (member?.name?.split(" ")?.first() ?: "Taken") else if (isSelected) "You" else "Available",
                                                    fontSize = 10.sp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else if (isOccupied) MaterialTheme.colorScheme.onSurfaceVariant else BoothSuccess
                                                )
                                            }
                                        }
                                    }
                                    repeat(4 - seatRow.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

            }
        }
    }

    if (showCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("Open your table") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Describe the activity people will do at this table or court.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (isSportSession) {
                        Text("Set the maximum number of players for this court. The court price is split as people join.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = sportPlayerLimit,
                            onValueChange = { sportPlayerLimit = it.filter(Char::isDigit) },
                            label = { Text("Maximum players") },
                            placeholder = { Text("e.g. 8") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = activityDescription,
                        onValueChange = { activityDescription = it },
                        label = { Text("Activity description") },
                        placeholder = { Text("Casual badminton games, study group…") },
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showCategoryDialog = false
                    viewModel.confirmReservation(
                        guestName = userName.ifBlank { "Guest ($userInitials)" },
                        guestInitials = userInitials,
                        sportPlayerLimit = sportPlayerLimit.toIntOrNull(),
                        tableCategories = listOf(activityDescription.trim()).filter { it.isNotBlank() }
                    ) { onProceedToPreOrder(currentSession.id) }
                }) { Text("Open table") }
            },
            dismissButton = { OutlinedButton(onClick = { showCategoryDialog = false }) { Text("Cancel") } }
        )
    }
}
