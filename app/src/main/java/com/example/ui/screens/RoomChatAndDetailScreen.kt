package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.InvitationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.RoomEntity
import com.example.data.local.RoomEventEntity
import com.example.data.local.RoomMemberEntity
import com.example.data.model.NearbyPeer
import com.example.data.repository.ZeroSignalRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EncryptionBadge
import com.example.ui.components.MessageStatusIcon
import com.example.ui.components.SignalAvatar
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatTime
import com.example.ui.theme.LocalSignalExtras

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomChatScreen(
    room: RoomEntity?,
    members: List<RoomMemberEntity>,
    messages: List<MessageEntity>,
    localDeviceId: String,
    onBack: () -> Unit,
    onOpenDetails: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRetryMessage: (String) -> Unit,
    onMarkRead: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    LaunchedEffect(room?.roomId, messages.size) { onMarkRead() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (room != null) {
                            SignalAvatar(
                                avatarId = room.avatarId,
                                size = 38.dp,
                                isAdmin = room.adminDeviceId == localDeviceId,
                            )
                        }
                        Column {
                            Text(
                                text = room?.name ?: "Room",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                            )
                            Text(
                                text = if (room?.isClosed == true) "Closed room"
                                else "${members.size} member(s) · Offline encrypted",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("room_chat_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = onOpenDetails, modifier = Modifier.testTag("room_info_button")) {
                        Icon(Icons.Rounded.Info, contentDescription = "Room info and administration")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                EncryptionBadge("AES-256-GCM · Signed ECDSA Envelopes")
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (messages.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.VerifiedUser,
                            title = "Encrypted room ready",
                            body = "Invite nearby ZeroSignal users via Room Info. Messages are only marked Delivered after receiving a real cryptographic ACK from recipient devices.",
                            actionLabel = "Room Info & Invite",
                            onAction = onOpenDetails,
                        )
                    }
                } else {
                    items(messages, key = { it.messageId }) { msg ->
                        ChatBubbleItem(
                            message = msg,
                            isMine = msg.senderDeviceId == localDeviceId,
                            showSender = msg.senderDeviceId != localDeviceId,
                            onRetry = { onRetryMessage(msg.messageId) },
                        )
                    }
                }
            }

            if (room?.isClosed != true) {
                ChatComposerBar(
                    draft = draft,
                    onDraftChange = { draft = it },
                    onSend = {
                        val toSend = draft
                        draft = ""
                        onSendMessage(toSend)
                    },
                    placeholder = "Encrypted room message...",
                    testTagPrefix = "room",
                )
            } else {
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "This room has been closed by its Administrator.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ChatBubbleItem(
    message: MessageEntity,
    isMine: Boolean,
    showSender: Boolean,
    onRetry: () -> Unit,
) {
    val extras = LocalSignalExtras.current
    val bubbleColor = if (isMine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val textColor = if (isMine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
    ) {
        if (showSender) {
            Text(
                text = message.senderUsername,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp,
            ),
            color = bubbleColor,
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(text = message.content, style = MaterialTheme.typography.bodyMedium, color = textColor)
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(
                        text = formatTime(message.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.72f),
                    )
                    if (isMine) {
                        MessageStatusIcon(message.status)
                    }
                }
            }
        }
        if (isMine && message.status == ZeroSignalRepository.MSG_FAILED) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                Text(
                    text = message.failureReason ?: "Delivery failed",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.widthIn(max = 220.dp),
                )
                TextButton(
                    onClick = onRetry,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Retry", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun ChatComposerBar(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    placeholder: String,
    testTagPrefix: String,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                placeholder = { Text(placeholder) },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_message_input"),
            )
            Surface(
                onClick = { if (draft.isNotBlank()) onSend() },
                shape = CircleShape,
                color = if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTagPrefix}_send_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.action_send),
                        tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomDetailScreen(
    room: RoomEntity?,
    members: List<RoomMemberEntity>,
    events: List<RoomEventEntity>,
    invitations: List<InvitationEntity>,
    nearbyPeers: List<NearbyPeer>,
    localDeviceId: String,
    onBack: () -> Unit,
    onInvitePeer: (NearbyPeer) -> Unit,
    onCancelInvitation: (String) -> Unit,
    onUpdateRoom: (name: String, desc: String, isPublic: Boolean) -> Unit,
    onRemoveMember: (String) -> Unit,
    onTransferAdmin: (String) -> Unit,
    onLeaveRoom: () -> Unit,
    onCloseRoom: () -> Unit,
) {
    val isAdmin = room?.adminDeviceId == localDeviceId
    var tab by remember { mutableIntStateOf(0) }
    var showInviteSheet by remember { mutableStateOf(false) }
    var showCloseDialog by remember { mutableStateOf(false) }
    var editName by remember(room?.roomId, room?.name) { mutableStateOf(room?.name.orEmpty()) }
    var editDesc by remember(room?.roomId, room?.description) { mutableStateOf(room?.description.orEmpty()) }
    var editPublic by remember(room?.roomId, room?.isPublicDiscoverable) { mutableStateOf(room?.isPublicDiscoverable ?: false) }

    val extras = LocalSignalExtras.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Room Details") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("room_detail_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Info") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Members (${members.size})") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(if (isAdmin) "Admin" else "History") })
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (tab) {
                    0 -> {
                        if (room != null) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        SignalAvatar(room.avatarId, size = 72.dp, isAdmin = isAdmin)
                                        Spacer(Modifier.height(12.dp))
                                        Text(room.name, style = MaterialTheme.typography.headlineMedium)
                                        if (room.description.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                room.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        EncryptionBadge("AES-256-GCM Room Key")
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = "ID: ${room.roomId.take(18)} · ${if (room.isPublicDiscoverable) "Publicly Discoverable" else "Private"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            item {
                                if (!room.isClosed) {
                                    OutlinedButton(
                                        onClick = { showInviteSheet = true },
                                        enabled = isAdmin || room.invitePolicy != "ADMIN_ONLY",
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Icon(Icons.Rounded.GroupAdd, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Add Nearby Members")
                                    }
                                }
                            }
                            if (!isAdmin) {
                                item {
                                    OutlinedButton(
                                        onClick = onLeaveRoom,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.action_leave))
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        if (room != null && !room.isClosed && (isAdmin || room.invitePolicy != "ADMIN_ONLY")) {
                            item {
                                Button(
                                    onClick = { showInviteSheet = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.Rounded.GroupAdd, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Invite Nearby Peers")
                                }
                            }
                        }

                        items(members, key = { it.deviceId }) { member ->
                            val memberIsAdmin = member.role == ZeroSignalRepository.ROLE_ADMIN
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SignalAvatar(member.avatarId, size = 42.dp, isAdmin = memberIsAdmin)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (member.deviceId == localDeviceId) "${member.username} (You)" else member.username,
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Text(
                                            text = "${member.role} · ID ${member.deviceId.take(8).uppercase()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (memberIsAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (isAdmin && member.deviceId != localDeviceId) {
                                        IconButton(onClick = { onTransferAdmin(member.deviceId) }) {
                                            Icon(Icons.Rounded.SwapHoriz, contentDescription = "Transfer admin role", tint = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(onClick = { onRemoveMember(member.deviceId) }) {
                                            Icon(Icons.Rounded.PersonRemove, contentDescription = "Remove member", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }

                        val pendingInvites = invitations.filter { it.status == ZeroSignalRepository.STATUS_PENDING }
                        if (pendingInvites.isNotEmpty()) {
                            item {
                                Text("Pending Invitations", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                            }
                            items(pendingInvites, key = { it.invitationId }) { inv ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(inv.inviteeUsername, style = MaterialTheme.typography.titleSmall)
                                            Text("Pending acceptance", style = MaterialTheme.typography.labelSmall, color = extras.warningAmber)
                                        }
                                        if (isAdmin) {
                                            IconButton(onClick = { onCancelInvitation(inv.invitationId) }) {
                                                Icon(Icons.Rounded.Cancel, contentDescription = "Cancel invitation", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (isAdmin && room != null && !room.isClosed) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Text("Administrator Controls", style = MaterialTheme.typography.titleSmall)
                                        }
                                        OutlinedTextField(
                                            value = editName,
                                            onValueChange = { editName = it },
                                            label = { Text("Room Name") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        OutlinedTextField(
                                            value = editDesc,
                                            onValueChange = { editDesc = it },
                                            label = { Text("Description") },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("Publicly discoverable", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                            Switch(checked = editPublic, onCheckedChange = { editPublic = it })
                                        }
                                        Button(
                                            onClick = { onUpdateRoom(editName, editDesc, editPublic) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Text("Save Signed Update")
                                        }
                                        OutlinedButton(
                                            onClick = { showCloseDialog = true },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Close Room")
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text("Signed Event Audit Log", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        items(events, key = { it.eventId }) { event ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Column(modifier = Modifier.padding(12.dp).fillMaxWidth()) {
                                    Text(event.summary, style = MaterialTheme.typography.bodySmall)
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "${event.eventType} · ${formatDateTime(event.timestamp)} · Sig ${if (event.signatureVerified) "Verified" else "Unverified"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (event.signatureVerified) extras.liveGreen else MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInviteSheet) {
        val eligible = nearbyPeers.filter { p -> !p.isBlocked && members.none { it.deviceId == p.deviceId } }
        ModalBottomSheet(onDismissRequest = { showInviteSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text("Add Nearby Members", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Select a real discovered ZeroSignal device nearby to send a signed invitation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                if (eligible.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Rounded.GroupAdd,
                        title = "No eligible nearby users",
                        body = "Ensure nearby devices have ZeroSignal open with Bluetooth discovery turned on.",
                    )
                } else {
                    eligible.forEach { peer ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                SignalAvatar(peer.avatarId, size = 40.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text("ID ${peer.deviceId.take(8).uppercase()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FilledTonalButton(onClick = { onInvitePeer(peer) }) {
                                    Text(stringResource(R.string.action_invite))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showCloseDialog) {
        AlertDialog(
            onDismissRequest = { showCloseDialog = false },
            title = { Text("Close room?") },
            text = { Text("Members will receive a signed close event when reachable and no new messages can be sent.") },
            confirmButton = {
                TextButton(onClick = {
                    showCloseDialog = false
                    onCloseRoom()
                }) {
                    Text("Close Room", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloseDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
