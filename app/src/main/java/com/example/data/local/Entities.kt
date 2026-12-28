package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val username: String,
    val avatarId: String,
    val deviceId: String,
    val publicKeyBase64: String,
    val fingerprint: String,
    val isHardwareBacked: Boolean,
    val visibilityMode: String = "EVERYONE", // EVERYONE, CONTACTS_ONLY, HIDDEN
    val invitePolicy: String = "ASK_FIRST", // ANYONE_NEARBY, ASK_FIRST, BLOCK_ALL
    val contactPolicy: String = "ANYONE_NEARBY", // ANYONE_NEARBY, ROOM_MEMBERS, NONE
    val discoverable: Boolean = true,
    val onboardingComplete: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "rooms",
    indices = [Index(value = ["adminDeviceId"]), Index(value = ["isClosed"])],
)
data class RoomEntity(
    @PrimaryKey val roomId: String,
    val name: String,
    val description: String,
    val avatarId: String,
    val creatorDeviceId: String,
    val adminDeviceId: String,
    val isPublicDiscoverable: Boolean = false,
    val invitePolicy: String = "ADMIN_ONLY", // ADMIN_ONLY, MEMBERS_REQUEST
    val sealedRoomKeyBase64: String,
    val isClosed: Boolean = false,
    val unreadCount: Int = 0,
    val lastMessagePreview: String = "",
    val lastMessageTimestamp: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "room_members",
    primaryKeys = ["roomId", "deviceId"],
    indices = [Index(value = ["roomId"])],
)
data class RoomMemberEntity(
    val roomId: String,
    val deviceId: String,
    val username: String,
    val avatarId: String,
    val publicKeyBase64: String,
    val role: String, // ADMIN, MEMBER
    val joinedAt: Long = System.currentTimeMillis(),
    val lastSeenAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "room_events",
    indices = [Index(value = ["roomId", "timestamp"])],
)
data class RoomEventEntity(
    @PrimaryKey val eventId: String,
    val roomId: String,
    val eventType: String,
    val actorDeviceId: String,
    val targetDeviceId: String? = null,
    val summary: String,
    val payloadJson: String,
    val signatureBase64: String,
    val signatureVerified: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "invitations",
    indices = [Index(value = ["roomId"]), Index(value = ["status"])],
)
data class InvitationEntity(
    @PrimaryKey val invitationId: String,
    val roomId: String,
    val roomName: String,
    val roomDescription: String,
    val roomAvatarId: String,
    val inviterDeviceId: String,
    val inviterUsername: String,
    val inviterPublicKeyBase64: String,
    val inviteeDeviceId: String,
    val inviteeUsername: String,
    val direction: String, // INCOMING, OUTGOING
    val status: String, // PENDING, ACCEPTED, DECLINED, EXPIRED, CANCELLED
    val signatureBase64: String,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long,
    val respondedAt: Long? = null,
)

@Entity(
    tableName = "messages",
    indices = [Index(value = ["conversationId", "timestamp"]), Index(value = ["status"])],
)
data class MessageEntity(
    @PrimaryKey val messageId: String,
    val conversationId: String, // roomId for ROOM, peerDeviceId for DIRECT
    val conversationType: String, // ROOM, DIRECT
    val roomId: String? = null,
    val peerDeviceId: String? = null,
    val senderDeviceId: String,
    val senderUsername: String,
    val senderAvatarId: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val status: String, // SENDING, SENT, DELIVERED, FAILED
    val direction: String, // OUTGOING, INCOMING
    val isEncrypted: Boolean = true,
    val signatureBase64: String = "",
    val ackCount: Int = 0,
    val retryCount: Int = 0,
    val failureReason: String? = null,
)

@Entity(tableName = "direct_conversations")
data class DirectConversationEntity(
    @PrimaryKey val peerDeviceId: String,
    val peerUsername: String,
    val peerAvatarId: String,
    val peerPublicKeyBase64: String,
    val peerPlatform: String = "ANDROID",
    val lastMessagePreview: String = "",
    val lastMessageTimestamp: Long = System.currentTimeMillis(),
    val unreadCount: Int = 0,
    val isBlocked: Boolean = false,
)

@Entity(tableName = "blocked_users")
data class BlockedUserEntity(
    @PrimaryKey val deviceId: String,
    val username: String,
    val reason: String = "Blocked by user",
    val blockedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val themeMode: String = "DARK", // DARK, LIGHT, SYSTEM
    val notificationsEnabled: Boolean = true,
    val discoverableOnLaunch: Boolean = true,
    val advertisePublicRooms: Boolean = true,
    val allowDirectFromAnyone: Boolean = true,
    val autoRetryQueuedMessages: Boolean = true,
)

@Entity(
    tableName = "sync_records",
    primaryKeys = ["peerDeviceId", "roomId"],
)
data class SyncRecordEntity(
    val peerDeviceId: String,
    val roomId: String,
    val lastSyncedTimestamp: Long,
    val lastEventId: String,
)
