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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DirectConversationEntity
import com.example.data.local.MessageEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EncryptionBadge
import com.example.ui.components.SignalAvatar
import com.example.ui.components.formatTime
import com.example.ui.theme.LocalSignalExtras

@Composable
fun ChatsScreen(
    conversations: List<DirectConversationEntity>,
    onOpenConversation: (String) -> Unit,
    onGoToNearby: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalSignalExtras.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.chats_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Direct 1:1 ECDH + AES-256-GCM conversations",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (conversations.isEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                EmptyStateCard(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    title = stringResource(R.string.chats_empty_title),
                    body = stringResource(R.string.chats_empty_body),
                    actionLabel = "Scan Nearby Peers",
                    onAction = onGoToNearby,
                )
            }
        } else {
            items(conversations, key = { it.peerDeviceId }) { conv ->
                Surface(
                    onClick = { onOpenConversation(conv.peerDeviceId) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_chat_card_${conv.peerDeviceId}"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SignalAvatar(avatarId = conv.peerAvatarId, size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(conv.peerUsername, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Icon(Icons.Rounded.Lock, contentDescription = "Encrypted", tint = extras.liveGreen, modifier = Modifier.size(13.dp))
                            }
                            Text(
                                text = conv.lastMessagePreview.ifBlank { "Tap to send encrypted message" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (conv.isBlocked) {
                                Text("BLOCKED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = formatTime(conv.lastMessageTimestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (conv.unreadCount > 0) {
                                Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                    Text(conv.unreadCount.toString(), color = MaterialTheme.colorScheme.onPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectChatScreen(
    conversation: DirectConversationEntity?,
    messages: List<MessageEntity>,
    localDeviceId: String,
    isPeerConnected: Boolean,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRetryMessage: (String) -> Unit,
    onBlockUser: () -> Unit,
    onDeleteHistory: () -> Unit,
    onMarkRead: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(conversation?.peerDeviceId, messages.size) { onMarkRead() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (conversation != null) {
                            SignalAvatar(conversation.peerAvatarId, size = 38.dp, showOnlineDot = isPeerConnected)
                        }
                        Column {
                            Text(conversation?.peerUsername ?: "Direct Chat", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (isPeerConnected) "Connected over BLE" else "Out of range · Local history",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPeerConnected) LocalSignalExtras.current.liveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("direct_chat_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Block User") },
                            leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onBlockUser()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete History") },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                confirmDelete = true
                            },
                        )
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
                EncryptionBadge("ECDH P-256 · HKDF · AES-256-GCM")
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (messages.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Lock,
                            title = "Private encrypted channel",
                            body = "Messages are encrypted end-to-end with ECDH P-256 key agreement. No central server ever touches them.",
                        )
                    }
                } else {
                    items(messages, key = { it.messageId }) { msg ->
                        ChatBubbleItem(
                            message = msg,
                            isMine = msg.senderDeviceId == localDeviceId,
                            showSender = false,
                            onRetry = { onRetryMessage(msg.messageId) },
                        )
                    }
                }
            }

            ChatComposerBar(
                draft = draft,
                onDraftChange = { draft = it },
                onSend = {
                    val toSend = draft
                    draft = ""
                    onSendMessage(toSend)
                },
                placeholder = if (isPeerConnected) "Private message..." else "Peer offline (saves for retry)...",
                testTagPrefix = "direct",
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete local conversation?") },
            text = { Text("All locally stored messages with ${conversation?.peerUsername ?: "this peer"} will be removed permanently.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDeleteHistory()
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
