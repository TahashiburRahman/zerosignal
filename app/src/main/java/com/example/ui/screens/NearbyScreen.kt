package com.example.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.bluetooth.BluetoothPermissionHelper
import com.example.data.model.AdvertisingState
import com.example.data.model.BluetoothRadioState
import com.example.data.model.DiscoveryState
import com.example.data.model.NearbyPeer
import com.example.data.model.PeerConnectionState
import com.example.data.model.RoomListItem
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HardwareStatusBanner
import com.example.ui.components.RadarSweepCanvas
import com.example.ui.components.SignalAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSignalExtras
import com.example.ui.viewmodel.ZeroSignalUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyScreen(
    uiState: ZeroSignalUiState,
    onRefresh: () -> Unit,
    onPermissionsResult: () -> Unit,
    onToggleDiscoverable: (Boolean) -> Unit,
    onStartDirectChat: (NearbyPeer) -> Unit,
    onInviteToRoom: (roomId: String, peer: NearbyPeer) -> Unit,
    onBlockPeer: (NearbyPeer) -> Unit,
    onOpenRooms: () -> Unit,
    onOpenInvites: () -> Unit,
    onOpenMeshBroadcast: () -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalSignalExtras.current
    var peerToInvite by remember { mutableStateOf<NearbyPeer?>(null) }
    var peerToBlock by remember { mutableStateOf<NearbyPeer?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { onPermissionsResult() }

    val btEnableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { onPermissionsResult() }

    val visiblePeers = remember(uiState.nearbyPeers) {
        uiState.nearbyPeers.filter { !it.isBlocked }
    }
    val status = uiState.transportStatus
    val isScanning = status.discoveryState == DiscoveryState.SCANNING
    val isAdvertising = status.advertisingState == AdvertisingState.ADVERTISING
    val discoverable = uiState.profile?.discoverable ?: true

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header + Status pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "ZeroSignal",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = status.statusDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("nearby_refresh_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.action_refresh),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Honest Dashboard Metric Strip (strictly REAL counts!)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DashboardStatCard(
                    label = "Detected",
                    value = visiblePeers.size.toString(),
                    icon = Icons.Rounded.Radar,
                    accent = if (visiblePeers.isNotEmpty()) extras.liveGreen else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = onRefresh,
                )
                DashboardStatCard(
                    label = "Rooms",
                    value = uiState.rooms.count { !it.room.isClosed }.toString(),
                    icon = Icons.Rounded.Groups,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenRooms,
                )
                DashboardStatCard(
                    label = "Pending",
                    value = uiState.pendingIncomingCount.toString(),
                    icon = Icons.Rounded.MailOutline,
                    accent = if (uiState.pendingIncomingCount > 0) extras.warningAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenInvites,
                )
            }
        }

        // Hardware / Permission Honest Banner
        item {
            HardwareStatusBanner(
                radioState = status.radioState,
                discoveryState = status.discoveryState,
                lastError = status.lastError,
                onRequestPermissions = {
                    permLauncher.launch(BluetoothPermissionHelper.requiredBluetoothPermissions())
                },
                onEnableBluetooth = {
                    try {
                        btEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    } catch (_: Exception) {
                        onRefresh()
                    }
                },
                onRetryScan = onRefresh,
            )
        }

        // Radar Card + Visibility Toggle
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = if (isScanning) 0.12f else 0.04f),
                                    MaterialTheme.colorScheme.surfaceContainer,
                                ),
                            ),
                        )
                        .padding(18.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusPill(
                                label = when {
                                    isScanning -> "BLE SCANNING"
                                    status.radioState == BluetoothRadioState.UNSUPPORTED -> "NO BLE RADIO"
                                    status.radioState == BluetoothRadioState.OFF -> "BT OFF"
                                    status.radioState == BluetoothRadioState.PERMISSION_REQUIRED -> "PERM NEEDED"
                                    else -> "IDLE"
                                },
                                accentColor = when {
                                    isScanning -> extras.liveGreen
                                    status.radioState == BluetoothRadioState.OFF -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                containerColor = when {
                                    isScanning -> extras.liveGreenContainer
                                    status.radioState == BluetoothRadioState.OFF -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                },
                                pulsing = isScanning,
                            )
                            Text(
                                text = "LINKS: ${status.connectedPeerCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        Box(contentAlignment = Alignment.Center) {
                            RadarSweepCanvas(
                                isScanning = isScanning,
                                peerCount = visiblePeers.size,
                                modifier = Modifier.size(164.dp),
                            )
                            if (uiState.profile != null) {
                                SignalAvatar(
                                    avatarId = uiState.profile.avatarId,
                                    size = 38.dp,
                                    showOnlineDot = isAdvertising,
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (discoverable) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                tint = if (discoverable) extras.liveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("My Visibility", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = when {
                                        isAdvertising -> "Advertising ZeroSignal UUID (no name leaked)"
                                        discoverable -> "Enabled (waiting for active BLE radio)"
                                        else -> "Hidden from nearby scans"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = discoverable,
                                onCheckedChange = onToggleDiscoverable,
                                modifier = Modifier.testTag("nearby_visibility_switch"),
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        // Optional screen-off connectedDevice foreground mesh service
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Hub,
                                contentDescription = null,
                                tint = if (uiState.settings.backgroundMeshService) extras.liveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Screen-Off Mesh Relay", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Relayed: ${status.relayedPacketCount} · Buffered: ${uiState.bufferedMeshPackets}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = uiState.settings.backgroundMeshService,
                                onCheckedChange = onToggleBackgroundService,
                                modifier = Modifier.testTag("nearby_bg_mesh_switch"),
                            )
                        }
                    }
                }
            }
        }

        // Bitchat / Bridgefy-inspired public local mesh broadcast quick launch
        item {
            Surface(
                onClick = onOpenMeshBroadcast,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("nearby_mesh_broadcast_card"),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Campaign,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "#nearby · #alert · #help Mesh",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${uiState.meshBroadcasts.size} public message(s) · Multi-hop relay ${if (uiState.settings.meshRelayEnabled) "ON" else "OFF"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusPill(
                        label = "OPEN",
                        accentColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    )
                }
            }
        }

        // Section title
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Nearby ZeroSignal Users",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${visiblePeers.size} live",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (visiblePeers.isEmpty()) {
            item {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(R.drawable.img_empty_radar)
                } else null
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AsyncImage(
                            model = R.drawable.img_empty_radar,
                            contentDescription = stringResource(R.string.cd_empty_radar),
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(92.dp)
                                .clip(RoundedCornerShape(24.dp)),
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.nearby_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.nearby_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(visiblePeers, key = { it.deviceId }) { peer ->
                NearbyPeerCard(
                    peer = peer,
                    onInvite = { peerToInvite = peer },
                    onChat = { onStartDirectChat(peer) },
                    onBlock = { peerToBlock = peer },
                )
            }
        }
    }

    // Invite-to-Room bottom sheet
    peerToInvite?.let { peer ->
        val invitableRooms = uiState.rooms.filter { !it.room.isClosed && (it.isAdmin || it.room.invitePolicy != "ADMIN_ONLY") }
        ModalBottomSheet(onDismissRequest = { peerToInvite = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "Invite ${peer.displayName}",
                    style = MaterialTheme.typography.headlineMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Choose a room to send a signed offline invitation directly over Bluetooth.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                if (invitableRooms.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Rounded.Groups,
                        title = "No rooms to invite into",
                        body = "Create a room on the Rooms tab first to send invitations.",
                        actionLabel = "Go to Rooms",
                        onAction = {
                            peerToInvite = null
                            onOpenRooms()
                        },
                    )
                } else {
                    invitableRooms.forEach { item: RoomListItem ->
                        Surface(
                            onClick = {
                                onInviteToRoom(item.room.roomId, peer)
                                peerToInvite = null
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SignalAvatar(item.room.avatarId, size = 42.dp, isAdmin = item.isAdmin)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.room.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${item.memberCount} member(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    // Block peer confirmation
    peerToBlock?.let { peer ->
        AlertDialog(
            onDismissRequest = { peerToBlock = null },
            title = { Text("Block ${peer.displayName}?") },
            text = { Text("ZeroSignal will ignore future BLE handshakes, invitations, and messages from device ${peer.deviceId.take(8).uppercase()}.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onBlockPeer(peer)
                        peerToBlock = null
                    },
                ) {
                    Text(stringResource(R.string.action_block), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { peerToBlock = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun DashboardStatCard(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalSignalExtras.current.subtleOutline),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(value, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NearbyPeerCard(
    peer: NearbyPeer,
    onInvite: () -> Unit,
    onChat: () -> Unit,
    onBlock: () -> Unit,
) {
    val extras = LocalSignalExtras.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nearby_peer_card_${peer.deviceId}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SignalAvatar(
                    avatarId = peer.avatarId,
                    size = 48.dp,
                    showOnlineDot = peer.connectionState == PeerConnectionState.HANDSHAKE_DONE,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(peer.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "ID ${peer.deviceId.take(8).uppercase()} · ${peer.platform} · ${peer.rssi} dBm",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.SignalCellularAlt,
                    contentDescription = "Signal ${peer.signalStrengthLevel} of 4",
                    tint = if (peer.signalStrengthLevel >= 3) extras.liveGreen else extras.warningAmber,
                    modifier = Modifier.size(20.dp),
                )
                IconButton(onClick = onBlock, modifier = Modifier.testTag("block_peer_${peer.deviceId}")) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = stringResource(R.string.action_block),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onInvite,
                    enabled = peer.acceptsInvites,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_invite))
                }
                OutlinedButton(
                    onClick = onChat,
                    enabled = peer.acceptsDirectMessages,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Message")
                }
            }
        }
    }
}
