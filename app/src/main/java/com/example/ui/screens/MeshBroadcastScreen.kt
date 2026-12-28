package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.protocol.ZeroSignalProtocol
import com.example.data.local.MeshBroadcastEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SignalAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSignalExtras
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MESH_CHANNELS = listOf(
    "all" to "All",
    "nearby" to "#nearby",
    "alert" to "#alert",
    "help" to "#help",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MeshBroadcastScreen(
    broadcasts: List<MeshBroadcastEntity>,
    connectedPeerCount: Int,
    relayedPacketCount: Int,
    bufferedPacketCount: Int,
    meshRelayEnabled: Boolean,
    localDeviceId: String,
    onBack: () -> Unit,
    onSendBroadcast: (channelTag: String, text: String) -> Unit,
) {
    val extras = LocalSignalExtras.current
    var selectedFilter by remember { mutableStateOf("all") }
    var composerChannel by remember { mutableStateOf("nearby") }
    var draftText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val filtered = remember(broadcasts, selectedFilter) {
        if (selectedFilter == "all") broadcasts
        else broadcasts.filter { it.channelTag.equals(selectedFilter, ignoreCase = true) }
    }

    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty()) {
            listState.animateScrollToItem(filtered.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Nearby Mesh Broadcast", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "$connectedPeerCount linked · $relayedPacketCount relayed · $bufferedPacketCount buffered",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("mesh_broadcast_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    StatusPill(
                        label = if (meshRelayEnabled) "RELAY ON" else "RELAY OFF",
                        accentColor = if (meshRelayEnabled) extras.liveGreen else extras.warningAmber,
                        containerColor = if (meshRelayEnabled) extras.liveGreenContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        pulsing = meshRelayEnabled && connectedPeerCount > 0,
                        modifier = Modifier.padding(end = 12.dp),
                    )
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
                .imePadding(),
        ) {
            // Honest public-broadcast security banner
            Surface(
                color = extras.warningAmber.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, extras.warningAmber.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = extras.warningAmber,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.mesh_public_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Channel filter chips
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MESH_CHANNELS.forEach { (id, label) ->
                    FilterChip(
                        selected = selectedFilter == id,
                        onClick = {
                            selectedFilter = id
                            if (id != "all") composerChannel = id
                        },
                        label = { Text(label) },
                        modifier = Modifier.testTag("mesh_filter_$id"),
                    )
                }
            }

            // Broadcast feed
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Campaign,
                            title = stringResource(R.string.mesh_empty_title),
                            body = stringResource(R.string.mesh_empty_body),
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filtered, key = { it.messageId }) { item ->
                            MeshBroadcastCard(
                                item = item,
                                isSelf = item.senderDeviceId == localDeviceId,
                            )
                        }
                    }
                }
            }

            // Composer bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Channel:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        listOf("nearby", "alert", "help").forEach { tag ->
                            FilterChip(
                                selected = composerChannel == tag,
                                onClick = { composerChannel = tag },
                                label = { Text("#$tag", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("mesh_compose_tag_$tag"),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${draftText.length}/${ZeroSignalProtocol.MAX_BROADCAST_LENGTH}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = {
                                if (it.length <= ZeroSignalProtocol.MAX_BROADCAST_LENGTH) draftText = it
                            },
                            placeholder = { Text("Broadcast to #$composerChannel (up to ${ZeroSignalProtocol.DEFAULT_MESH_TTL} hops)…") },
                            maxLines = 3,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mesh_broadcast_input"),
                        )
                        FilledIconButton(
                            onClick = {
                                val text = draftText.trim()
                                if (text.isNotEmpty()) {
                                    onSendBroadcast(composerChannel, text)
                                    draftText = ""
                                }
                            },
                            enabled = draftText.trim().isNotEmpty(),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mesh_broadcast_send"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.action_send),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MeshBroadcastCard(
    item: MeshBroadcastEntity,
    isSelf: Boolean,
) {
    val extras = LocalSignalExtras.current
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val tagColor = when (item.channelTag.lowercase()) {
        "alert" -> MaterialTheme.colorScheme.error
        "help" -> extras.warningAmber
        else -> MaterialTheme.colorScheme.primary
    }
    val hopLabel = if (item.hopCount <= 0) "Direct · 0 hops" else "Relayed · ${item.hopCount} hop${if (item.hopCount == 1) "" else "s"}"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelf) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (item.channelTag == "alert") MaterialTheme.colorScheme.error.copy(alpha = 0.4f) else extras.subtleOutline,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SignalAvatar(avatarId = item.senderAvatarId, size = 34.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isSelf) "${item.senderUsername} (You)" else item.senderUsername,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (item.signatureVerified) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = "ECDSA signature verified",
                                tint = extras.liveGreen,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Text(
                        text = "${item.senderDeviceId.take(8).uppercase()} · ${timeFormatter.format(Date(item.timestamp))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .background(tagColor.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "#${item.channelTag}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tagColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Text(
                text = item.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        imageVector = if (item.hopCount <= 0) Icons.Rounded.Public else Icons.Rounded.Hub,
                        contentDescription = null,
                        tint = if (item.hopCount <= 0) extras.liveGreen else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = hopLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "TTL ${item.ttl}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Public · Signed",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.warningAmber,
                )
            }
        }
    }
}
