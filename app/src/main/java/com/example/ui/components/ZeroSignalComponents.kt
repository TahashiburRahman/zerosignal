package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hardware
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.protocol.AvatarCatalog
import com.example.data.model.BluetoothRadioState
import com.example.data.model.DiscoveryState
import com.example.data.repository.ZeroSignalRepository
import com.example.ui.theme.LocalSignalExtras
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SignalAvatar(
    avatarId: String,
    size: Dp = 46.dp,
    showOnlineDot: Boolean = false,
    isAdmin: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val preset = AvatarCatalog.resolve(avatarId)
    val extras = LocalSignalExtras.current
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(size * 0.32f))
                .background(Brush.linearGradient(listOf(preset.startColor, preset.endColor)))
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(size * 0.32f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = preset.icon,
                contentDescription = preset.label,
                tint = Color.White,
                modifier = Modifier.size(size * 0.52f),
            )
        }
        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .size(size * 0.28f)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(extras.liveGreen),
            )
        }
        if (isAdmin) {
            Box(
                modifier = Modifier
                    .size(size * 0.36f)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "Room administrator",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(size * 0.21f),
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    accentColor: Color,
    containerColor: Color,
    pulsing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val pulseAlpha = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "pillPulse")
        val anim by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "alpha",
        )
        anim
    } else {
        1f
    }

    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(999.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = pulseAlpha)),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun MessageStatusIcon(status: String, modifier: Modifier = Modifier) {
    val extras = LocalSignalExtras.current
    val (icon, tint, cd) = when (status) {
        ZeroSignalRepository.MSG_DELIVERED -> Triple(Icons.Rounded.DoneAll, extras.liveGreen, "Delivered")
        ZeroSignalRepository.MSG_SENT -> Triple(Icons.Rounded.Check, MaterialTheme.colorScheme.primary, "Sent to Bluetooth stack")
        ZeroSignalRepository.MSG_FAILED -> Triple(Icons.Rounded.ErrorOutline, MaterialTheme.colorScheme.error, "Failed to deliver")
        else -> Triple(Icons.Rounded.Schedule, MaterialTheme.colorScheme.onSurfaceVariant, "Sending")
    }
    Icon(
        imageVector = icon,
        contentDescription = cd,
        tint = tint,
        modifier = modifier.size(15.dp),
    )
}

@Composable
fun RadarSweepCanvas(
    isScanning: Boolean,
    peerCount: Int,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val liveGreen = LocalSignalExtras.current.liveGreen
    val outline = LocalSignalExtras.current.subtleOutline

    val transition = rememberInfiniteTransition(label = "radarSweep")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweepAngle",
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = (minOf(size.width, size.height) / 2f) * 0.92f

        // Concentric rings
        val fractions = listOf(0.28f, 0.54f, 0.78f, 1f)
        fractions.forEach { f ->
            drawCircle(
                color = if (isScanning) primary.copy(alpha = 0.22f) else outline,
                radius = radius * f,
                center = center,
                style = Stroke(width = 1.5f),
            )
        }
        // Crosshairs
        drawLine(
            color = outline.copy(alpha = 0.7f),
            start = Offset(center.x - radius, center.y),
            end = Offset(center.x + radius, center.y),
            strokeWidth = 1f,
        )
        drawLine(
            color = outline.copy(alpha = 0.7f),
            start = Offset(center.x, center.y - radius),
            end = Offset(center.x, center.y + radius),
            strokeWidth = 1f,
        )

        if (isScanning) {
            rotate(degrees = angle, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to Color.Transparent,
                        0.72f to Color.Transparent,
                        0.96f to primary.copy(alpha = 0.28f),
                        1f to primary.copy(alpha = 0.7f),
                        center = center,
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                )
                drawLine(
                    color = primary,
                    start = center,
                    end = Offset(center.x + radius, center.y),
                    strokeWidth = 2.5f,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Center device node
        drawCircle(
            color = if (isScanning) liveGreen.copy(alpha = 0.22f) else primary.copy(alpha = 0.14f),
            radius = 16f,
            center = center,
        )
        drawCircle(
            color = if (isScanning) liveGreen else primary.copy(alpha = 0.65f),
            radius = 6f,
            center = center,
        )

        // Show only REAL detected peer dots around the ring (never fake dots!)
        repeat(peerCount.coerceAtMost(8)) { idx ->
            val theta = Math.toRadians((idx * (360.0 / peerCount.coerceAtLeast(1))) - 45.0)
            val dist = radius * (0.45f + (idx % 3) * 0.16f)
            val px = center.x + (kotlin.math.cos(theta) * dist).toFloat()
            val py = center.y + (kotlin.math.sin(theta) * dist).toFloat()
            drawCircle(color = liveGreen.copy(alpha = 0.30f), radius = 14f, center = Offset(px, py))
            drawCircle(color = liveGreen, radius = 6f, center = Offset(px, py))
        }
    }
}

@Composable
fun HardwareStatusBanner(
    radioState: BluetoothRadioState,
    discoveryState: DiscoveryState,
    lastError: String?,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onRetryScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalSignalExtras.current
    if (radioState == BluetoothRadioState.READY && discoveryState != DiscoveryState.ERROR && lastError == null) {
        return
    }

    val (title, body, icon, accent, bg, buttonLabel, action) = when (radioState) {
        BluetoothRadioState.PERMISSION_REQUIRED -> BannerSpec(
            title = "Bluetooth permission required",
            body = "Grant Nearby Devices permission so ZeroSignal can run real BLE scanning and advertising.",
            icon = Icons.Rounded.Security,
            accent = extras.warningAmber,
            bg = extras.warningAmberContainer,
            button = "Grant Permissions",
            action = onRequestPermissions,
        )
        BluetoothRadioState.OFF -> BannerSpec(
            title = "Bluetooth is turned off",
            body = "Enable Bluetooth to discover nearby ZeroSignal devices and exchange encrypted packets.",
            icon = Icons.Rounded.BluetoothDisabled,
            accent = MaterialTheme.colorScheme.error,
            bg = MaterialTheme.colorScheme.errorContainer,
            button = "Enable Bluetooth",
            action = onEnableBluetooth,
        )
        BluetoothRadioState.UNSUPPORTED -> BannerSpec(
            title = "Bluetooth LE hardware unavailable",
            body = "This device/emulator lacks a BLE radio. Local rooms, encryption keys, and offline storage remain functional — test radio discovery on two physical phones.",
            icon = Icons.Rounded.Hardware,
            accent = MaterialTheme.colorScheme.primary,
            bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            button = null,
            action = null,
        )
        BluetoothRadioState.READY -> BannerSpec(
            title = "Discovery notice",
            body = lastError ?: "Scan interrupted. Tap Retry to restart BLE discovery.",
            icon = Icons.Rounded.ErrorOutline,
            accent = extras.warningAmber,
            bg = extras.warningAmberContainer,
            button = "Retry Scan",
            action = onRetryScan,
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (buttonLabel != null && action != null) {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = action,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                    modifier = Modifier.testTag("banner_action_button"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(buttonLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private data class BannerSpec(
    val title: String,
    val body: String,
    val icon: ImageVector,
    val accent: Color,
    val bg: Color,
    val button: String?,
    val action: (() -> Unit)?,
)

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalSignalExtras.current.subtleOutline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("empty_state_action"),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun EncryptionBadge(label: String = "E2E · AES-256-GCM", modifier: Modifier = Modifier) {
    val extras = LocalSignalExtras.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(extras.liveGreenContainer)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = "End-to-end encrypted",
            tint = extras.liveGreen,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = extras.liveGreen,
        )
    }
}

fun formatTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
}

fun formatDateTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestamp))
}

fun formatRelativeExpiry(expiresAt: Long): String {
    val diffMs = expiresAt - System.currentTimeMillis()
    if (diffMs <= 0L) return "Expired"
    val hours = diffMs / (1000 * 60 * 60)
    val mins = (diffMs / (1000 * 60)) % 60
    return if (hours > 0) "Expires in ${hours}h ${mins}m" else "Expires in ${mins}m"
}
