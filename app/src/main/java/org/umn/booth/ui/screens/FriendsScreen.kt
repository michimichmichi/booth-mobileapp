package org.umn.booth.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.umn.booth.data.repository.BoothRepository
import org.umn.booth.data.network.SupabaseClient
import org.umn.booth.data.model.TableInvitation
import org.umn.booth.data.model.TableSession
import org.umn.booth.ui.components.InitialsAvatar
import org.umn.booth.ui.theme.BoothSuccess
import coil.compose.AsyncImage

@Composable
fun FriendsScreen(
    userInitials: String = "AR",
    userName: String = "",
    userEmail: String = "",
    onExploreClick: () -> Unit,
    onReservationsClick: () -> Unit,
    onCommunityClick: () -> Unit,
    onProfileClick: () -> Unit,
    pendingTableSessionId: String? = null,
    onTableInvitationAccepted: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { BoothRepository(context) }
    val scope = rememberCoroutineScope()
    var friendCodeInput by remember { mutableStateOf("") }
    val invitePrefs = remember { context.getSharedPreferences("booth_friend_invites", 0) }
    val invitePrefKey = userEmail.ifBlank { userInitials.ifBlank { "guest" } }
    var friendInviteCode by remember { mutableStateOf(invitePrefs.getString(invitePrefKey, null)) }
    var message by remember { mutableStateOf<String?>(null) }
    var isCreatingInvite by remember { mutableStateOf(false) }
    var isAddingFriend by remember { mutableStateOf(false) }
    var inviteFriendName by remember { mutableStateOf<String?>(null) }
    var tableInviteCode by remember { mutableStateOf("") }
    var tableInviteError by remember { mutableStateOf<String?>(null) }
    var isValidatingTableInvite by remember { mutableStateOf(false) }
    var isSendingTableInvite by remember { mutableStateOf(false) }
    var pendingInvitations by remember { mutableStateOf<List<TableInvitation>>(emptyList()) }
    var inviteTableSession by remember { mutableStateOf<TableSession?>(null) }
    var inviteTableVenueName by remember { mutableStateOf("") }
    var inviteFriendId by remember { mutableStateOf<String?>(null) }
    val friends = remember { mutableStateListOf<String>() }
    var profiles by remember { mutableStateOf<Map<String, org.umn.booth.data.model.FriendProfile>>(emptyMap()) }

    suspend fun reloadFriends() {
        friends.clear()
        friends.addAll(repository.getFriendUserIds())
        val loadedProfiles = repository.getFriendProfiles()
        profiles = loadedProfiles
        pendingInvitations = repository.getPendingTableInvitations().map { invitation ->
            val inviterProfile = loadedProfiles[invitation.inviterId]
            val profileName = inviterProfile?.name?.trim().orEmpty()
            val profileEmail = inviterProfile?.email?.substringBefore("@")?.trim().orEmpty()
            invitation.copy(hostName = profileName.ifBlank { profileEmail }.ifBlank { invitation.hostName })
        }
    }

    LaunchedEffect(Unit) {
        if (repository.isOnline()) reloadFriends()
    }
    LaunchedEffect(Unit) {
        val activity = context as? Activity
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity != null &&
            androidx.core.content.ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4202)
        }
    }
    LaunchedEffect(pendingTableSessionId) {
        inviteTableSession = pendingTableSessionId?.let { repository.getTableSessionById(it) }
        inviteTableVenueName = inviteTableSession?.let { repository.getVenueById(it.venueId)?.name }.orEmpty()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(modifier = Modifier.height(72.dp), containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 8.dp) {
                NavigationBarItem(selected = false, onClick = onExploreClick, icon = { Icon(Icons.Default.Search, "Explore", Modifier.size(18.dp)) }, label = { Text("Explore", fontSize = 9.sp) }, colors = navColors())
                NavigationBarItem(selected = false, onClick = onReservationsClick, icon = { Icon(Icons.Default.DateRange, "Reservations", Modifier.size(18.dp)) }, label = { Text("Reservations", fontSize = 9.sp) }, colors = navColors())
                NavigationBarItem(selected = false, onClick = onCommunityClick, icon = { Icon(Icons.Default.Groups, "Community", Modifier.size(18.dp)) }, label = { Text("Community", fontSize = 9.sp) }, colors = navColors())
                NavigationBarItem(selected = true, onClick = {}, icon = { Icon(Icons.Default.Person, "Friends", Modifier.size(18.dp)) }, label = { Text("Friends", fontSize = 9.sp, fontWeight = FontWeight.SemiBold) }, colors = navColors())
                NavigationBarItem(selected = false, onClick = onProfileClick, icon = { Icon(Icons.Default.Person, "Profile", Modifier.size(18.dp)) }, label = { Text("Profile", fontSize = 9.sp) }, colors = navColors())
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).imePadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text("Friends", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Connect with people you want to meet at BOOTH.", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (pendingInvitations.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Table invitations", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            pendingInvitations.forEach { invitation ->
                                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Text(
                                        "${invitation.hostName.ifBlank { "A friend" }} invited you to ${invitation.venueName} • ${invitation.tableLabel}",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    if (repository.respondToTableInvitation(invitation.id, true)) {
                                                        pendingInvitations = pendingInvitations.filterNot { it.id == invitation.id }
                                                        onTableInvitationAccepted(invitation.tableSessionId)
                                                    } else message = "Couldn’t accept the invitation."
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(38.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) {
                                            Icon(Icons.Default.Check, null, Modifier.size(15.dp)); Spacer(Modifier.width(4.dp)); Text("Accept", fontSize = 12.sp)
                                        }
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    if (repository.respondToTableInvitation(invitation.id, false)) {
                                                        pendingInvitations = pendingInvitations.filterNot { it.id == invitation.id }
                                                    } else message = "Couldn’t decline the invitation."
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(38.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface),
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) {
                                            Icon(Icons.Default.Close, null, Modifier.size(15.dp)); Spacer(Modifier.width(4.dp)); Text("Decline", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (inviteTableSession != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Invite friends to this table", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                "${inviteTableVenueName.ifBlank { "Venue" }} • ${inviteTableSession!!.tableNumber} • ${inviteTableSession!!.locationArea}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Add a friend", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Spacer(Modifier.height(9.dp))
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = friendCodeInput,
                                onValueChange = { friendCodeInput = it.uppercase() },
                                placeholder = { Text("FR-XXXXXXXX", fontSize = 12.sp) },
                                modifier = Modifier.weight(1f).height(50.dp),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    if (isAddingFriend) return@Button
                                    isAddingFriend = true
                                    scope.launch {
                                        try {
                                            val code = friendCodeInput.trim()
                                            message = when {
                                                code.isBlank() -> "Enter a friend code first."
                                                !repository.isOnline() -> "Offline"
                                                !repository.friendInviteExists(code) -> "That friend code is invalid or expired."
                                                repository.acceptFriendInvite(code, userEmail.ifBlank { userInitials }) -> {
                                                    reloadFriends(); friendCodeInput = ""; "Friend added."
                                                }
                                                else -> "Couldn’t add this friend."
                                            }
                                        } finally {
                                            isAddingFriend = false
                                        }
                                    }
                                },
                                enabled = !isAddingFriend,
                                modifier = Modifier.height(42.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Add", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        }
                        message?.let { Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp)) }
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Invite a friend", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(friendInviteCode ?: "No code created", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Button(
                                onClick = {
                                    if (isCreatingInvite) return@Button
                                    isCreatingInvite = true
                                    scope.launch {
                                        try {
                                            if (!repository.isOnline()) {
                                                message = "Offline"
                                            } else {
                                                val code = repository.createFriendInvite(userEmail.ifBlank { userInitials })
                                                if (code != null) {
                                                    friendInviteCode = code
                                                    invitePrefs.edit().putString(invitePrefKey, code).apply()
                                                    message = null
                                                } else {
                                                    message = "Couldn’t create an invite code. Try again."
                                                }
                                            }
                                        } finally {
                                            isCreatingInvite = false
                                        }
                                    }
                                },
                                enabled = friendInviteCode == null && !isCreatingInvite,
                                modifier = Modifier.height(42.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Create", fontSize = 12.sp) }
                        }
                        if (friendInviteCode != null) {
                            Spacer(Modifier.height(7.dp))
                            Button(
                                onClick = {
                                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                                        ClipData.newPlainText("BOOTH friend invite", friendInviteCode.orEmpty())
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Copy friend code")
                            }
                        }
                    }
                }
            }
            item { Text("Your friends (${friends.size})", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
            if (friends.isEmpty()) {
                item { Text("Friends you connect with will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) }
            }
            items(friends) { id ->
                val profile = profiles[id]
                val name = profile?.name?.takeIf { it.isNotBlank() } ?: profile?.email?.substringBefore("@")?.takeIf { it.isNotBlank() } ?: "Friend ${id.take(8)}"
                val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { id.take(2).uppercase() }
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            if (!profile?.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = profile?.avatarUrl,
                                    contentDescription = "$name profile photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(38.dp).clip(CircleShape)
                                )
                            } else {
                                InitialsAvatar(initials = initials, size = 38.dp, backgroundColor = BoothSuccess)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column { Text(name, fontWeight = FontWeight.Bold); Text("BOOTH friend", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        Spacer(Modifier.height(9.dp))
                        Button(
                            onClick = {
                                val table = inviteTableSession
                                if (table != null) {
                                    if (isSendingTableInvite) return@Button
                                    isSendingTableInvite = true
                                    scope.launch {
                                        try {
                                            message = if (repository.createTableInvitation(
                                                    inviteeId = id,
                                                    tableSessionId = table.id,
                                                    venueId = table.venueId,
                                                    venueName = inviteTableVenueName,
                                                    tableLabel = "${table.tableNumber} • ${table.locationArea}",
                                                    hostName = userName.ifBlank { "Your friend" },
                                                    hostInitials = userInitials
                                                )
                                            ) "Invitation sent to $name." else "Couldn’t send the invitation."
                                        } finally { isSendingTableInvite = false }
                                    }
                                } else {
                                    tableInviteCode = ""
                                    tableInviteError = null
                                    inviteFriendId = id
                                    inviteFriendName = name
                                }
                            },
                            enabled = !isSendingTableInvite,
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(11.dp)
                        ) {
                            Text(if (inviteTableSession != null) "Invite to this table" else "Invite to a table", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    inviteFriendName?.let { friendName ->
        AlertDialog(
            onDismissRequest = { inviteFriendName = null; inviteFriendId = null },
            title = { Text("Invite $friendName") },
            text = {
                Column {
                    Text("Enter the table invite code. BOOTH will send the invitation directly to $friendName.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = tableInviteCode,
                        onValueChange = { tableInviteCode = it.uppercase(); tableInviteError = null },
                        placeholder = { Text("Table code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    tableInviteError?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val code = tableInviteCode.trim()
                        if (code.isNotBlank() && !isValidatingTableInvite) {
                            isValidatingTableInvite = true
                            scope.launch {
                                try {
                                    when {
                                        !repository.isOnline() -> tableInviteError = "Offline"
                                inviteFriendId == null -> tableInviteError = "Select a friend first."
                                else -> {
                                    val community = repository.getCommunityByInviteCode(code)
                                    val table = community?.tableSessionId?.let { repository.getTableSessionById(it) }
                                    when {
                                        community == null || table == null -> tableInviteError = "Table code not found."
                                        table.hostUserId != org.umn.booth.data.network.SupabaseClient.currentUserId() -> tableInviteError = "Only the table host can send this invitation."
                                        repository.createTableInvitation(
                                            inviteeId = inviteFriendId.orEmpty(),
                                            tableSessionId = table.id,
                                            venueId = table.venueId,
                                            venueName = community.venueName,
                                            tableLabel = "${table.tableNumber} • ${table.locationArea}",
                                            hostName = userName.ifBlank { table.hostName },
                                            hostInitials = userInitials
                                        ) -> {
                                            message = "Invitation sent to $friendName. They can accept it in Friends."
                                            inviteFriendName = null
                                            inviteFriendId = null
                                        }
                                        else -> tableInviteError = SupabaseClient.lastTableInvitationError
                                            ?: "Couldn’t send the invitation."
                                    }
                                        }
                                    }
                                } finally {
                                    isValidatingTableInvite = false
                                }
                            }
                        }
                    },
                    enabled = tableInviteCode.isNotBlank() && !isValidatingTableInvite
                ) { Text(if (isValidatingTableInvite) "Sending…" else "Send invitation") }
            },
            dismissButton = {
                TextButton(onClick = { inviteFriendName = null; inviteFriendId = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unselectedTextColor = MaterialTheme.colorScheme.onSurface,
    indicatorColor = MaterialTheme.colorScheme.primaryContainer
)
