package com.example.data.model

import com.example.core.protocol.PublicRoomSummary
import com.example.data.local.RoomEntity

enum class BluetoothRadioState {
    READY,
    OFF,
    PERMISSION_REQUIRED,
    UNSUPPORTED,
}

enum class DiscoveryState {
    IDLE,
    SCANNING,
    ERROR,
}

enum class AdvertisingState {
    IDLE,
    ADVERTISING,
    UNSUPPORTED,
    ERROR,
}

enum class PeerConnectionState {
    DISCOVERED,
    CONNECTING,
    HANDSHAKE_DONE,
    DISCONNECTED,
}

data class NearbyPeer(
    val deviceId: String,
    val bluetoothAddress: String,
    val username: String?,
    val avatarId: String,
    val publicKeyBase64: String?,
    val ecdhPublicKeyBase64: String?,
    val platform: String = "ANDROID",
    val rssi: Int,
    val lastSeenAt: Long,
    val acceptsInvites: Boolean = true,
    val acceptsDirectMessages: Boolean = true,
    val publicRooms: List<PublicRoomSummary> = emptyList(),
    val connectionState: PeerConnectionState = PeerConnectionState.DISCOVERED,
    val isBlocked: Boolean = false,
) {
    val displayName: String
        get() = username?.takeIf { it.isNotBlank() } ?: "Node ${deviceId.take(6).uppercase()}"

    val signalStrengthLevel: Int
        get() = when {
            rssi >= -60 -> 4
            rssi >= -70 -> 3
            rssi >= -82 -> 2
            else -> 1
        }
}

data class RoomListItem(
    val room: RoomEntity,
    val memberCount: Int,
    val isAdmin: Boolean,
)

sealed interface ActionResult {
    data class Success(val message: String) : ActionResult
    data class Failure(val reason: String) : ActionResult
}

data class TransportStatus(
    val radioState: BluetoothRadioState = BluetoothRadioState.READY,
    val discoveryState: DiscoveryState = DiscoveryState.IDLE,
    val advertisingState: AdvertisingState = AdvertisingState.IDLE,
    val connectedPeerCount: Int = 0,
    val relayedPacketCount: Int = 0,
    val foregroundServiceRunning: Boolean = false,
    val statusDetail: String = "Ready for offline mesh discovery",
    val lastError: String? = null,
)
