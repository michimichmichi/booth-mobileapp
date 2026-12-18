package org.umn.booth.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import org.umn.booth.data.model.isGameCategory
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
    onInviteFriends: (String) -> Unit = {},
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
    fun capacityFor(session: TableSession): Int =
        if (session.isSport && session.playerLimit > 0) session.playerLimit else session.totalSeats
    val selectedSeatNumber = uiState.selectedSeatNumber
    val isCurrentUserHost = currentSession.hostUserId == SupabaseClient.currentUserId()

    var selectedZone by remember { mutableStateOf("All Zones") }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var activityDescription by remember { mutableStateOf("") }
    var sportPlayerLimit by remember { mutableStateOf("") }
    val isSportSession = currentSession.isSport || currentVenue.category.contains("sport", ignoreCase = true) || currentVenue.category.contains("padel", ignoreCase = true)
    val isGameSession = isGameCategory(currentVenue.category)
    val isHourlySession = isSportSession || isGameSession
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
                        Button(
                            onClick = { onInviteFriends(currentSession.id) },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            Text("Invite friends to this table")
                        }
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
                            Text(
                                text = "Estimated total: Rp ${String.format("%,d", subtotal).replace(',', '.')}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (isHourlySession && currentSession.courtPrice > 0) {
                                val players = (currentSession.filledSeats + 1).coerceAtLeast(1)
                                val displayedPrice = if (currentSession.pricingMode == "PER_PERSON") {
                                    currentSession.courtPrice
                                } else {
                                    (currentSession.courtPrice + players - 1) / players
                                }
                                Text(
                                    text = if (currentSession.pricingMode == "PER_PERSON") {
                                        "${if (isSportSession) "Court" else "Game place"} price: Rp ${String.format("%,d", displayedPrice).replace(',', '.')} / person"
                                    } else {
                                        "${if (isSportSession) "Court" else "Game place"} share: Rp ${String.format("%,d", displayedPrice).replace(',', '.')} / person"
                                    },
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
                            enabled = !uiState.isSubmitting && !isCurrentUserHost,
                            modifier = Modifier.height(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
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
                                    fontSize = 12.sp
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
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

                Spacer(modifier = Modifier.height(14.dp))

                val filteredSessions = if (selectedZone == "All Zones") {
                    allSessions
                } else {
                    allSessions.filter { it.locationArea.contains(selectedZone, ignoreCase = true) }.ifEmpty { allSessions }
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
                                        if (isHourlySession) {
                                            val slot = listOf(session.availabilityStart, session.availabilityEnd).filter { it.isNotBlank() }.joinToString(" - ")
                                            if (slot.isNotBlank()) Text(slot, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.primary)
                                            if (session.courtPrice > 0) Text(
                                                text = "Rp ${String.format("%,d", session.courtPrice).replace(',', '.')} ${if (session.pricingMode == "PER_PERSON") "per person" else "per hour"}",
                                                fontSize = 10.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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

                Spacer(modifier = Modifier.height(24.dp))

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

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isSportSession) 190.dp else 176.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isSportSession) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    else MaterialTheme.colorScheme.background
                                )
                        ) {
                            val seatCount = capacityFor(currentSession)
                            @Composable
                            fun SeatBubble(seatNum: Int, size: androidx.compose.ui.unit.Dp = 34.dp) {
                                val member = currentSession.members.getOrNull(seatNum - 1)
                                val isOccupied = member != null
                                val isSelectedByMe = selectedSeatNumber == seatNum
                                Box(
                                    modifier = Modifier
                                        .size(size)
                                        .clip(CircleShape)
                                        .background(when {
                                            isSelectedByMe -> MaterialTheme.colorScheme.primary
                                            isOccupied -> Color(0xFF334155)
                                            else -> BoothSuccess.copy(alpha = 0.15f)
                                        })
                                        .border(
                                            if (isSelectedByMe) 2.dp else 1.dp,
                                            when {
                                                isSelectedByMe -> MaterialTheme.colorScheme.primary
                                                isOccupied -> Color.Transparent
                                                else -> BoothSuccess
                                            },
                                            CircleShape
                                        )
                                        .clickable(enabled = !uiState.isSubmitting && !isCurrentUserHost && !isOccupied) {
                                            viewModel.selectSeat(seatNum)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = when {
                                            isOccupied -> member?.initials ?: "P"
                                            isSelectedByMe -> "✓"
                                            else -> "#$seatNum"
                                        },
                                        fontSize = if (seatNum > 9) 9.sp else 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOccupied || isSelectedByMe) Color.White else BoothSuccess
                                    )
                                }
                            }

                            if (isSportSession) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .fillMaxWidth(0.92f)
                                        .height(166.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                                        .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val firstHalf = (seatCount + 1) / 2
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        (1..firstHalf).forEach { SeatBubble(it, 32.dp) }
                                    }
                                    Box(
                                        modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ((firstHalf + 1)..seatCount).forEach { SeatBubble(it, 32.dp) }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        (1..minOf(seatCount, 4)).forEach { SeatBubble(it) }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(currentSession.tableNumber, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                            Text("${currentSession.filledSeats}/$seatCount", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ((minOf(seatCount, 4) + 1)..seatCount).forEach { SeatBubble(it) }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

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
                                val member = currentSession.members.getOrNull(seatNum - 1)
                                val isOccupied = member != null
                                val isSelected = selectedSeatNumber == seatNum

                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(enabled = !isOccupied && !isCurrentUserHost) {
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
