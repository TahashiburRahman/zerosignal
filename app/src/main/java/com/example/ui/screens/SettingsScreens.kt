package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.protocol.AvatarCatalog
import com.example.data.local.AppSettingsEntity
import com.example.data.local.BlockedUserEntity
import com.example.data.local.UserProfileEntity
import com.example.ui.components.SignalAvatar
import com.example.ui.theme.LocalSignalExtras

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    profile: UserProfileEntity?,
    settings: AppSettingsEntity,
    blockedCount: Int,
    onUpdateProfile: (String, String) -> Unit,
    onSetThemeMode: (String) -> Unit,
    onSetNotifications: (Boolean) -> Unit,
    onSetMeshRelay: (Boolean) -> Unit,
    onOpenPrivacySecurity: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalSignalExtras.current
    var showEditProfile by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        // Profile Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SignalAvatar(profile?.avatarId ?: AvatarCatalog.userAvatars.first().id, size = 56.dp, showOnlineDot = profile?.discoverable == true)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile?.username ?: "ZeroNode", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "ID ${profile?.deviceId?.take(8)?.uppercase() ?: "LOCAL"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = if (profile?.isHardwareBacked == true) "Android Keystore · ECDSA P-256" else "Local ECDSA P-256 Key",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showEditProfile = true }, modifier = Modifier.testTag("edit_profile_button")) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit profile")
                    }
                }
            }
        }

        // Theme Selector
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Appearance", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("DARK" to "Dark", "LIGHT" to "Light", "SYSTEM" to "System").forEach { (id, label) ->
                            FilterChip(
                                selected = settings.themeMode == id,
                                onClick = { onSetThemeMode(id) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("theme_chip_$id"),
                            )
                        }
                    }
                }
            }
        }

        // Notifications Toggle
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Local Notifications", style = MaterialTheme.typography.titleSmall)
                        Text("Alerts for room invites and offline messages", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.notificationsEnabled, onCheckedChange = onSetNotifications)
                }
            }
        }

        // Mesh Relay Opt-In Toggle
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Hub, contentDescription = null, tint = if (settings.meshRelayEnabled) extras.liveGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Multi-Hop Mesh Relay", style = MaterialTheme.typography.titleSmall)
                        Text("Forward opaque encrypted & signed packets up to 5 hops", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = settings.meshRelayEnabled,
                        onCheckedChange = onSetMeshRelay,
                        modifier = Modifier.testTag("settings_mesh_relay_switch"),
                    )
                }
            }
        }

        // Navigation links
        item {
            SettingsNavRow(
                icon = Icons.Rounded.Shield,
                title = stringResource(R.string.privacy_title),
                subtitle = "Device fingerprint, policies, blocked users ($blockedCount), wipe data",
                onClick = onOpenPrivacySecurity,
                testTag = "settings_privacy_row",
            )
        }
        item {
            SettingsNavRow(
                icon = Icons.Rounded.Info,
                title = stringResource(R.string.about_title),
                subtitle = "Roadmap, real-device verification status, GitHub & website",
                onClick = onOpenAbout,
                testTag = "settings_about_row",
            )
        }
    }

    if (showEditProfile && profile != null) {
        var name by remember { mutableStateOf(profile.username) }
        var avatar by remember { mutableStateOf(profile.avatarId) }
        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            title = { Text("Edit Local Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Your cryptographic device identity and fingerprint remain unchanged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 24) name = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AvatarCatalog.userAvatars.forEach { preset ->
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (preset.id == avatar) 2.dp else 0.dp,
                                        color = if (preset.id == avatar) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .clickable { avatar = preset.id }
                                    .padding(2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                SignalAvatar(preset.id, size = 38.dp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateProfile(name, avatar)
                    showEditProfile = false
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfile = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalSignalExtras.current.subtleOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PrivacySecurityScreen(
    profile: UserProfileEntity?,
    settings: AppSettingsEntity,
    blockedUsers: List<BlockedUserEntity>,
    onBack: () -> Unit,
    onUpdatePolicies: (discoverable: Boolean, visibility: String, invitePolicy: String, contactPolicy: String) -> Unit,
    onSetMeshRelay: (Boolean) -> Unit,
    onSetBackgroundMeshService: (Boolean) -> Unit,
    onUnblock: (String) -> Unit,
    onWipeLocalData: () -> Unit,
    onEmergencyPanicWipe: () -> Unit,
) {
    val context = LocalContext.current
    val extras = LocalSignalExtras.current
    var showWipeConfirm by remember { mutableStateOf(false) }
    var showPanicConfirm by remember { mutableStateOf(false) }

    var discoverable by remember(profile?.discoverable) { mutableStateOf(profile?.discoverable ?: true) }
    var visibility by remember(profile?.visibilityMode) { mutableStateOf(profile?.visibilityMode ?: "EVERYONE") }
    var invitePolicy by remember(profile?.invitePolicy) { mutableStateOf(profile?.invitePolicy ?: "ASK_FIRST") }
    var contactPolicy by remember(profile?.contactPolicy) { mutableStateOf(profile?.contactPolicy ?: "ANYONE_NEARBY") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.privacy_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("privacy_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Cryptographic Identity Inspector
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Device Cryptographic Identity", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = profile?.fingerprint ?: "Not generated yet",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Device ID: ${profile?.deviceId ?: "-"} · Algorithm: ECDSA P-256 (SHA256withECDSA)\nTransport E2E: ECDH P-256 + HKDF-SHA256 + AES-256-GCM",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("ZeroSignal Fingerprint", profile?.fingerprint.orEmpty()))
                            },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Fingerprint")
                        }
                    }
                }
            }

            // Policies
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Nearby Discovery Visibility", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Switch(checked = discoverable, onCheckedChange = { discoverable = it })
                        }
                        Text("Who can invite me", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ASK_FIRST" to "Ask First", "ANYONE_NEARBY" to "Anyone", "BLOCK_ALL" to "Block All").forEach { (id, label) ->
                                FilterChip(selected = invitePolicy == id, onClick = { invitePolicy = id }, label = { Text(label) })
                            }
                        }
                        Text("Who can message me directly", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ANYONE_NEARBY" to "Anyone Nearby", "ROOM_MEMBERS" to "Room Members", "NONE" to "Nobody").forEach { (id, label) ->
                                FilterChip(selected = contactPolicy == id, onClick = { contactPolicy = id }, label = { Text(label) })
                            }
                        }
                        Button(
                            onClick = { onUpdatePolicies(discoverable, visibility, invitePolicy, contactPolicy) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Save Privacy Policies")
                        }
                    }
                }
            }

            // Mesh Relay & Background Controls
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Mesh Packet Relaying", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Store-and-forward signed/encrypted packets for nearby strangers (6h TTL).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.meshRelayEnabled,
                                onCheckedChange = onSetMeshRelay,
                                modifier = Modifier.testTag("privacy_mesh_relay_switch"),
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Screen-Off Mesh Service", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Runs an Android connectedDevice foreground notification to relay when locked.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.backgroundMeshService,
                                onCheckedChange = onSetBackgroundMeshService,
                                modifier = Modifier.testTag("privacy_bg_mesh_switch"),
                            )
                        }
                    }
                }
            }

            // Blocked users
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text("Blocked Users (${blockedUsers.size})", style = MaterialTheme.typography.titleSmall)
                }
            }
            if (blockedUsers.isEmpty()) {
                item {
                    Text(
                        "No blocked devices. You can block unwanted peers from Nearby or Direct Chats.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(blockedUsers, key = { it.deviceId }) { user ->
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
                                Text(user.username, style = MaterialTheme.typography.titleSmall)
                                Text("ID ${user.deviceId.take(8).uppercase()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onUnblock(user.deviceId) }) {
                                Text(stringResource(R.string.action_unblock))
                            }
                        }
                    }
                }
            }

            // Local data wipe & Emergency Panic Wipe
            item {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { showWipeConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("privacy_wipe_button"),
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Delete All Local Rooms & Chats")
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { showPanicConfirm = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("privacy_panic_wipe_button"),
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Emergency Panic Wipe")
                }
            }
        }
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Wipe local messaging data?") },
            text = { Text("This deletes all rooms, members, invitations, messages, broadcasts, mesh buffer, and blocked lists on this device. Your Android Keystore identity remains intact.") },
            confirmButton = {
                TextButton(onClick = {
                    showWipeConfirm = false
                    onWipeLocalData()
                }) { Text("Delete Data", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (showPanicConfirm) {
        AlertDialog(
            onDismissRequest = { showPanicConfirm = false },
            title = { Text("Emergency Panic Wipe?") },
            text = { Text("Immediately stops BLE advertising/scanning and the foreground mesh service, then erases all rooms, direct chats, mesh broadcasts, relay buffer, and blocked lists on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    showPanicConfirm = false
                    onEmergencyPanicWipe()
                }) { Text("Stop & Wipe Now", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showPanicConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val extras = LocalSignalExtras.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_app_icon_src)
    } else null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("about_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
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
                            model = R.drawable.img_app_icon_src,
                            contentDescription = stringResource(R.string.cd_app_logo),
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(22.dp)),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("ZeroSignal", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("v1.3.2 · Offline Mesh Edition", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.tagline), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Text("Created by ${stringResource(R.string.developer_name)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Honest Iteration Status (v1.3)", style = MaterialTheme.typography.titleSmall)
                        StatusLine(true, "Android Keystore ECDSA P-256 identity & adaptive monochrome icon")
                        StatusLine(true, "Room v2 offline DB, signed RBAC rooms & real ECDH ROOM_KEY_GRANT")
                        StatusLine(true, "BLE GATT transport with dual RPA/deviceId indexing & MTU fallback")
                        StatusLine(true, "Multi-hop mesh relay (TTL 5, store-and-forward) & #nearby/#alert/#help")
                        StatusLine(true, "Optional connectedDevice foreground mesh service & emergency wipe")
                        StatusLine(false, "Physical 2–3 phone BLE multi-hop range test pending hardware")
                        StatusLine(false, "Wi-Fi Direct large files & native Windows WinUI 3 client (Roadmap)")
                    }
                }
            }

            item {
                val ghUrl = stringResource(R.string.github_url)
                val webUrl = stringResource(R.string.website_url)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ghUrl)))
                            } catch (_: Exception) {
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("GitHub")
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)))
                            } catch (_: Exception) {
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Website")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(implemented: Boolean, text: String) {
    val extras = LocalSignalExtras.current
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            imageVector = if (implemented) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
            contentDescription = null,
            tint = if (implemented) extras.liveGreen else extras.warningAmber,
            modifier = Modifier.size(16.dp).padding(top = 2.dp),
        )
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
