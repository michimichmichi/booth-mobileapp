package org.umn.booth.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import android.content.ClipboardManager
import kotlinx.coroutines.launch
import org.umn.booth.data.network.SupabaseClient
import org.umn.booth.data.repository.BoothRepository
import org.umn.booth.data.model.TableSession
import org.umn.booth.data.model.capacity
import org.umn.booth.ui.components.InitialsAvatar
import org.umn.booth.ui.theme.BoothPrimary
import org.umn.booth.ui.theme.BoothSuccess

data class JoinedCommunity(
    val id: String,
    val inviteCode: String,
    val venueId: String,
    val tableSessionId: String,
    val name: String,
    val venueName: String,
    val hostName: String,
    val hostInitials: String,
    val circleType: String,
    val memberCount: Int,
    val nextSession: String
)

private data class UpcomingCommunitySession(
    val community: JoinedCommunity,
    val session: TableSession
)

@Composable
fun CommunityScreen(
    userInitials: String = "AR",
    userEmail: String = "",
    initialInviteCode: String = "",
    onExploreClick: () -> Unit,
    onReservationsClick: () -> Unit,
    onFriendsClick: () -> Unit,
    onProfileClick: () -> Unit,
    onCommunityTableClick: (String) -> Unit,
    onInviteCodeConsumed: () -> Unit = {}
) {
    var inviteCodeInput by remember { mutableStateOf(initialInviteCode) }
    var joinSuccessMessage by remember { mutableStateOf<String?>(null) }
    var joinMessageIsError by remember { mutableStateOf(false) }
    var isJoining by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val repository = remember { BoothRepository(context) }
    val scope = rememberCoroutineScope()

    val joinedCommunities = remember { mutableStateListOf<JoinedCommunity>() }
    var upcomingSessions by remember { mutableStateOf<List<UpcomingCommunitySession>>(emptyList()) }

    suspend fun redeemInviteCode(rawCode: String) {
        if (isJoining) return
        isJoining = true
        try {
            val code = rawCode.trim()
            if (code.isBlank()) {
                joinMessageIsError = true
                joinSuccessMessage = "Enter an invite code first."
                return
            }
            if (!repository.isOnline()) {
                joinMessageIsError = true
                joinSuccessMessage = "Offline"
                return
            }
            val community = repository.getCommunityByInviteCode(code)
            if (community == null) {
                joinMessageIsError = true
                joinSuccessMessage = "No table community was found for that code. Use an FR- code in Add a friend."
                return
            }
            if (repository.joinCommunity(community.id)) {
                joinedCommunities.removeAll { it.id == community.id }
                joinedCommunities.add(
                    0,
                    JoinedCommunity(
                        id = community.id,
                        inviteCode = community.inviteCode,
                        venueId = community.venueId,
                        tableSessionId = community.tableSessionId,
                        name = community.name,
                        venueName = community.venueName,
                        hostName = community.hostName,
                        hostInitials = community.hostInitials,
                        circleType = community.circleType,
                        memberCount = community.memberCount + 1,
                        nextSession = community.nextSession
                    )
                )
                joinMessageIsError = false
                joinSuccessMessage = "Joined ${community.name}."
                inviteCodeInput = ""
            } else {
                joinMessageIsError = true
                joinSuccessMessage = if (SupabaseClient.isAuthenticated()) {
                    "Couldn’t join this circle. Try again."
                } else {
                    "Please sign in to continue."
                }
            }
        } finally {
            isJoining = false
        }
    }

    LaunchedEffect(Unit) {
        repository.getJoinedCommunityIds().forEach { id ->
            repository.getCommunityById(id)?.let { community ->
                joinedCommunities.removeAll { it.id == community.id }
                joinedCommunities.add(JoinedCommunity(community.id, community.inviteCode, community.venueId, community.tableSessionId, community.name, community.venueName, community.hostName, community.hostInitials, community.circleType, community.memberCount, community.nextSession))
            }
        }
        if (initialInviteCode.isNotBlank()) {
            redeemInviteCode(initialInviteCode)
        }
        onInviteCodeConsumed()
    }

    LaunchedEffect(joinedCommunities.size) {
        upcomingSessions = joinedCommunities.mapNotNull { community ->
            repository.getTableSessionById(community.tableSessionId)?.let { session ->
                UpcomingCommunitySession(community, session)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                modifier = Modifier.height(72.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = false,
                    onClick = onExploreClick,
                    icon = { Icon(Icons.Default.Search, contentDescription = "Explore", modifier = Modifier.size(18.dp)) },
                    label = { Text("Explore", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onReservationsClick,
                    icon = { Icon(Icons.Default.DateRange, contentDescription = "Reservations", modifier = Modifier.size(18.dp)) },
                    label = { Text("Reservations", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
                NavigationBarItem(
                    selected = true,
                    onClick = { },
                    icon = { Icon(Icons.Default.Groups, contentDescription = "Community", modifier = Modifier.size(18.dp)) },
                    label = { Text("Community", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onFriendsClick,
                    icon = { Icon(Icons.Default.Person, contentDescription = "Friends", modifier = Modifier.size(18.dp)) },
                    label = { Text("Friends", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onProfileClick,
                    icon = { Icon(Icons.Default.Person, contentDescription = "Profile", modifier = Modifier.size(18.dp)) },
                    label = { Text("Profile", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Community",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 24.sp
                        )
                        Text(
                            text = "Circles you've joined and hosts you saved",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = inviteCodeInput,
                                onValueChange = { inviteCodeInput = it.uppercase() },
                                placeholder = { Text("Table code", fontSize = 12.sp, color = Color(0xFF94A3B8)) },
                                modifier = Modifier.weight(1f).height(50.dp),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                )
                            )

                            Spacer(modifier = Modifier.width(10.dp))

                            Button(
                                onClick = { scope.launch { redeemInviteCode(inviteCodeInput) } },
                                enabled = !isJoining,
                                modifier = Modifier.height(42.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text("Join", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }

                        if (joinSuccessMessage != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val messageColor = if (joinMessageIsError) MaterialTheme.colorScheme.error else BoothSuccess
                                Icon(
                                    imageVector = if (joinMessageIsError) Icons.Default.Close else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = messageColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = joinSuccessMessage!!,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = messageColor
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Joined Communities (${joinedCommunities.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Saved",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (upcomingSessions.isNotEmpty()) {
                item {
                    Text(
                        text = "Upcoming Community Sessions",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                items(upcomingSessions) { upcoming ->
                    UpcomingSessionCard(
                        upcoming = upcoming,
                        onOpenSession = {
                            val target = upcoming.community.venueId.ifBlank { upcoming.session.venueId }
                            if (target.isNotBlank()) onCommunityTableClick(target)
                        }
                    )
                }
            }

            items(joinedCommunities) { community ->
                CommunityItemCard(
                    community = community,
                    onOpenSession = {
                        val target = community.venueId.ifBlank { community.tableSessionId }
                        if (target.isNotBlank()) onCommunityTableClick(target)
                    }
                )
            }

        }
    }
}

@Composable
private fun UpcomingSessionCard(
    upcoming: UpcomingCommunitySession,
    onOpenSession: () -> Unit
) {
    val community = upcoming.community
    val session = upcoming.session
    val remaining = (session.capacity() - session.filledSeats).coerceAtLeast(0)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(community.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(community.venueName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface) {
                    Text(
                        text = if (remaining > 0) "$remaining spots left" else "Full",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (remaining > 0) BoothSuccess else MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                InitialsAvatar(initials = community.hostInitials, size = 28.dp, backgroundColor = BoothPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Host: ${community.hostName}", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("${community.nextSession} • ${session.filledSeats}/${session.capacity()} joined", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = onOpenSession,
                    enabled = remaining > 0,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp),
                    shape = RoundedCornerShape(9.dp)
                ) {
                    Text("View table", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun CommunityItemCard(
    community: JoinedCommunity,
    onOpenSession: () -> Unit
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenSession() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = community.circleType,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BoothSuccess.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(6.dp).background(BoothSuccess, CircleShape))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Joined",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = BoothSuccess
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = community.name,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = community.venueName,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (community.inviteCode.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Invite code: ${community.inviteCode}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("BOOTH table invite", community.inviteCode)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Copy", fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InitialsAvatar(initials = community.hostInitials, size = 28.dp, backgroundColor = BoothPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Host: ${community.hostName}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${community.memberCount} members in circle",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = community.nextSession,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedHostRow(
    name: String,
    role: String,
    initials: String,
    rating: String,
    avatarBg: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialsAvatar(initials = initials, size = 36.dp, backgroundColor = avatarBg)
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                }
                Text(text = role, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Text(
                text = rating,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

