package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.core.bluetooth.BluetoothPermissionHelper
import com.example.core.protocol.AvatarCatalog
import com.example.ui.components.SignalAvatar
import com.example.ui.theme.LocalSignalExtras

@Composable
fun OnboardingScreen(
    onComplete: (username: String, avatarId: String, discoverable: Boolean, visibility: String, invitePolicy: String) -> Unit,
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var username by remember { mutableStateOf("") }
    var selectedAvatar by remember { mutableStateOf(AvatarCatalog.userAvatars.first().id) }
    var discoverable by remember { mutableStateOf(true) }
    var visibilityMode by remember { mutableStateOf("EVERYONE") }
    var invitePolicy by remember { mutableStateOf("ASK_FIRST") }
    var btGranted by remember { mutableStateOf(BluetoothPermissionHelper.hasAllBluetoothPermissions(context)) }
    var notifGranted by remember { mutableStateOf(BluetoothPermissionHelper.hasNotificationPermission(context)) }

    val btLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        btGranted = BluetoothPermissionHelper.hasAllBluetoothPermissions(context)
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        notifGranted = BluetoothPermissionHelper.hasNotificationPermission(context)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            // Top step indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (step > 0) {
                    IconButton(
                        onClick = { step-- },
                        modifier = Modifier.testTag("onboarding_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { idx ->
                        Box(
                            modifier = Modifier
                                .height(5.dp)
                                .width(if (idx == step) 28.dp else 10.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(
                                    if (idx <= step) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                ),
                        )
                    }
                }
                Spacer(Modifier.size(48.dp))
            }

            // Content
            AnimatedContent(
                targetState = step,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "onboardingStep",
            ) { currentStep ->
                when (currentStep) {
                    0 -> WelcomeStep()
                    1 -> ProfileSetupStep(
                        username = username,
                        onUsernameChange = { username = it },
                        selectedAvatar = selectedAvatar,
                        onAvatarSelected = { selectedAvatar = it },
                    )
                    else -> PermissionsVisibilityStep(
                        discoverable = discoverable,
                        onDiscoverableChange = { discoverable = it },
                        visibilityMode = visibilityMode,
                        onVisibilityChange = { visibilityMode = it },
                        invitePolicy = invitePolicy,
                        onInvitePolicyChange = { invitePolicy = it },
                        btGranted = btGranted,
                        notifGranted = notifGranted,
                        onRequestBt = {
                            btLauncher.launch(BluetoothPermissionHelper.requiredBluetoothPermissions())
                        },
                        onRequestNotif = {
                            val perms = BluetoothPermissionHelper.optionalNotificationPermission()
                            if (perms.isNotEmpty()) notifLauncher.launch(perms)
                        },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    when (step) {
                        0 -> step = 1
                        1 -> step = 2
                        else -> onComplete(
                            username.trim().ifBlank { "ZeroNode" },
                            selectedAvatar,
                            discoverable,
                            visibilityMode,
                            invitePolicy,
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_next_button"),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text = when (step) {
                        0 -> stringResource(R.string.onboarding_get_started)
                        1 -> stringResource(R.string.onboarding_continue)
                        else -> stringResource(R.string.onboarding_finish)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_onboarding_hero)
    } else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(8.dp))
        AsyncImage(
            model = R.drawable.img_onboarding_hero,
            contentDescription = stringResource(R.string.cd_onboarding_hero),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
        )
        Spacer(Modifier.height(22.dp))
        Text(
            text = stringResource(R.string.tagline),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_welcome_title),
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.onboarding_welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(22.dp))
        FeaturePillar(Icons.Rounded.CloudOff, "No Internet or SIM", "Communicate directly device-to-device with zero routers, servers, or mobile data.")
        Spacer(Modifier.height(12.dp))
        FeaturePillar(Icons.Rounded.Key, "Hardware Device Identity", "No email, phone number, or password. ECDSA P-256 identity lives inside Android Keystore.")
        Spacer(Modifier.height(12.dp))
        FeaturePillar(Icons.Rounded.Shield, "Admin-Controlled Rooms", "Create rooms, invite nearby peers, and verify every admin action cryptographically.")
    }
}

@Composable
private fun FeaturePillar(icon: ImageVector, title: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalSignalExtras.current.subtleOutline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileSetupStep(
    username: String,
    onUsernameChange: (String) -> Unit,
    selectedAvatar: String,
    onAvatarSelected: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.onboarding_profile_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_profile_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SignalAvatar(avatarId = selectedAvatar, size = 84.dp, showOnlineDot = true)
        }
        Spacer(Modifier.height(20.dp))

        OutlinedTextField(
            value = username,
            onValueChange = { if (it.length <= 24) onUsernameChange(it) },
            label = { Text(stringResource(R.string.onboarding_username_label)) },
            placeholder = { Text(stringResource(R.string.onboarding_username_hint)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_username_input"),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(20.dp))

        Text(
            text = "Choose Avatar",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AvatarCatalog.userAvatars.forEach { preset ->
                val isSelected = preset.id == selectedAvatar
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = RoundedCornerShape(18.dp),
                        )
                        .clickable { onAvatarSelected(preset.id) }
                        .padding(3.dp)
                        .testTag("avatar_option_${preset.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    SignalAvatar(avatarId = preset.id, size = 50.dp)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "An ECDSA P-256 identity key pair will be created inside Android Keystore when you enter ZeroSignal. Changing your username later will never alter your cryptographic fingerprint.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionsVisibilityStep(
    discoverable: Boolean,
    onDiscoverableChange: (Boolean) -> Unit,
    visibilityMode: String,
    onVisibilityChange: (String) -> Unit,
    invitePolicy: String,
    onInvitePolicyChange: (String) -> Unit,
    btGranted: Boolean,
    notifGranted: Boolean,
    onRequestBt: () -> Unit,
    onRequestNotif: () -> Unit,
) {
    val extras = LocalSignalExtras.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.onboarding_permissions_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_permissions_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))

        // Bluetooth Permission Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Nearby Bluetooth Access", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Required for real BLE advertising, scanning, and encrypted GATT links.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (btGranted) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Granted", tint = extras.liveGreen)
                    }
                }
                if (!btGranted) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onRequestBt,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("request_bt_permissions_button"),
                    ) {
                        Text(stringResource(R.string.action_grant_permissions))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        // Notification Permission Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Alerts & Invitations", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Optional local alerts when invitations or messages arrive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (notifGranted) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Granted", tint = extras.liveGreen)
                } else {
                    OutlinedButton(
                        onClick = onRequestNotif,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("request_notif_permission_button"),
                    ) {
                        Text("Allow")
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // Visibility toggle
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = androidx.compose.foundation.BorderStroke(1.dp, extras.subtleOutline),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Discoverable nearby", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Broadcast only protocol version & truncated device hash — never your plaintext name.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = discoverable,
                        onCheckedChange = onDiscoverableChange,
                        modifier = Modifier.testTag("onboarding_discoverable_switch"),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("Visibility Mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("EVERYONE" to "Everyone", "CONTACTS_ONLY" to "Peers Only", "HIDDEN" to "Hidden").forEach { (id, label) ->
                        FilterChip(
                            selected = visibilityMode == id,
                            onClick = { onVisibilityChange(id) },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Who can invite me", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ASK_FIRST" to "Ask First", "ANYONE_NEARBY" to "Anyone Nearby", "BLOCK_ALL" to "Block All").forEach { (id, label) ->
                        FilterChip(
                            selected = invitePolicy == id,
                            onClick = { onInvitePolicyChange(id) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }
    }
}
