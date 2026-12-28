package com.example.data.repository

import android.content.Context
import android.util.Base64
import com.example.core.bluetooth.BleTransportManager
import com.example.core.bluetooth.LocalNotificationHelper
import com.example.core.bluetooth.MeshForegroundService
import com.example.core.protocol.AckPayload
import com.example.core.protocol.EncryptedMessagePayload
import com.example.core.protocol.HelloPayload
import com.example.core.protocol.InvitePayload
import com.example.core.protocol.InviteResponsePayload
import com.example.core.protocol.MeshBroadcastPayload
import com.example.core.protocol.ProtocolEnvelope
import com.example.core.protocol.PublicRoomSummary
import com.example.core.protocol.RoomEventPayload
import com.example.core.protocol.RoomKeyGrantPayload
import com.example.core.protocol.ZeroSignalProtocol
import com.example.core.security.CryptoIdentityManager
import com.example.core.security.SessionCipher
import com.example.data.local.AppSettingsEntity
import com.example.data.local.BlockedUserEntity
import com.example.data.local.DirectConversationEntity
import com.example.data.local.InvitationEntity
import com.example.data.local.MeshBroadcastEntity
import com.example.data.local.MeshPacketEntity
import com.example.data.local.MessageEntity
import com.example.data.local.RoomEntity
import com.example.data.local.RoomEventEntity
import com.example.data.local.RoomMemberEntity
import com.example.data.local.UserProfileEntity
import com.example.data.local.ZeroSignalDatabase
import com.example.data.model.ActionResult
import com.example.data.model.NearbyPeer
import com.example.data.model.TransportStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.security.KeyPair
import java.util.UUID

/**
 * Single source of truth for ZeroSignal v1.3 offline state, cryptography, RBAC room governance,
 * real ECDH `ROOM_KEY_GRANT` exchange, multi-hop BLE mesh relay with store-and-forward buffer,
 * and signed `#nearby` public emergency broadcasts.
 */
class ZeroSignalRepository(
    private val context: Context,
    private val db: ZeroSignalDatabase,
    private val crypto: CryptoIdentityManager,
    val transport: BleTransportManager,
    private val notifications: LocalNotificationHelper,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val moshi = ZeroSignalProtocol.moshi
    private val envelopeAdapter = moshi.adapter(ProtocolEnvelope::class.java)
    private val helloAdapter = moshi.adapter(HelloPayload::class.java)
    private val inviteAdapter = moshi.adapter(InvitePayload::class.java)
    private val inviteResponseAdapter = moshi.adapter(InviteResponsePayload::class.java)
    private val roomKeyGrantAdapter = moshi.adapter(RoomKeyGrantPayload::class.java)
    private val meshBroadcastAdapter = moshi.adapter(MeshBroadcastPayload::class.java)
    private val roomEventAdapter = moshi.adapter(RoomEventPayload::class.java)
    private val encryptedMsgAdapter = moshi.adapter(EncryptedMessagePayload::class.java)
    private val ackAdapter = moshi.adapter(AckPayload::class.java)

    private val localEcdhPair: KeyPair by lazy { SessionCipher.generateEcdhKeyPair() }
    private var cachedProfile: UserProfileEntity? = null
    private var cachedPublicRooms: List<PublicRoomSummary> = emptyList()
    private var cachedMeshRelayEnabled: Boolean = true

    val profileFlow: Flow<UserProfileEntity?> = db.userProfileDao().observeProfile()
    val settingsFlow: Flow<AppSettingsEntity?> = db.appSettingsDao().observeSettings()
    val roomsFlow: Flow<List<RoomEntity>> = db.roomDao().observeRooms()
    val allMembersFlow: Flow<List<RoomMemberEntity>> = db.roomMemberDao().observeAllMembers()
    val invitationsFlow: Flow<List<InvitationEntity>> = db.invitationDao().observeInvitations()
    val directConversationsFlow: Flow<List<DirectConversationEntity>> = db.directConversationDao().observeConversations()
    val blockedUsersFlow: Flow<List<BlockedUserEntity>> = db.blockedUserDao().observeBlockedUsers()
    val meshBroadcastsFlow: Flow<List<MeshBroadcastEntity>> = db.meshBroadcastDao().observeBroadcasts()
    val bufferedPacketsCountFlow: Flow<Int> = db.meshPacketDao().observeActiveCount(System.currentTimeMillis())

    val nearbyPeersFlow: StateFlow<List<NearbyPeer>> = transport.nearbyPeers
    val transportStatusFlow: StateFlow<TransportStatus> = transport.transportStatus

    init {
        scope.launch {
            val now = System.currentTimeMillis()
            db.invitationDao().expireOldInvitations(now)
            db.meshPacketDao().pruneExpired(now)
            db.meshBroadcastDao().pruneOlderThan(now - 24L * 60L * 60L * 1000L)
            cachedProfile = db.userProfileDao().getProfile()
            cachedMeshRelayEnabled = db.appSettingsDao().getSettings()?.meshRelayEnabled ?: true
            refreshCachedPublicRooms()
            cachedProfile?.let { profile ->
                configureTransport(profile)
            }
        }
        scope.launch {
            transport.incomingEnvelopes.collect { frame ->
                handleIncomingEnvelope(frame.envelope, frame.fromAddress)
            }
        }
        scope.launch {
            // Store-and-forward: flush active mesh relay packets whenever a new peer handshakes
            transport.newPeerHandshaked.collect { peerDeviceId ->
                flushBufferedMeshPacketsTo(peerDeviceId)
            }
        }
    }

    fun observeRoom(roomId: String): Flow<RoomEntity?> = db.roomDao().observeRoom(roomId)
    fun observeRoomMembers(roomId: String): Flow<List<RoomMemberEntity>> = db.roomMemberDao().observeMembers(roomId)
    fun observeRoomEvents(roomId: String): Flow<List<RoomEventEntity>> = db.roomEventDao().observeEvents(roomId)
    fun observeRoomInvitations(roomId: String): Flow<List<InvitationEntity>> = db.invitationDao().observeInvitationsForRoom(roomId)
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> = db.messageDao().observeMessages(conversationId)
    fun observeDirectConversation(peerDeviceId: String): Flow<DirectConversationEntity?> = db.directConversationDao().observeConversation(peerDeviceId)

    suspend fun completeOnboarding(
        username: String,
        avatarId: String,
        discoverable: Boolean,
        visibilityMode: String,
        invitePolicy: String,
    ): UserProfileEntity {
        val identity = crypto.getOrCreateIdentity()
        val now = System.currentTimeMillis()
        val cleanName = username.trim().ifBlank { "Node-${identity.deviceId.take(4).uppercase()}" }
        val existing = db.userProfileDao().getProfile()
        val profile = UserProfileEntity(
            id = 1,
            username = cleanName,
            avatarId = avatarId,
            deviceId = identity.deviceId,
            publicKeyBase64 = identity.publicKeyBase64,
            fingerprint = identity.fingerprint,
            isHardwareBacked = identity.isHardwareBacked,
            visibilityMode = visibilityMode,
            invitePolicy = invitePolicy,
            discoverable = discoverable,
            onboardingComplete = true,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        db.userProfileDao().upsert(profile)
        if (db.appSettingsDao().getSettings() == null) {
            db.appSettingsDao().upsert(AppSettingsEntity(discoverableOnLaunch = discoverable))
        }
        cachedProfile = profile
        configureTransport(profile)
        if (discoverable) {
            transport.startDiscoveryAndGatt(discoverable = true)
        }
        return profile
    }

    suspend fun updateProfile(username: String, avatarId: String): ActionResult {
        val current = db.userProfileDao().getProfile()
            ?: return ActionResult.Failure("Profile not initialized")
        val clean = username.trim()
        if (clean.length < 2) {
            return ActionResult.Failure("Username must be at least 2 characters")
        }
        val updated = current.copy(
            username = clean,
            avatarId = avatarId,
            updatedAt = System.currentTimeMillis(),
        )
        db.userProfileDao().upsert(updated)
        cachedProfile = updated
        configureTransport(updated)
        return ActionResult.Success("Profile updated. Cryptographic identity preserved.")
    }

    suspend fun updatePrivacyPolicies(
        discoverable: Boolean,
        visibilityMode: String,
        invitePolicy: String,
        contactPolicy: String,
    ) {
        val current = db.userProfileDao().getProfile() ?: return
        val updated = current.copy(
            discoverable = discoverable,
            visibilityMode = visibilityMode,
            invitePolicy = invitePolicy,
            contactPolicy = contactPolicy,
            updatedAt = System.currentTimeMillis(),
        )
        db.userProfileDao().upsert(updated)
        cachedProfile = updated
        configureTransport(updated)
        if (discoverable) {
            transport.startAdvertising()
        } else {
            transport.stopAdvertising()
        }
    }

    suspend fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity) {
        val current = db.appSettingsDao().getSettings() ?: AppSettingsEntity()
        val next = transform(current)
        cachedMeshRelayEnabled = next.meshRelayEnabled
        db.appSettingsDao().upsert(next)
        cachedProfile?.let { configureTransport(it) }
    }

    fun setBackgroundMeshService(enabled: Boolean) {
        scope.launch {
            updateSettings { it.copy(backgroundMeshService = enabled) }
        }
        if (enabled) {
            MeshForegroundService.start(context)
        } else {
            MeshForegroundService.stop(context)
        }
    }

    private fun configureTransport(profile: UserProfileEntity) {
        transport.configureIdentity(
            deviceId = profile.deviceId,
            advertisePublicRooms = profile.discoverable && cachedPublicRooms.isNotEmpty(),
            meshRelayEnabled = cachedMeshRelayEnabled,
        ) {
            val payload = HelloPayload(
                username = profile.username,
                avatarId = profile.avatarId,
                platform = ZeroSignalProtocol.PLATFORM_ANDROID,
                ecdhPublicKey = SessionCipher.exportPublicKeyBase64(localEcdhPair),
                acceptsInvites = profile.invitePolicy != "BLOCK_ALL",
                acceptsDirectMessages = profile.contactPolicy != "NONE",
                meshRelayEnabled = cachedMeshRelayEnabled,
                publicRooms = cachedPublicRooms,
            )
            signEnvelope(
                type = ZeroSignalProtocol.TYPE_HELLO,
                eventId = UUID.randomUUID().toString(),
                recipientDeviceId = null,
                roomId = null,
                payloadJson = helloAdapter.toJson(payload),
                profile = profile,
                ttl = 1,
            )
        }
    }

    fun refreshDiscovery() {
        val profile = cachedProfile
        transport.startDiscoveryAndGatt(discoverable = profile?.discoverable ?: true)
    }

    fun setDiscoverable(enabled: Boolean) {
        scope.launch {
            val current = db.userProfileDao().getProfile() ?: return@launch
            val updated = current.copy(discoverable = enabled, updatedAt = System.currentTimeMillis())
            db.userProfileDao().upsert(updated)
            cachedProfile = updated
            if (enabled) {
                transport.startDiscoveryAndGatt(discoverable = true)
            } else {
                transport.stopAdvertising()
            }
        }
    }

    // ==================== PUBLIC NEARBY MESH BROADCAST (BITCHAT / BRIDGEFY STYLE) ====================

    /**
     * Broadcasts a signed public message (`#nearby`, `#alert`, `#help`) to all connected BLE
     * peers and queues it for store-and-forward relay up to TTL hops.
     *
     * Explicitly PUBLIC (unencrypted broadcast so anyone nearby can read) and ECDSA-signed
     * so sender identity cannot be forged.
     */
    suspend fun sendMeshBroadcast(channelTag: String, rawText: String): ActionResult {
        val profile = db.userProfileDao().getProfile()
            ?: return ActionResult.Failure("Create a local profile first")
        val text = rawText.trim().take(ZeroSignalProtocol.MAX_BROADCAST_LENGTH)
        if (text.isEmpty()) return ActionResult.Failure("Message cannot be empty")
        val tag = channelTag.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "nearby" }
        val now = System.currentTimeMillis()
        val messageId = "bcast-${UUID.randomUUID()}"

        val payload = MeshBroadcastPayload(
            messageId = messageId,
            channelTag = tag,
            senderUsername = profile.username,
            senderAvatarId = profile.avatarId,
            text = text,
        )
        val env = signEnvelope(
            type = ZeroSignalProtocol.TYPE_MESH_BROADCAST,
            eventId = messageId,
            recipientDeviceId = null,
            roomId = null,
            payloadJson = meshBroadcastAdapter.toJson(payload),
            profile = profile,
            ttl = ZeroSignalProtocol.DEFAULT_MESH_TTL,
        )

        db.meshBroadcastDao().insertIgnore(
            MeshBroadcastEntity(
                messageId = messageId,
                channelTag = tag,
                senderDeviceId = profile.deviceId,
                senderUsername = profile.username,
                senderAvatarId = profile.avatarId,
                content = text,
                hopCount = 0,
                ttl = env.ttl,
                timestamp = now,
                signatureVerified = true,
                direction = "OUTGOING",
            ),
        )
        storePacketForForwarding(env)

        val sentCount = transport.broadcastEnvelope(env, excludeDeviceId = profile.deviceId)
        return if (sentCount > 0) {
            ActionResult.Success("Broadcast sent to $sentCount nearby node(s) · TTL ${env.ttl}")
        } else {
            ActionResult.Success("Queued in mesh buffer — will relay when a ZeroSignal node connects")
        }
    }

    // ==================== ROOM CREATION & GOVERNANCE (RBAC) ====================

    suspend fun createRoom(
        name: String,
        description: String,
        avatarId: String,
        isPublicDiscoverable: Boolean,
        invitePolicy: String,
    ): ActionResult {
        val profile = db.userProfileDao().getProfile()
            ?: return ActionResult.Failure("Create a local profile first")
        val cleanName = name.trim()
        if (cleanName.length < 2) return ActionResult.Failure("Room name must be at least 2 characters")

        val now = System.currentTimeMillis()
        val roomId = "room-${UUID.randomUUID()}"
        val rawRoomKey = SessionCipher.generateRoomKey()
        val sealedKey = crypto.sealLocalSecret(rawRoomKey)

        val room = RoomEntity(
            roomId = roomId,
            name = cleanName,
            description = description.trim(),
            avatarId = avatarId,
            creatorDeviceId = profile.deviceId,
            adminDeviceId = profile.deviceId,
            isPublicDiscoverable = isPublicDiscoverable,
            invitePolicy = invitePolicy,
            sealedRoomKeyBase64 = sealedKey,
            createdAt = now,
            updatedAt = now,
        )
        db.roomDao().upsert(room)

        val adminMember = RoomMemberEntity(
            roomId = roomId,
            deviceId = profile.deviceId,
            username = profile.username,
            avatarId = profile.avatarId,
            publicKeyBase64 = profile.publicKeyBase64,
            role = ROLE_ADMIN,
            joinedAt = now,
            lastSeenAt = now,
        )
        db.roomMemberDao().upsert(adminMember)

        recordSignedRoomEvent(
            profile = profile,
            roomId = roomId,
            payload = RoomEventPayload(
                eventType = ZeroSignalProtocol.EVENT_ROOM_CREATED,
                roomId = roomId,
                roomName = cleanName,
                roomDescription = description.trim(),
                isPublicDiscoverable = isPublicDiscoverable,
            ),
            summary = "${profile.username} created room \"$cleanName\" and became Administrator",
        )
        refreshCachedPublicRooms()
        return ActionResult.Success("Room \"$cleanName\" created")
    }

    suspend fun updateRoomDetails(
        roomId: String,
        newName: String,
        newDescription: String,
        isPublicDiscoverable: Boolean,
    ): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val room = db.roomDao().getRoom(roomId) ?: return ActionResult.Failure("Room not found")
        if (room.adminDeviceId != profile.deviceId) {
            return ActionResult.Failure("Only the cryptographic room administrator can edit room settings")
        }
        val cleanName = newName.trim()
        if (cleanName.length < 2) return ActionResult.Failure("Room name must be at least 2 characters")

        val updated = room.copy(
            name = cleanName,
            description = newDescription.trim(),
            isPublicDiscoverable = isPublicDiscoverable,
            updatedAt = System.currentTimeMillis(),
        )
        db.roomDao().upsert(updated)
        val env = recordSignedRoomEvent(
            profile = profile,
            roomId = roomId,
            payload = RoomEventPayload(
                eventType = ZeroSignalProtocol.EVENT_ROOM_UPDATED,
                roomId = roomId,
                roomName = cleanName,
                roomDescription = newDescription.trim(),
                isPublicDiscoverable = isPublicDiscoverable,
            ),
            summary = "${profile.username} updated room details",
        )
        broadcastEnvelopeToRoomMembers(roomId, profile.deviceId, env)
        refreshCachedPublicRooms()
        return ActionResult.Success("Room settings updated")
    }

    suspend fun removeRoomMember(roomId: String, targetDeviceId: String): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val room = db.roomDao().getRoom(roomId) ?: return ActionResult.Failure("Room not found")
        if (room.adminDeviceId != profile.deviceId) {
            return ActionResult.Failure("Unauthorized: only the room administrator can remove members")
        }
        if (targetDeviceId == profile.deviceId) {
            return ActionResult.Failure("Transfer administration before leaving or closing the room")
        }
        val target = db.roomMemberDao().getMember(roomId, targetDeviceId)
            ?: return ActionResult.Failure("Member not found in room")
        db.roomMemberDao().removeMember(roomId, targetDeviceId)
        val env = recordSignedRoomEvent(
            profile = profile,
            roomId = roomId,
            payload = RoomEventPayload(
                eventType = ZeroSignalProtocol.EVENT_MEMBER_REMOVED,
                roomId = roomId,
                targetDeviceId = targetDeviceId,
            ),
            summary = "${profile.username} removed ${target.username}",
        )
        broadcastEnvelopeToRoomMembers(roomId, profile.deviceId, env)
        return ActionResult.Success("Removed ${target.username}")
    }

    suspend fun transferRoomAdmin(roomId: String, newAdminDeviceId: String): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val room = db.roomDao().getRoom(roomId) ?: return ActionResult.Failure("Room not found")
        if (room.adminDeviceId != profile.deviceId) {
            return ActionResult.Failure("Only the current administrator can transfer control")
        }
        val target = db.roomMemberDao().getMember(roomId, newAdminDeviceId)
            ?: return ActionResult.Failure("Target user is not a room member")

        db.roomDao().upsert(room.copy(adminDeviceId = newAdminDeviceId, updatedAt = System.currentTimeMillis()))
        db.roomMemberDao().updateRole(roomId, profile.deviceId, ROLE_MEMBER)
        db.roomMemberDao().updateRole(roomId, newAdminDeviceId, ROLE_ADMIN)
        val env = recordSignedRoomEvent(
            profile = profile,
            roomId = roomId,
            payload = RoomEventPayload(
                eventType = ZeroSignalProtocol.EVENT_ADMIN_TRANSFERRED,
                roomId = roomId,
                targetDeviceId = newAdminDeviceId,
                newAdminDeviceId = newAdminDeviceId,
            ),
            summary = "${profile.username} transferred Administrator role to ${target.username}",
        )
        broadcastEnvelopeToRoomMembers(roomId, profile.deviceId, env)
        return ActionResult.Success("${target.username} is now Room Administrator")
    }

    suspend fun leaveRoom(roomId: String): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val room = db.roomDao().getRoom(roomId) ?: return ActionResult.Failure("Room not found")
        if (room.adminDeviceId == profile.deviceId) {
            return ActionResult.Failure("As Administrator, transfer the role first or close the room")
        }
        db.roomMemberDao().removeMember(roomId, profile.deviceId)
        val env = recordSignedRoomEvent(
            profile = profile,
            roomId = roomId,
            payload = RoomEventPayload(
                eventType = ZeroSignalProtocol.EVENT_MEMBER_LEFT,
                roomId = roomId,
                targetDeviceId = profile.deviceId,
            ),
            summary = "${profile.username} left the room",
        )
        broadcastEnvelopeToRoomMembers(roomId, profile.deviceId, env)
        db.roomDao().deleteRoom(roomId)
        db.messageDao().deleteConversationMessages(roomId)
        refreshCachedPublicRooms()
        return ActionResult.Success("Left ${room.name}")
    }

    suspend fun closeRoom(roomId: String): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val room = db.roomDao().getRoom(roomId) ?: return ActionResult.Failure("Room not found")
        if (room.adminDeviceId != profile.deviceId) {
            return ActionResult.Failure("Only the room administrator can close this room")
        }
        val env = recordSignedRoomEvent(
            profile = profile,
            roomId = roomId,
            payload = RoomEventPayload(
                eventType = ZeroSignalProtocol.EVENT_ROOM_CLOSED,
                roomId = roomId,
            ),
            summary = "${profile.username} closed the room",
        )
        broadcastEnvelopeToRoomMembers(roomId, profile.deviceId, env)
        db.roomDao().closeRoom(roomId, System.currentTimeMillis())
        refreshCachedPublicRooms()
        return ActionResult.Success("Room \"${room.name}\" closed")
    }

    // ==================== INVITATIONS + REAL ROOM KEY GRANT ====================

    suspend fun sendRoomInvitation(roomId: String, peer: NearbyPeer): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val room = db.roomDao().getRoom(roomId) ?: return ActionResult.Failure("Room not found")
        if (room.isClosed) return ActionResult.Failure("Cannot invite users to a closed room")
        if (room.adminDeviceId != profile.deviceId && room.invitePolicy == "ADMIN_ONLY") {
            return ActionResult.Failure("Only the room administrator can invite members")
        }
        if (db.blockedUserDao().isBlocked(peer.deviceId)) {
            return ActionResult.Failure("Unblock this user before inviting them")
        }
        if (db.roomMemberDao().getMember(roomId, peer.deviceId) != null) {
            return ActionResult.Failure("${peer.displayName} is already a member")
        }
        if (db.invitationDao().countPendingForUser(roomId, peer.deviceId) > 0) {
            return ActionResult.Failure("Pending invitation already sent to ${peer.displayName}")
        }

        val now = System.currentTimeMillis()
        val expiresAt = now + ZeroSignalProtocol.DEFAULT_INVITE_TTL_MS
        val invitationId = "inv-${UUID.randomUUID()}"
        val payload = InvitePayload(
            invitationId = invitationId,
            roomId = room.roomId,
            roomName = room.name,
            roomDescription = room.description,
            roomAvatarId = room.avatarId,
            inviterUsername = profile.username,
            inviteeDeviceId = peer.deviceId,
            expiresAt = expiresAt,
        )
        val envelope = signEnvelope(
            type = ZeroSignalProtocol.TYPE_INVITE,
            eventId = invitationId,
            recipientDeviceId = peer.deviceId,
            roomId = room.roomId,
            payloadJson = inviteAdapter.toJson(payload),
            profile = profile,
        )

        val entity = InvitationEntity(
            invitationId = invitationId,
            roomId = room.roomId,
            roomName = room.name,
            roomDescription = room.description,
            roomAvatarId = room.avatarId,
            inviterDeviceId = profile.deviceId,
            inviterUsername = profile.username,
            inviterPublicKeyBase64 = profile.publicKeyBase64,
            inviteeDeviceId = peer.deviceId,
            inviteeUsername = peer.displayName,
            direction = "OUTGOING",
            status = STATUS_PENDING,
            signatureBase64 = envelope.signature,
            createdAt = now,
            expiresAt = expiresAt,
        )

        val transmitted = transport.sendEnvelope(peer.deviceId, envelope)
        if (!transmitted) {
            return ActionResult.Failure(
                "${peer.displayName} is currently unreachable over Bluetooth. Stay in range with both devices connected and try again.",
            )
        }
        db.invitationDao().insertIgnore(entity)
        recordSignedRoomEvent(
            profile = profile,
            roomId = roomId,
            payload = RoomEventPayload(
                eventType = ZeroSignalProtocol.EVENT_INVITE_SENT,
                roomId = roomId,
                targetDeviceId = peer.deviceId,
            ),
            summary = "${profile.username} invited ${peer.displayName}",
        )
        return ActionResult.Success("Invitation sent to ${peer.displayName}")
    }

    suspend fun respondToInvitation(invitationId: String, accept: Boolean): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val inv = db.invitationDao().getInvitation(invitationId)
            ?: return ActionResult.Failure("Invitation not found")
        if (inv.status != STATUS_PENDING) {
            return ActionResult.Failure("Invitation is already ${inv.status.lowercase()}")
        }
        val now = System.currentTimeMillis()
        if (inv.expiresAt < now) {
            db.invitationDao().updateStatus(invitationId, STATUS_EXPIRED, now)
            return ActionResult.Failure("Invitation has expired")
        }

        val responsePayload = InviteResponsePayload(
            invitationId = inv.invitationId,
            roomId = inv.roomId,
            accepted = accept,
            responderUsername = profile.username,
            responderAvatarId = profile.avatarId,
            responderPublicKey = profile.publicKeyBase64,
            responderEcdhPublicKey = SessionCipher.exportPublicKeyBase64(localEcdhPair),
        )
        val env = signEnvelope(
            type = ZeroSignalProtocol.TYPE_INVITE_RESPONSE,
            eventId = UUID.randomUUID().toString(),
            recipientDeviceId = inv.inviterDeviceId,
            roomId = inv.roomId,
            payloadJson = inviteResponseAdapter.toJson(responsePayload),
            profile = profile,
        )

        val transmitted = transport.sendEnvelope(inv.inviterDeviceId, env)
        val newStatus = if (accept) STATUS_ACCEPTED else STATUS_DECLINED
        db.invitationDao().updateStatus(invitationId, newStatus, now)

        if (accept) {
            // Temporary sealed slot until the inviter delivers the real ECDH-wrapped ROOM_KEY_GRANT
            val placeholderKey = crypto.sealLocalSecret(SessionCipher.generateRoomKey())
            db.roomDao().upsert(
                RoomEntity(
                    roomId = inv.roomId,
                    name = inv.roomName,
                    description = inv.roomDescription,
                    avatarId = inv.roomAvatarId,
                    creatorDeviceId = inv.inviterDeviceId,
                    adminDeviceId = inv.inviterDeviceId,
                    sealedRoomKeyBase64 = placeholderKey,
                    createdAt = inv.createdAt,
                    updatedAt = now,
                ),
            )
            db.roomMemberDao().upsert(
                RoomMemberEntity(
                    roomId = inv.roomId,
                    deviceId = inv.inviterDeviceId,
                    username = inv.inviterUsername,
                    avatarId = "avatar_signal_cyan",
                    publicKeyBase64 = inv.inviterPublicKeyBase64,
                    role = ROLE_ADMIN,
                    joinedAt = inv.createdAt,
                ),
            )
            db.roomMemberDao().upsert(
                RoomMemberEntity(
                    roomId = inv.roomId,
                    deviceId = profile.deviceId,
                    username = profile.username,
                    avatarId = profile.avatarId,
                    publicKeyBase64 = profile.publicKeyBase64,
                    role = ROLE_MEMBER,
                    joinedAt = now,
                ),
            )
        }

        return if (transmitted) {
            ActionResult.Success(if (accept) "Joined ${inv.roomName} · awaiting encrypted room key" else "Invitation declined")
        } else {
            ActionResult.Failure("Saved locally, but ${inv.inviterUsername} is currently unreachable over Bluetooth")
        }
    }

    suspend fun cancelOutgoingInvitation(invitationId: String): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val inv = db.invitationDao().getInvitation(invitationId)
            ?: return ActionResult.Failure("Invitation not found")
        if (inv.direction != "OUTGOING" || inv.status != STATUS_PENDING) {
            return ActionResult.Failure("Only pending outgoing invitations can be cancelled")
        }
        db.invitationDao().updateStatus(invitationId, STATUS_CANCELLED, System.currentTimeMillis())
        val env = recordSignedRoomEvent(
            profile = profile,
            roomId = inv.roomId,
            payload = RoomEventPayload(
                eventType = ZeroSignalProtocol.EVENT_INVITE_CANCELLED,
                roomId = inv.roomId,
                targetDeviceId = inv.inviteeDeviceId,
            ),
            summary = "${profile.username} cancelled invitation to ${inv.inviteeUsername}",
        )
        transport.sendEnvelope(inv.inviteeDeviceId, env)
        return ActionResult.Success("Invitation cancelled")
    }

    // ==================== MESSAGING (REAL TRANSPORT + MESH RELAY) ====================

    suspend fun sendRoomMessage(roomId: String, plaintext: String): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val room = db.roomDao().getRoom(roomId) ?: return ActionResult.Failure("Room not found")
        if (room.isClosed) return ActionResult.Failure("Room is closed")
        val text = plaintext.trim()
        if (text.isEmpty()) return ActionResult.Failure("Message cannot be empty")

        val now = System.currentTimeMillis()
        val messageId = "msg-${UUID.randomUUID()}"
        val roomKey = crypto.unsealLocalSecret(room.sealedRoomKeyBase64)
            ?: return ActionResult.Failure("Room encryption key unavailable")
        val sealed = SessionCipher.encryptAesGcm(
            key = roomKey,
            plaintext = text.toByteArray(Charsets.UTF_8),
            aad = roomId.toByteArray(Charsets.UTF_8),
        )
        val payload = EncryptedMessagePayload(
            messageId = messageId,
            senderUsername = profile.username,
            senderAvatarId = profile.avatarId,
            ivBase64 = sealed.ivBase64,
            ciphertextBase64 = sealed.ciphertextBase64,
        )
        val envelope = signEnvelope(
            type = ZeroSignalProtocol.TYPE_ROOM_MESSAGE,
            eventId = messageId,
            recipientDeviceId = null,
            roomId = roomId,
            payloadJson = encryptedMsgAdapter.toJson(payload),
            profile = profile,
            ttl = ZeroSignalProtocol.DEFAULT_MESH_TTL,
        )

        val recipients = db.roomMemberDao().getMembers(roomId).filter { it.deviceId != profile.deviceId }
        val messageEntity = MessageEntity(
            messageId = messageId,
            conversationId = roomId,
            conversationType = "ROOM",
            roomId = roomId,
            senderDeviceId = profile.deviceId,
            senderUsername = profile.username,
            senderAvatarId = profile.avatarId,
            content = text,
            timestamp = now,
            status = MSG_SENDING,
            direction = "OUTGOING",
            isEncrypted = true,
            signatureBase64 = envelope.signature,
        )
        db.messageDao().insertIgnore(messageEntity)
        db.roomDao().updateLastMessage(roomId, "${profile.username}: $text", now, unreadDelta = 0)

        if (recipients.isEmpty()) {
            db.messageDao().updateStatus(
                messageId,
                MSG_FAILED,
                0,
                "No other members in room yet. Stored locally — invite nearby peers to transmit.",
            )
            return ActionResult.Failure("No other room members to transmit to yet. Stored locally.")
        }

        // Queue into mesh store-and-forward buffer & flood across nearby relays too
        storePacketForForwarding(envelope)
        val floodedCount = transport.broadcastEnvelope(envelope, excludeDeviceId = profile.deviceId)
        return if (floodedCount > 0) {
            db.messageDao().updateStatus(messageId, MSG_SENT, 0, null)
            ActionResult.Success("Transmitted to $floodedCount mesh node(s)")
        } else {
            db.messageDao().updateStatus(
                messageId,
                MSG_FAILED,
                0,
                "No mesh nodes reachable over Bluetooth. Saved for relay/retry.",
            )
            ActionResult.Failure("Recipients unreachable over Bluetooth")
        }
    }

    suspend fun startOrOpenDirectChat(peer: NearbyPeer): DirectConversationEntity {
        val existing = db.directConversationDao().getConversation(peer.deviceId)
        if (existing != null) return existing
        val entity = DirectConversationEntity(
            peerDeviceId = peer.deviceId,
            peerUsername = peer.displayName,
            peerAvatarId = peer.avatarId,
            peerPublicKeyBase64 = peer.publicKeyBase64.orEmpty(),
            peerPlatform = peer.platform,
            lastMessageTimestamp = System.currentTimeMillis(),
            isBlocked = peer.isBlocked,
        )
        db.directConversationDao().upsert(entity)
        return entity
    }

    suspend fun sendDirectMessage(peerDeviceId: String, plaintext: String): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        if (db.blockedUserDao().isBlocked(peerDeviceId)) {
            return ActionResult.Failure("Unblock this user before sending messages")
        }
        val text = plaintext.trim()
        if (text.isEmpty()) return ActionResult.Failure("Message cannot be empty")
        val peer = nearbyPeersFlow.value.firstOrNull { it.deviceId == peerDeviceId }
        val conv = db.directConversationDao().getConversation(peerDeviceId)
            ?: return ActionResult.Failure("Conversation not found")

        val now = System.currentTimeMillis()
        val messageId = "dm-${UUID.randomUUID()}"

        val messageEntity = MessageEntity(
            messageId = messageId,
            conversationId = peerDeviceId,
            conversationType = "DIRECT",
            peerDeviceId = peerDeviceId,
            senderDeviceId = profile.deviceId,
            senderUsername = profile.username,
            senderAvatarId = profile.avatarId,
            content = text,
            timestamp = now,
            status = MSG_SENDING,
            direction = "OUTGOING",
            isEncrypted = true,
        )
        db.messageDao().insertIgnore(messageEntity)
        db.directConversationDao().upsert(conv.copy(lastMessagePreview = text, lastMessageTimestamp = now))

        val peerEcdhKey = peer?.ecdhPublicKeyBase64
        if (peer == null || peerEcdhKey.isNullOrBlank()) {
            db.messageDao().updateStatus(
                messageId,
                MSG_FAILED,
                0,
                "Peer not connected over Bluetooth (ECDH session key unavailable). Saved locally for retry.",
            )
            return ActionResult.Failure("Peer unreachable over Bluetooth")
        }

        val sessionKey = SessionCipher.deriveSharedSessionKey(localEcdhPair, peerEcdhKey)
        val sealed = SessionCipher.encryptAesGcm(
            key = sessionKey,
            plaintext = text.toByteArray(Charsets.UTF_8),
            aad = peerDeviceId.toByteArray(Charsets.UTF_8),
        )
        val payload = EncryptedMessagePayload(
            messageId = messageId,
            senderUsername = profile.username,
            senderAvatarId = profile.avatarId,
            ivBase64 = sealed.ivBase64,
            ciphertextBase64 = sealed.ciphertextBase64,
            ephemeralPublicKeyBase64 = SessionCipher.exportPublicKeyBase64(localEcdhPair),
        )
        val envelope = signEnvelope(
            type = ZeroSignalProtocol.TYPE_DIRECT_MESSAGE,
            eventId = messageId,
            recipientDeviceId = peerDeviceId,
            roomId = null,
            payloadJson = encryptedMsgAdapter.toJson(payload),
            profile = profile,
            ttl = ZeroSignalProtocol.DEFAULT_MESH_TTL,
        )

        storePacketForForwarding(envelope)
        val directOk = transport.sendEnvelope(peerDeviceId, envelope)
        val relayedOk = if (!directOk) transport.broadcastEnvelope(envelope, excludeDeviceId = profile.deviceId) > 0 else true
        return if (relayedOk) {
            db.messageDao().updateStatus(messageId, MSG_SENT, 0, null)
            ActionResult.Success(if (directOk) "Encrypted message transmitted" else "Sent via nearby mesh relay")
        } else {
            db.messageDao().updateStatus(
                messageId,
                MSG_FAILED,
                0,
                "Bluetooth transmission failed. Tap Retry when peer is in range.",
            )
            ActionResult.Failure("Bluetooth transmission failed")
        }
    }

    suspend fun retryMessage(messageId: String): ActionResult {
        val msg = db.messageDao().getMessage(messageId)
            ?: return ActionResult.Failure("Message not found")
        db.messageDao().markRetrying(messageId)
        return if (msg.conversationType == "ROOM" && msg.roomId != null) {
            sendRoomMessageRetry(msg)
        } else if (msg.peerDeviceId != null) {
            sendDirectMessageRetry(msg)
        } else {
            ActionResult.Failure("Invalid message target")
        }
    }

    private suspend fun sendRoomMessageRetry(msg: MessageEntity): ActionResult {
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val roomId = msg.roomId ?: return ActionResult.Failure("Missing room")
        val room = db.roomDao().getRoom(roomId) ?: return ActionResult.Failure("Room not found")
        val roomKey = crypto.unsealLocalSecret(room.sealedRoomKeyBase64)
            ?: return ActionResult.Failure("Room key unavailable")
        val sealed = SessionCipher.encryptAesGcm(
            roomKey,
            msg.content.toByteArray(Charsets.UTF_8),
            roomId.toByteArray(Charsets.UTF_8),
        )
        val payload = EncryptedMessagePayload(
            messageId = msg.messageId,
            senderUsername = profile.username,
            senderAvatarId = profile.avatarId,
            ivBase64 = sealed.ivBase64,
            ciphertextBase64 = sealed.ciphertextBase64,
        )
        val env = signEnvelope(
            type = ZeroSignalProtocol.TYPE_ROOM_MESSAGE,
            eventId = msg.messageId,
            recipientDeviceId = null,
            roomId = roomId,
            payloadJson = encryptedMsgAdapter.toJson(payload),
            profile = profile,
            ttl = ZeroSignalProtocol.DEFAULT_MESH_TTL,
        )
        storePacketForForwarding(env)
        val sent = transport.broadcastEnvelope(env, excludeDeviceId = profile.deviceId)
        return if (sent > 0) {
            db.messageDao().updateStatus(msg.messageId, MSG_SENT, 0, null)
            ActionResult.Success("Retransmitted to $sent mesh node(s)")
        } else {
            db.messageDao().updateStatus(msg.messageId, MSG_FAILED, 0, "No connected mesh nodes reachable")
            ActionResult.Failure("No connected mesh nodes reachable")
        }
    }

    private suspend fun sendDirectMessageRetry(msg: MessageEntity): ActionResult {
        val peerId = msg.peerDeviceId ?: return ActionResult.Failure("Missing peer")
        val peer = nearbyPeersFlow.value.firstOrNull { it.deviceId == peerId }
        val ecdhKey = peer?.ecdhPublicKeyBase64
        if (peer == null || ecdhKey.isNullOrBlank()) {
            db.messageDao().updateStatus(msg.messageId, MSG_FAILED, 0, "Peer still out of Bluetooth range")
            return ActionResult.Failure("Peer out of Bluetooth range")
        }
        val profile = db.userProfileDao().getProfile() ?: return ActionResult.Failure("Profile missing")
        val sessionKey = SessionCipher.deriveSharedSessionKey(localEcdhPair, ecdhKey)
        val sealed = SessionCipher.encryptAesGcm(
            sessionKey,
            msg.content.toByteArray(Charsets.UTF_8),
            peerId.toByteArray(Charsets.UTF_8),
        )
        val payload = EncryptedMessagePayload(
            messageId = msg.messageId,
            senderUsername = profile.username,
            senderAvatarId = profile.avatarId,
            ivBase64 = sealed.ivBase64,
            ciphertextBase64 = sealed.ciphertextBase64,
            ephemeralPublicKeyBase64 = SessionCipher.exportPublicKeyBase64(localEcdhPair),
        )
        val env = signEnvelope(
            type = ZeroSignalProtocol.TYPE_DIRECT_MESSAGE,
            eventId = msg.messageId,
            recipientDeviceId = peerId,
            roomId = null,
            payloadJson = encryptedMsgAdapter.toJson(payload),
            profile = profile,
            ttl = ZeroSignalProtocol.DEFAULT_MESH_TTL,
        )
        storePacketForForwarding(env)
        return if (transport.sendEnvelope(peerId, env)) {
            db.messageDao().updateStatus(msg.messageId, MSG_SENT, 0, null)
            ActionResult.Success("Message transmitted")
        } else {
            db.messageDao().updateStatus(msg.messageId, MSG_FAILED, 0, "Transmission failed")
            ActionResult.Failure("Transmission failed")
        }
    }

    suspend fun markRoomRead(roomId: String) = db.roomDao().clearUnread(roomId)
    suspend fun markDirectRead(peerDeviceId: String) = db.directConversationDao().clearUnread(peerDeviceId)

    suspend fun deleteDirectConversation(peerDeviceId: String) {
        db.messageDao().deleteConversationMessages(peerDeviceId)
        db.directConversationDao().deleteConversation(peerDeviceId)
    }

    suspend fun blockUser(deviceId: String, username: String, reason: String = "Blocked by user") {
        db.blockedUserDao().block(BlockedUserEntity(deviceId = deviceId, username = username, reason = reason))
        db.directConversationDao().setBlocked(deviceId, true)
        transport.markPeerBlocked(deviceId, true)
    }

    suspend fun unblockUser(deviceId: String) {
        db.blockedUserDao().unblock(deviceId)
        db.directConversationDao().setBlocked(deviceId, false)
        transport.markPeerBlocked(deviceId, false)
    }

    suspend fun wipeAllLocalData() {
        db.messageDao().clear()
        db.meshBroadcastDao().clear()
        db.meshPacketDao().clear()
        db.directConversationDao().clear()
        db.invitationDao().clear()
        db.roomEventDao().clear()
        db.roomMemberDao().clear()
        db.roomDao().clear()
        db.blockedUserDao().clear()
        db.syncRecordDao().clear()
        cachedPublicRooms = emptyList()
    }

    suspend fun emergencyPanicWipe() {
        MeshForegroundService.stop(context)
        transport.stopAll()
        wipeAllLocalData()
    }

    // ==================== INCOMING ENVELOPE & MULTI-HOP RELAY ENGINE ====================

    private suspend fun handleIncomingEnvelope(envelope: ProtocolEnvelope, fromAddress: String) {
        val profile = db.userProfileDao().getProfile() ?: return
        val derivedId = try {
            CryptoIdentityManager.deriveDeviceIdFromPublicKey(envelope.senderPublicKey)
        } catch (_: Exception) {
            return
        }
        if (derivedId != envelope.senderDeviceId) return

        // Verify immutable canonical signature (TTL & hopCount excluded so relays preserve auth!)
        val signable = ZeroSignalProtocol.canonicalSignableBytes(
            version = envelope.version,
            type = envelope.type,
            eventId = envelope.eventId,
            senderDeviceId = envelope.senderDeviceId,
            recipientDeviceId = envelope.recipientDeviceId,
            roomId = envelope.roomId,
            timestamp = envelope.timestamp,
            payloadJson = envelope.payloadJson,
        )
        if (!crypto.verify(envelope.senderPublicKey, signable, envelope.signature)) return

        if (db.blockedUserDao().isBlocked(envelope.senderDeviceId)) return

        when (envelope.type) {
            ZeroSignalProtocol.TYPE_HELLO -> transport.registerHelloIdentity(envelope, fromAddress)
            ZeroSignalProtocol.TYPE_INVITE -> handleIncomingInvite(envelope, profile)
            ZeroSignalProtocol.TYPE_INVITE_RESPONSE -> handleIncomingInviteResponse(envelope, profile)
            ZeroSignalProtocol.TYPE_ROOM_KEY_GRANT -> handleIncomingRoomKeyGrant(envelope, profile)
            ZeroSignalProtocol.TYPE_ROOM_EVENT -> handleIncomingRoomEvent(envelope)
            ZeroSignalProtocol.TYPE_ROOM_MESSAGE -> handleIncomingRoomMessage(envelope, profile)
            ZeroSignalProtocol.TYPE_DIRECT_MESSAGE -> handleIncomingDirectMessage(envelope, profile)
            ZeroSignalProtocol.TYPE_MESH_BROADCAST -> handleIncomingMeshBroadcast(envelope, profile)
            ZeroSignalProtocol.TYPE_ACK -> handleIncomingAck(envelope)
        }

        // Multi-hop mesh forwarding for relayable packet types (explicit user consent check!)
        val relayableTypes = setOf(
            ZeroSignalProtocol.TYPE_MESH_BROADCAST,
            ZeroSignalProtocol.TYPE_ROOM_MESSAGE,
            ZeroSignalProtocol.TYPE_DIRECT_MESSAGE,
            ZeroSignalProtocol.TYPE_ACK,
        )
        val isFinalDirectRecipient =
            envelope.type == ZeroSignalProtocol.TYPE_DIRECT_MESSAGE && envelope.recipientDeviceId == profile.deviceId
        val isFinalAckRecipient =
            envelope.type == ZeroSignalProtocol.TYPE_ACK && envelope.recipientDeviceId == profile.deviceId

        if (cachedMeshRelayEnabled &&
            envelope.type in relayableTypes &&
            !isFinalDirectRecipient &&
            !isFinalAckRecipient
        ) {
            val nextHop = ZeroSignalProtocol.nextHopCopy(envelope) ?: return
            storePacketForForwarding(nextHop)
            val relayedTo = transport.broadcastEnvelope(
                envelope = nextHop,
                excludeAddress = fromAddress,
                excludeDeviceId = envelope.senderDeviceId,
            )
            if (relayedTo > 0) {
                db.meshPacketDao().incrementRelayCount(nextHop.eventId)
                transport.recordRelayedPacket()
            }
        }
    }

    private suspend fun handleIncomingMeshBroadcast(envelope: ProtocolEnvelope, profile: UserProfileEntity) {
        val payload = try { meshBroadcastAdapter.fromJson(envelope.payloadJson) } catch (_: Exception) { null } ?: return
        val inserted = db.meshBroadcastDao().insertIgnore(
            MeshBroadcastEntity(
                messageId = payload.messageId,
                channelTag = payload.channelTag.take(16),
                senderDeviceId = envelope.senderDeviceId,
                senderUsername = payload.senderUsername,
                senderAvatarId = payload.senderAvatarId,
                content = payload.text.take(ZeroSignalProtocol.MAX_BROADCAST_LENGTH),
                hopCount = envelope.hopCount,
                ttl = envelope.ttl,
                timestamp = envelope.timestamp,
                signatureVerified = true,
                direction = "INCOMING",
            ),
        )
        if (inserted != -1L && db.appSettingsDao().getSettings()?.notificationsEnabled != false) {
            notifications.notifyMessage(
                senderName = payload.senderUsername,
                preview = payload.text,
                roomName = "#${payload.channelTag}",
                notificationId = payload.messageId.hashCode(),
            )
        }
    }

    private suspend fun handleIncomingInvite(envelope: ProtocolEnvelope, profile: UserProfileEntity) {
        if (profile.invitePolicy == "BLOCK_ALL") return
        val payload = try { inviteAdapter.fromJson(envelope.payloadJson) } catch (_: Exception) { null } ?: return
        if (payload.inviteeDeviceId != profile.deviceId) return

        val inserted = db.invitationDao().insertIgnore(
            InvitationEntity(
                invitationId = payload.invitationId,
                roomId = payload.roomId,
                roomName = payload.roomName,
                roomDescription = payload.roomDescription,
                roomAvatarId = payload.roomAvatarId,
                inviterDeviceId = envelope.senderDeviceId,
                inviterUsername = payload.inviterUsername,
                inviterPublicKeyBase64 = envelope.senderPublicKey,
                inviteeDeviceId = profile.deviceId,
                inviteeUsername = profile.username,
                direction = "INCOMING",
                status = STATUS_PENDING,
                signatureBase64 = envelope.signature,
                createdAt = envelope.timestamp,
                expiresAt = payload.expiresAt,
            ),
        )
        if (inserted != -1L && db.appSettingsDao().getSettings()?.notificationsEnabled != false) {
            notifications.notifyInvitation(
                roomName = payload.roomName,
                inviterUsername = payload.inviterUsername,
                notificationId = payload.invitationId.hashCode(),
            )
        }
    }

    private suspend fun handleIncomingInviteResponse(envelope: ProtocolEnvelope, profile: UserProfileEntity) {
        val payload = try { inviteResponseAdapter.fromJson(envelope.payloadJson) } catch (_: Exception) { null } ?: return
        val inv = db.invitationDao().getInvitation(payload.invitationId) ?: return
        if (inv.inviteeDeviceId != envelope.senderDeviceId) return

        val newStatus = if (payload.accepted) STATUS_ACCEPTED else STATUS_DECLINED
        db.invitationDao().updateStatus(inv.invitationId, newStatus, envelope.timestamp)

        if (payload.accepted) {
            db.roomMemberDao().upsert(
                RoomMemberEntity(
                    roomId = inv.roomId,
                    deviceId = envelope.senderDeviceId,
                    username = payload.responderUsername,
                    avatarId = payload.responderAvatarId,
                    publicKeyBase64 = payload.responderPublicKey,
                    role = ROLE_MEMBER,
                    joinedAt = envelope.timestamp,
                    lastSeenAt = envelope.timestamp,
                ),
            )
            recordSignedRoomEvent(
                profile = profile,
                roomId = inv.roomId,
                payload = RoomEventPayload(
                    eventType = ZeroSignalProtocol.EVENT_MEMBER_JOINED,
                    roomId = inv.roomId,
                    targetDeviceId = envelope.senderDeviceId,
                    memberUsername = payload.responderUsername,
                    memberAvatarId = payload.responderAvatarId,
                    memberPublicKey = payload.responderPublicKey,
                ),
                summary = "${payload.responderUsername} accepted invitation and joined",
            )

            // CRITICAL v1.3 FIX: Deliver the REAL AES-256-GCM room key encrypted via ECDH P-256!
            val room = db.roomDao().getRoom(inv.roomId) ?: return
            val responderEcdh = payload.responderEcdhPublicKey
                ?: nearbyPeersFlow.value.firstOrNull { it.deviceId == envelope.senderDeviceId }?.ecdhPublicKeyBase64
                ?: return
            val rawRoomKey = crypto.unsealLocalSecret(room.sealedRoomKeyBase64) ?: return
            val pairwiseKey = SessionCipher.deriveSharedSessionKey(
                localEcdhPair = localEcdhPair,
                peerEcdhPublicKeyBase64 = responderEcdh,
                contextInfo = "ZeroSignal-v1-RoomKeyGrant",
            )
            val wrapped = SessionCipher.encryptAesGcm(
                key = pairwiseKey,
                plaintext = rawRoomKey,
                aad = room.roomId.toByteArray(Charsets.UTF_8),
            )
            val grantPayload = RoomKeyGrantPayload(
                roomId = room.roomId,
                ivBase64 = wrapped.ivBase64,
                encryptedRoomKeyBase64 = wrapped.ciphertextBase64,
                senderEcdhPublicKeyBase64 = SessionCipher.exportPublicKeyBase64(localEcdhPair),
            )
            val grantEnv = signEnvelope(
                type = ZeroSignalProtocol.TYPE_ROOM_KEY_GRANT,
                eventId = "rk-${UUID.randomUUID()}",
                recipientDeviceId = envelope.senderDeviceId,
                roomId = room.roomId,
                payloadJson = roomKeyGrantAdapter.toJson(grantPayload),
                profile = profile,
            )
            transport.sendEnvelope(envelope.senderDeviceId, grantEnv)
        }
    }

    private suspend fun handleIncomingRoomKeyGrant(envelope: ProtocolEnvelope, profile: UserProfileEntity) {
        if (envelope.recipientDeviceId != profile.deviceId) return
        val payload = try { roomKeyGrantAdapter.fromJson(envelope.payloadJson) } catch (_: Exception) { null } ?: return
        val room = db.roomDao().getRoom(payload.roomId) ?: return
        // Strictly accept room keys only from the authenticated room administrator!
        if (envelope.senderDeviceId != room.adminDeviceId) return

        val pairwiseKey = SessionCipher.deriveSharedSessionKey(
            localEcdhPair = localEcdhPair,
            peerEcdhPublicKeyBase64 = payload.senderEcdhPublicKeyBase64,
            contextInfo = "ZeroSignal-v1-RoomKeyGrant",
        )
        val rawRoomKey = SessionCipher.decryptAesGcm(
            key = pairwiseKey,
            ivBase64 = payload.ivBase64,
            ciphertextBase64 = payload.encryptedRoomKeyBase64,
            aad = room.roomId.toByteArray(Charsets.UTF_8),
        ) ?: return
        val sealed = crypto.sealLocalSecret(rawRoomKey)
        db.roomDao().upsert(room.copy(sealedRoomKeyBase64 = sealed, updatedAt = System.currentTimeMillis()))
    }

    private suspend fun handleIncomingRoomEvent(envelope: ProtocolEnvelope) {
        val payload = try { roomEventAdapter.fromJson(envelope.payloadJson) } catch (_: Exception) { null } ?: return
        val room = db.roomDao().getRoom(payload.roomId) ?: return

        val adminOnly = setOf(
            ZeroSignalProtocol.EVENT_ROOM_UPDATED,
            ZeroSignalProtocol.EVENT_MEMBER_REMOVED,
            ZeroSignalProtocol.EVENT_ADMIN_TRANSFERRED,
            ZeroSignalProtocol.EVENT_ROOM_CLOSED,
            ZeroSignalProtocol.EVENT_INVITE_CANCELLED,
        )
        if (payload.eventType in adminOnly && envelope.senderDeviceId != room.adminDeviceId) {
            return
        }

        when (payload.eventType) {
            ZeroSignalProtocol.EVENT_ROOM_UPDATED -> {
                db.roomDao().upsert(
                    room.copy(
                        name = payload.roomName ?: room.name,
                        description = payload.roomDescription ?: room.description,
                        isPublicDiscoverable = payload.isPublicDiscoverable ?: room.isPublicDiscoverable,
                        updatedAt = envelope.timestamp,
                    ),
                )
            }
            ZeroSignalProtocol.EVENT_MEMBER_REMOVED,
            ZeroSignalProtocol.EVENT_MEMBER_LEFT -> {
                payload.targetDeviceId?.let { db.roomMemberDao().removeMember(room.roomId, it) }
            }
            ZeroSignalProtocol.EVENT_ADMIN_TRANSFERRED -> {
                val newAdmin = payload.newAdminDeviceId ?: return
                db.roomDao().upsert(room.copy(adminDeviceId = newAdmin, updatedAt = envelope.timestamp))
                db.roomMemberDao().updateRole(room.roomId, room.adminDeviceId, ROLE_MEMBER)
                db.roomMemberDao().updateRole(room.roomId, newAdmin, ROLE_ADMIN)
            }
            ZeroSignalProtocol.EVENT_ROOM_CLOSED -> {
                db.roomDao().closeRoom(room.roomId, envelope.timestamp)
            }
            ZeroSignalProtocol.EVENT_INVITE_CANCELLED -> {
                db.invitationDao().observeInvitationsForRoom(room.roomId).first()
                    .filter { it.status == STATUS_PENDING && it.inviterDeviceId == envelope.senderDeviceId }
                    .forEach { db.invitationDao().updateStatus(it.invitationId, STATUS_CANCELLED, envelope.timestamp) }
            }
        }

        db.roomEventDao().insertIgnore(
            RoomEventEntity(
                eventId = envelope.eventId,
                roomId = payload.roomId,
                eventType = payload.eventType,
                actorDeviceId = envelope.senderDeviceId,
                targetDeviceId = payload.targetDeviceId,
                summary = "Verified event: ${payload.eventType}",
                payloadJson = envelope.payloadJson,
                signatureBase64 = envelope.signature,
                signatureVerified = true,
                timestamp = envelope.timestamp,
            ),
        )
    }

    private suspend fun handleIncomingRoomMessage(envelope: ProtocolEnvelope, profile: UserProfileEntity) {
        val roomId = envelope.roomId ?: return
        val room = db.roomDao().getRoom(roomId) ?: return
        val member = db.roomMemberDao().getMember(roomId, envelope.senderDeviceId) ?: return
        val payload = try { encryptedMsgAdapter.fromJson(envelope.payloadJson) } catch (_: Exception) { null } ?: return

        val roomKey = crypto.unsealLocalSecret(room.sealedRoomKeyBase64) ?: return
        val plainBytes = SessionCipher.decryptAesGcm(
            roomKey,
            payload.ivBase64,
            payload.ciphertextBase64,
            roomId.toByteArray(Charsets.UTF_8),
        ) ?: return
        val plaintext = String(plainBytes, Charsets.UTF_8)

        val inserted = db.messageDao().insertIgnore(
            MessageEntity(
                messageId = payload.messageId,
                conversationId = roomId,
                conversationType = "ROOM",
                roomId = roomId,
                senderDeviceId = envelope.senderDeviceId,
                senderUsername = member.username,
                senderAvatarId = member.avatarId,
                content = plaintext,
                timestamp = envelope.timestamp,
                status = MSG_DELIVERED,
                direction = "INCOMING",
                isEncrypted = true,
                signatureBase64 = envelope.signature,
            ),
        )
        if (inserted != -1L) {
            db.roomDao().updateLastMessage(roomId, "${member.username}: $plaintext", envelope.timestamp, unreadDelta = 1)
            sendAck(envelope.senderDeviceId, payload.messageId, roomId, profile)
            if (db.appSettingsDao().getSettings()?.notificationsEnabled != false) {
                notifications.notifyMessage(member.username, plaintext, room.name, payload.messageId.hashCode())
            }
        }
    }

    private suspend fun handleIncomingDirectMessage(envelope: ProtocolEnvelope, profile: UserProfileEntity) {
        if (envelope.recipientDeviceId != profile.deviceId) return
        val payload = try { encryptedMsgAdapter.fromJson(envelope.payloadJson) } catch (_: Exception) { null } ?: return
        val peerEcdh = payload.ephemeralPublicKeyBase64 ?: return
        val sessionKey = SessionCipher.deriveSharedSessionKey(localEcdhPair, peerEcdh)
        val plainBytes = SessionCipher.decryptAesGcm(
            sessionKey,
            payload.ivBase64,
            payload.ciphertextBase64,
            profile.deviceId.toByteArray(Charsets.UTF_8),
        ) ?: return
        val plaintext = String(plainBytes, Charsets.UTF_8)

        val inserted = db.messageDao().insertIgnore(
            MessageEntity(
                messageId = payload.messageId,
                conversationId = envelope.senderDeviceId,
                conversationType = "DIRECT",
                peerDeviceId = envelope.senderDeviceId,
                senderDeviceId = envelope.senderDeviceId,
                senderUsername = payload.senderUsername,
                senderAvatarId = payload.senderAvatarId,
                content = plaintext,
                timestamp = envelope.timestamp,
                status = MSG_DELIVERED,
                direction = "INCOMING",
                isEncrypted = true,
                signatureBase64 = envelope.signature,
            ),
        )
        if (inserted != -1L) {
            val existing = db.directConversationDao().getConversation(envelope.senderDeviceId)
            db.directConversationDao().upsert(
                DirectConversationEntity(
                    peerDeviceId = envelope.senderDeviceId,
                    peerUsername = payload.senderUsername,
                    peerAvatarId = payload.senderAvatarId,
                    peerPublicKeyBase64 = envelope.senderPublicKey,
                    lastMessagePreview = plaintext,
                    lastMessageTimestamp = envelope.timestamp,
                    unreadCount = (existing?.unreadCount ?: 0) + 1,
                ),
            )
            sendAck(envelope.senderDeviceId, payload.messageId, null, profile)
            if (db.appSettingsDao().getSettings()?.notificationsEnabled != false) {
                notifications.notifyMessage(payload.senderUsername, plaintext, null, payload.messageId.hashCode())
            }
        }
    }

    private suspend fun handleIncomingAck(envelope: ProtocolEnvelope) {
        val ack = try { ackAdapter.fromJson(envelope.payloadJson) } catch (_: Exception) { null } ?: return
        val msg = db.messageDao().getMessage(ack.acknowledgedEventId) ?: return
        db.messageDao().updateStatus(
            messageId = msg.messageId,
            status = MSG_DELIVERED,
            ackCount = msg.ackCount + 1,
            failureReason = null,
        )
    }

    private suspend fun sendAck(targetDeviceId: String, eventId: String, roomId: String?, profile: UserProfileEntity) {
        val ack = AckPayload(
            acknowledgedEventId = eventId,
            status = MSG_DELIVERED,
            receiverDeviceId = profile.deviceId,
        )
        val env = signEnvelope(
            type = ZeroSignalProtocol.TYPE_ACK,
            eventId = UUID.randomUUID().toString(),
            recipientDeviceId = targetDeviceId,
            roomId = roomId,
            payloadJson = ackAdapter.toJson(ack),
            profile = profile,
            ttl = ZeroSignalProtocol.DEFAULT_MESH_TTL,
        )
        storePacketForForwarding(env)
        if (!transport.sendEnvelope(targetDeviceId, env)) {
            transport.broadcastEnvelope(env, excludeDeviceId = profile.deviceId)
        }
    }

    private suspend fun storePacketForForwarding(envelope: ProtocolEnvelope) {
        val now = System.currentTimeMillis()
        db.meshPacketDao().pruneExpired(now)
        db.meshPacketDao().insertIgnore(
            MeshPacketEntity(
                eventId = envelope.eventId,
                packetType = envelope.type,
                recipientDeviceId = envelope.recipientDeviceId,
                roomId = envelope.roomId,
                envelopeJson = envelopeAdapter.toJson(envelope),
                ttl = envelope.ttl,
                hopCount = envelope.hopCount,
                createdAt = now,
                expiresAt = now + ZeroSignalProtocol.MESH_STORE_TTL_MS,
            ),
        )
    }

    private suspend fun flushBufferedMeshPacketsTo(peerDeviceId: String) {
        if (!cachedMeshRelayEnabled) return
        val now = System.currentTimeMillis()
        val packets = db.meshPacketDao().getActivePackets(now, ZeroSignalProtocol.MAX_MESH_BUFFER_SIZE)
        for (pkt in packets) {
            val env = try { envelopeAdapter.fromJson(pkt.envelopeJson) } catch (_: Exception) { null } ?: continue
            if (env.senderDeviceId == peerDeviceId) continue
            if (transport.sendEnvelope(peerDeviceId, env)) {
                db.meshPacketDao().incrementRelayCount(pkt.eventId)
                transport.recordRelayedPacket()
            }
        }
    }

    private suspend fun recordSignedRoomEvent(
        profile: UserProfileEntity,
        roomId: String,
        payload: RoomEventPayload,
        summary: String,
    ): ProtocolEnvelope {
        val eventId = "evt-${UUID.randomUUID()}"
        val json = roomEventAdapter.toJson(payload)
        val env = signEnvelope(
            type = ZeroSignalProtocol.TYPE_ROOM_EVENT,
            eventId = eventId,
            recipientDeviceId = null,
            roomId = roomId,
            payloadJson = json,
            profile = profile,
        )
        db.roomEventDao().insertIgnore(
            RoomEventEntity(
                eventId = eventId,
                roomId = roomId,
                eventType = payload.eventType,
                actorDeviceId = profile.deviceId,
                targetDeviceId = payload.targetDeviceId,
                summary = summary,
                payloadJson = json,
                signatureBase64 = env.signature,
                signatureVerified = true,
                timestamp = env.timestamp,
            ),
        )
        return env
    }

    private suspend fun broadcastEnvelopeToRoomMembers(
        roomId: String,
        senderDeviceId: String,
        envelope: ProtocolEnvelope,
    ) {
        db.roomMemberDao().getMembers(roomId)
            .filter { it.deviceId != senderDeviceId }
            .forEach { member ->
                transport.sendEnvelope(member.deviceId, envelope)
            }
    }

    private suspend fun refreshCachedPublicRooms() {
        val rooms = db.roomDao().getPublicRooms()
        cachedPublicRooms = rooms.map { room ->
            val count = db.roomMemberDao().getMembers(room.roomId).size
            PublicRoomSummary(
                roomId = room.roomId,
                name = room.name,
                description = room.description,
                avatarId = room.avatarId,
                adminDeviceId = room.adminDeviceId,
                memberCount = count,
            )
        }
    }

    private fun signEnvelope(
        type: String,
        eventId: String,
        recipientDeviceId: String?,
        roomId: String?,
        payloadJson: String,
        profile: UserProfileEntity,
        ttl: Int = ZeroSignalProtocol.DEFAULT_MESH_TTL,
    ): ProtocolEnvelope {
        val timestamp = System.currentTimeMillis()
        val bytes = ZeroSignalProtocol.canonicalSignableBytes(
            version = ZeroSignalProtocol.PROTOCOL_VERSION,
            type = type,
            eventId = eventId,
            senderDeviceId = profile.deviceId,
            recipientDeviceId = recipientDeviceId,
            roomId = roomId,
            timestamp = timestamp,
            payloadJson = payloadJson,
        )
        val sig = crypto.sign(bytes)
        return ProtocolEnvelope(
            version = ZeroSignalProtocol.PROTOCOL_VERSION,
            type = type,
            eventId = eventId,
            senderDeviceId = profile.deviceId,
            senderPublicKey = profile.publicKeyBase64,
            recipientDeviceId = recipientDeviceId,
            roomId = roomId,
            timestamp = timestamp,
            payloadJson = payloadJson,
            signature = sig,
            ttl = ttl,
            hopCount = 0,
        )
    }

    companion object {
        const val ROLE_ADMIN = "ADMIN"
        const val ROLE_MEMBER = "MEMBER"

        const val STATUS_PENDING = "PENDING"
        const val STATUS_ACCEPTED = "ACCEPTED"
        const val STATUS_DECLINED = "DECLINED"
        const val STATUS_EXPIRED = "EXPIRED"
        const val STATUS_CANCELLED = "CANCELLED"

        const val MSG_SENDING = "SENDING"
        const val MSG_SENT = "SENT"
        const val MSG_DELIVERED = "DELIVERED"
        const val MSG_FAILED = "FAILED"
    }
}
