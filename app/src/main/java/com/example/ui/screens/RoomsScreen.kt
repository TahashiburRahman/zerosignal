package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.protocol.AvatarCatalog
import com.example.data.model.RoomListItem
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SignalAvatar
import com.example.ui.components.formatTime
import com.example.ui.theme.LocalSignalExtras

@Composable
fun RoomsScreen(
    rooms: List<RoomListItem>,
    onOpenRoom: (String) -> Unit,
    onCreateRoom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalSignalExtras.current
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text(
                        text = stringResource(R.string.rooms_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Offline rooms with cryptographic admin control",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (rooms.isEmpty()) {
                item {
                    Spacer(Modifier.height(12.dp))
                    EmptyStateCard(
                        icon = Icons.Rounded.Groups,
                        title = stringResource(R.string.rooms_empty_title),
                        body = stringResource(R.string.rooms_empty_body),
                        actionLabel = stringResource(R.string.action_create_room),
                        onAction = onCreateRoom,
                    )
                }
            } else {
                items(rooms, key = { it.room.roomId }) { item ->
                    RoomCard(
                        item = item,
                        onClick = { onOpenRoom(item.room.roomId) },
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = onCreateRoom,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("create_room_fab"),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.action_create_room))
        }
    }
}

@Composable
private fun RoomCard(item: RoomListItem, onClick: () -> Unit) {
    val room = item.room
    val extras = LocalSignalExtras.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (room.isClosed) MaterialTheme.colorScheme.error.copy(alpha = 0.35f) else extras.subtleOutline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("room_card_${room.roomId}"),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SignalAvatar(avatarId = room.avatarId, size = 50.dp, isAdmin = item.isAdmin)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = room.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        imageVector = if (room.isPublicDiscoverable) Icons.Rounded.Public else Icons.Rounded.Lock,
                        contentDescription = if (room.isPublicDiscoverable) "Publicly discoverable" else "Private room",
                        tint = if (room.isPublicDiscoverable) extras.liveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = room.lastMessagePreview.ifBlank {
                        room.description.ifBlank { "${item.memberCount} member(s) · Encrypted offline room" }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (item.isAdmin) "ADMIN" else "MEMBER",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.isAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "· ${item.memberCount} member(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (room.isClosed) {
                        Text(
                            text = "· CLOSED",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (room.lastMessageTimestamp > 0L) {
                    Text(
                        text = formatTime(room.lastMessageTimestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (room.unreadCount > 0) {
                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                        Text(room.unreadCount.toString(), color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateRoomScreen(
    onBack: () -> Unit,
    onCreate: (name: String, description: String, avatarId: String, isPublic: Boolean, invitePolicy: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedAvatar by remember { mutableStateOf(AvatarCatalog.roomAvatars.first().id) }
    var isPublicDiscoverable by remember { mutableStateOf(false) }
    var invitePolicy by remember { mutableStateOf("ADMIN_ONLY") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Create Room") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("create_room_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                SignalAvatar(avatarId = selectedAvatar, size = 76.dp, isAdmin = true)
            }
            Spacer(Modifier.height(18.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 40) name = it },
                label = { Text("Room Name") },
                placeholder = { Text("e.g. Base Camp, Lab Squad") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_room_name_input"),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 160) description = it },
                label = { Text("Description (optional)") },
                placeholder = { Text("Purpose or meeting channel notes") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_room_desc_input"),
            )
            Spacer(Modifier.height(18.dp))

            Text("Room Emblem", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AvatarCatalog.roomAvatars.forEach { preset ->
                    val selected = preset.id == selectedAvatar
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .clickable { selectedAvatar = preset.id }
                            .padding(3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        SignalAvatar(avatarId = preset.id, size = 46.dp)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, LocalSignalExtras.current.subtleOutline),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(
                            imageVector = if (isPublicDiscoverable) Icons.Rounded.Public else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isPublicDiscoverable) "Publicly Discoverable" else "Private Room",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = if (isPublicDiscoverable)
                                    "Nearby ZeroSignal peers can see the room exists after handshake."
                                else
                                    "Only explicitly invited users who accept can join.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = isPublicDiscoverable,
                            onCheckedChange = { isPublicDiscoverable = it },
                            modifier = Modifier.testTag("create_room_public_switch"),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Invitation Policy", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = invitePolicy == "ADMIN_ONLY",
                            onClick = { invitePolicy = "ADMIN_ONLY" },
                            label = { Text("Admin Only") },
                        )
                        FilterChip(
                            selected = invitePolicy == "MEMBERS_REQUEST",
                            onClick = { invitePolicy = "MEMBERS_REQUEST" },
                            label = { Text("Members Can Invite") },
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "You will be assigned as cryptographic Administrator with a fresh AES-256-GCM room key sealed in Android Keystore.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    onCreate(name, description, selectedAvatar, isPublicDiscoverable, invitePolicy)
                },
                enabled = name.trim().length >= 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_create_room_button"),
            ) {
                Text("Create Encrypted Room", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
