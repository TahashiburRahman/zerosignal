package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.Outbox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.InvitationEntity
import com.example.data.repository.ZeroSignalRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SignalAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatRelativeExpiry
import com.example.ui.theme.LocalSignalExtras

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvitationsScreen(
    invitations: List<InvitationEntity>,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit,
    onCancelOutgoing: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val incoming = remember(invitations) { invitations.filter { it.direction == "INCOMING" } }
    val outgoing = remember(invitations) { invitations.filter { it.direction == "OUTGOING" } }
    val pendingIncomingCount = remember(incoming) { incoming.count { it.status == ZeroSignalRepository.STATUS_PENDING } }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
            Text(
                text = stringResource(R.string.invitations_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Explicit consent required before joining any room",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Incoming ($pendingIncomingCount)") },
                modifier = Modifier.testTag("invites_tab_incoming"),
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Sent (${outgoing.size})") },
                modifier = Modifier.testTag("invites_tab_outgoing"),
            )
        }

        val currentList = if (selectedTab == 0) incoming else outgoing
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (currentList.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = if (selectedTab == 0) Icons.Rounded.MailOutline else Icons.Rounded.Outbox,
                        title = if (selectedTab == 0) "No incoming invitations" else "No sent invitations",
                        body = stringResource(
                            if (selectedTab == 0) R.string.invitations_empty_incoming else R.string.invitations_empty_outgoing,
                        ),
                    )
                }
            } else {
                items(currentList, key = { it.invitationId }) { inv ->
                    InvitationCard(
                        invitation = inv,
                        onAccept = { onAccept(inv.invitationId) },
                        onDecline = { onDecline(inv.invitationId) },
                        onCancel = { onCancelOutgoing(inv.invitationId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun InvitationCard(
    invitation: InvitationEntity,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onCancel: () -> Unit,
) {
    val extras = LocalSignalExtras.current
    val (accent, bg) = when (invitation.status) {
        ZeroSignalRepository.STATUS_ACCEPTED -> extras.liveGreen to extras.liveGreenContainer
        ZeroSignalRepository.STATUS_PENDING -> extras.warningAmber to extras.warningAmberContainer
        ZeroSignalRepository.STATUS_DECLINED,
        ZeroSignalRepository.STATUS_CANCELLED,
        ZeroSignalRepository.STATUS_EXPIRED -> MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("invitation_card_${invitation.invitationId}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SignalAvatar(avatarId = invitation.roomAvatarId, size = 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(invitation.roomName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (invitation.direction == "INCOMING")
                            "Invited by ${invitation.inviterUsername}"
                        else
                            "Sent to ${invitation.inviteeUsername}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(label = invitation.status, accentColor = accent, containerColor = bg)
            }
            if (invitation.roomDescription.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = invitation.roomDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (invitation.status == ZeroSignalRepository.STATUS_PENDING)
                    formatRelativeExpiry(invitation.expiresAt)
                else
                    "Signed invitation ID ${invitation.invitationId.take(10)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (invitation.status == ZeroSignalRepository.STATUS_PENDING) {
                Spacer(Modifier.height(12.dp))
                if (invitation.direction == "INCOMING") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onAccept,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("invite_accept_${invitation.invitationId}"),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_accept))
                        }
                        OutlinedButton(
                            onClick = onDecline,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("invite_decline_${invitation.invitationId}"),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_decline))
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Cancel Invitation", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
