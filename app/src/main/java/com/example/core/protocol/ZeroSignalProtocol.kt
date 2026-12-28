package com.example.core.protocol

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.nio.ByteBuffer
import java.util.UUID

/**
 * Shared ZeroSignal v1 wire protocol specification.
 *
 * Designed to stay identical across Android (Kotlin) and future Windows (C# / .NET).
 * All BLE advertisements carry ONLY non-sensitive metadata (protocol version, truncated
 * device fingerprint, and capability bitmask) — never plaintext usernames or private keys.
 */
object ZeroSignalProtocol {
    const val PROTOCOL_VERSION: Int = 1

    // Dedicated ZeroSignal UUIDs (shared with future Windows WinUI 3 client)
    val SERVICE_UUID: UUID = UUID.fromString("7e50516a-0001-4a3b-9c2d-8f0e1a2b3c4d")
    val RFCOMM_SPP_UUID: UUID = UUID.fromString("7e50516a-0002-4a3b-9c2d-8f0e1a2b3c4d")

    // BLE GATT Characteristics under SERVICE_UUID
    val CHAR_IDENTITY_UUID: UUID = UUID.fromString("7e50516a-0101-4a3b-9c2d-8f0e1a2b3c4d")
    val CHAR_TX_UUID: UUID = UUID.fromString("7e50516a-0102-4a3b-9c2d-8f0e1a2b3c4d")
    val CHAR_RX_UUID: UUID = UUID.fromString("7e50516a-0103-4a3b-9c2d-8f0e1a2b3c4d")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    // Discovery capability bitmask flags
    const val CAP_BLE_GATT: Byte = 0x01
    const val CAP_CLASSIC_RFCOMM: Byte = 0x02
    const val CAP_PUBLIC_ROOMS: Byte = 0x04
    const val CAP_DIRECT_CHAT: Byte = 0x08

    const val DEFAULT_INVITE_TTL_MS: Long = 24L * 60L * 60L * 1000L // 24 hours
    const val STALE_PEER_TIMEOUT_MS: Long = 30_000L // 30 seconds
    const val MAX_ENVELOPE_BYTES: Int = 64 * 1024 // 64 KiB frame cap
    const val CHUNK_HEADER_SIZE: Int = 6 // [seq:u16][total:u16][len:u16]

    const val PLATFORM_ANDROID = "ANDROID"
    const val PLATFORM_WINDOWS = "WINDOWS"

    // Packet types
    const val TYPE_HELLO = "HELLO"
    const val TYPE_INVITE = "INVITE"
    const val TYPE_INVITE_RESPONSE = "INVITE_RESPONSE"
    const val TYPE_ROOM_EVENT = "ROOM_EVENT"
    const val TYPE_ROOM_MESSAGE = "ROOM_MESSAGE"
    const val TYPE_DIRECT_MESSAGE = "DIRECT_MESSAGE"
    const val TYPE_ACK = "ACK"
    const val TYPE_SYNC_REQUEST = "SYNC_REQUEST"
    const val TYPE_SYNC_RESPONSE = "SYNC_RESPONSE"

    // Room event types (signed by actor, admin actions verified against room adminDeviceId)
    const val EVENT_ROOM_CREATED = "ROOM_CREATED"
    const val EVENT_ROOM_UPDATED = "ROOM_UPDATED"
    const val EVENT_MEMBER_JOINED = "MEMBER_JOINED"
    const val EVENT_MEMBER_LEFT = "MEMBER_LEFT"
    const val EVENT_MEMBER_REMOVED = "MEMBER_REMOVED"
    const val EVENT_INVITE_SENT = "INVITE_SENT"
    const val EVENT_INVITE_CANCELLED = "INVITE_CANCELLED"
    const val EVENT_ADMIN_TRANSFERRED = "ADMIN_TRANSFERRED"
    const val EVENT_ROOM_CLOSED = "ROOM_CLOSED"

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    /**
     * Compact non-sensitive BLE service data payload (10 bytes):
     * [version: 1 byte][capabilities: 1 byte][deviceHashPrefix: 8 bytes]
     */
    fun encodeServiceData(deviceId: String, capabilities: Byte): ByteArray {
        val out = ByteArray(10)
        out[0] = PROTOCOL_VERSION.toByte()
        out[1] = capabilities
        val hexClean = deviceId.replace("-", "").replace(":", "").lowercase()
        for (i in 0 until 8) {
            val idx = i * 2
            val byteVal = if (idx + 2 <= hexClean.length) {
                hexClean.substring(idx, idx + 2).toIntOrNull(16) ?: 0
            } else {
                0
            }
            out[2 + i] = byteVal.toByte()
        }
        return out
    }

    fun decodeServiceData(data: ByteArray?): DecodedBeacon? {
        if (data == null || data.size < 10) return null
        val version = data[0].toInt() and 0xFF
        if (version != PROTOCOL_VERSION) return null
        val capabilities = data[1]
        val prefix = buildString(16) {
            for (i in 2 until 10) {
                append("%02x".format(data[i].toInt() and 0xFF))
            }
        }
        return DecodedBeacon(version = version, capabilities = capabilities, deviceIdPrefix = prefix)
    }

    /**
     * Splits a serialized UTF-8 envelope into length-safe BLE GATT frames.
     */
    fun chunkPayload(payload: ByteArray, maxPayloadPerFrame: Int): List<ByteArray> {
        val usable = (maxPayloadPerFrame - CHUNK_HEADER_SIZE).coerceAtLeast(14)
        val total = ((payload.size + usable - 1) / usable).coerceAtLeast(1)
        val frames = ArrayList<ByteArray>(total)
        for (seq in 0 until total) {
            val start = seq * usable
            val end = (start + usable).coerceAtMost(payload.size)
            val chunkLen = end - start
            val buf = ByteBuffer.allocate(CHUNK_HEADER_SIZE + chunkLen)
            buf.putShort(seq.toShort())
            buf.putShort(total.toShort())
            buf.putShort(chunkLen.toShort())
            buf.put(payload, start, chunkLen)
            frames.add(buf.array())
        }
        return frames
    }

    /**
     * Canonical signing input for any protocol envelope to guarantee cross-platform verification.
     */
    fun canonicalSignableBytes(
        version: Int,
        type: String,
        eventId: String,
        senderDeviceId: String,
        recipientDeviceId: String?,
        roomId: String?,
        timestamp: Long,
        payloadJson: String,
    ): ByteArray {
        val canonical = buildString {
            append("ZS1|")
            append(version).append('|')
            append(type).append('|')
            append(eventId).append('|')
            append(senderDeviceId).append('|')
            append(recipientDeviceId.orEmpty()).append('|')
            append(roomId.orEmpty()).append('|')
            append(timestamp).append('|')
            append(payloadJson)
        }
        return canonical.toByteArray(Charsets.UTF_8)
    }
}

data class DecodedBeacon(
    val version: Int,
    val capabilities: Byte,
    val deviceIdPrefix: String,
) {
    val supportsGatt: Boolean get() = (capabilities.toInt() and ZeroSignalProtocol.CAP_BLE_GATT.toInt()) != 0
    val supportsRfcomm: Boolean get() = (capabilities.toInt() and ZeroSignalProtocol.CAP_CLASSIC_RFCOMM.toInt()) != 0
    val advertisesPublicRooms: Boolean get() = (capabilities.toInt() and ZeroSignalProtocol.CAP_PUBLIC_ROOMS.toInt()) != 0
    val acceptsDirectChat: Boolean get() = (capabilities.toInt() and ZeroSignalProtocol.CAP_DIRECT_CHAT.toInt()) != 0
}

@JsonClass(generateAdapter = true)
data class ProtocolEnvelope(
    val version: Int = ZeroSignalProtocol.PROTOCOL_VERSION,
    val type: String,
    val eventId: String,
    val senderDeviceId: String,
    val senderPublicKey: String,
    val recipientDeviceId: String? = null,
    val roomId: String? = null,
    val timestamp: Long,
    val payloadJson: String,
    val signature: String,
)

@JsonClass(generateAdapter = true)
data class HelloPayload(
    val username: String,
    val avatarId: String,
    val platform: String = ZeroSignalProtocol.PLATFORM_ANDROID,
    val ecdhPublicKey: String,
    val acceptsInvites: Boolean = true,
    val acceptsDirectMessages: Boolean = true,
    val publicRooms: List<PublicRoomSummary> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class PublicRoomSummary(
    val roomId: String,
    val name: String,
    val description: String,
    val avatarId: String,
    val adminDeviceId: String,
    val memberCount: Int,
)

@JsonClass(generateAdapter = true)
data class InvitePayload(
    val invitationId: String,
    val roomId: String,
    val roomName: String,
    val roomDescription: String,
    val roomAvatarId: String,
    val inviterUsername: String,
    val inviteeDeviceId: String,
    val expiresAt: Long,
)

@JsonClass(generateAdapter = true)
data class InviteResponsePayload(
    val invitationId: String,
    val roomId: String,
    val accepted: Boolean,
    val responderUsername: String,
    val responderAvatarId: String,
    val responderPublicKey: String,
)

@JsonClass(generateAdapter = true)
data class RoomEventPayload(
    val eventType: String,
    val roomId: String,
    val targetDeviceId: String? = null,
    val roomName: String? = null,
    val roomDescription: String? = null,
    val isPublicDiscoverable: Boolean? = null,
    val memberUsername: String? = null,
    val memberAvatarId: String? = null,
    val memberPublicKey: String? = null,
    val newAdminDeviceId: String? = null,
)

@JsonClass(generateAdapter = true)
data class EncryptedMessagePayload(
    val messageId: String,
    val senderUsername: String,
    val senderAvatarId: String,
    val cipherAlgorithm: String = "AES-256-GCM",
    val ivBase64: String,
    val ciphertextBase64: String,
    val ephemeralPublicKeyBase64: String? = null,
)

@JsonClass(generateAdapter = true)
data class AckPayload(
    val acknowledgedEventId: String,
    val status: String = "DELIVERED",
    val receiverDeviceId: String,
)

@JsonClass(generateAdapter = true)
data class SyncRequestPayload(
    val roomId: String,
    val sinceTimestamp: Long,
)
