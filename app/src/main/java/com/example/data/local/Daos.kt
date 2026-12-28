package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1")
    suspend fun getProfile(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)

    @Query("DELETE FROM user_profile")
    suspend fun clear()
}

@Dao
interface RoomDao {
    @Query("SELECT * FROM rooms ORDER BY CASE WHEN lastMessageTimestamp > 0 THEN lastMessageTimestamp ELSE updatedAt END DESC")
    fun observeRooms(): Flow<List<RoomEntity>>

    @Query("SELECT * FROM rooms WHERE roomId = :roomId")
    fun observeRoom(roomId: String): Flow<RoomEntity?>

    @Query("SELECT * FROM rooms WHERE roomId = :roomId")
    suspend fun getRoom(roomId: String): RoomEntity?

    @Query("SELECT * FROM rooms WHERE isPublicDiscoverable = 1 AND isClosed = 0")
    suspend fun getPublicRooms(): List<RoomEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(room: RoomEntity)

    @Query("UPDATE rooms SET unreadCount = 0 WHERE roomId = :roomId")
    suspend fun clearUnread(roomId: String)

    @Query("UPDATE rooms SET lastMessagePreview = :preview, lastMessageTimestamp = :timestamp, updatedAt = :timestamp, unreadCount = unreadCount + :unreadDelta WHERE roomId = :roomId")
    suspend fun updateLastMessage(roomId: String, preview: String, timestamp: Long, unreadDelta: Int)

    @Query("UPDATE rooms SET isClosed = 1, updatedAt = :timestamp WHERE roomId = :roomId")
    suspend fun closeRoom(roomId: String, timestamp: Long)

    @Query("DELETE FROM rooms WHERE roomId = :roomId")
    suspend fun deleteRoom(roomId: String)

    @Query("DELETE FROM rooms")
    suspend fun clear()
}

@Dao
interface RoomMemberDao {
    @Query("SELECT * FROM room_members WHERE roomId = :roomId ORDER BY CASE WHEN role = 'ADMIN' THEN 0 ELSE 1 END, username ASC")
    fun observeMembers(roomId: String): Flow<List<RoomMemberEntity>>

    @Query("SELECT * FROM room_members")
    fun observeAllMembers(): Flow<List<RoomMemberEntity>>

    @Query("SELECT * FROM room_members WHERE roomId = :roomId")
    suspend fun getMembers(roomId: String): List<RoomMemberEntity>

    @Query("SELECT * FROM room_members WHERE roomId = :roomId AND deviceId = :deviceId")
    suspend fun getMember(roomId: String, deviceId: String): RoomMemberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(member: RoomMemberEntity)

    @Query("UPDATE room_members SET role = :role WHERE roomId = :roomId AND deviceId = :deviceId")
    suspend fun updateRole(roomId: String, deviceId: String, role: String)

    @Query("DELETE FROM room_members WHERE roomId = :roomId AND deviceId = :deviceId")
    suspend fun removeMember(roomId: String, deviceId: String)

    @Query("DELETE FROM room_members WHERE roomId = :roomId")
    suspend fun deleteByRoom(roomId: String)

    @Query("DELETE FROM room_members")
    suspend fun clear()
}

@Dao
interface RoomEventDao {
    @Query("SELECT * FROM room_events WHERE roomId = :roomId ORDER BY timestamp DESC")
    fun observeEvents(roomId: String): Flow<List<RoomEventEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(event: RoomEventEntity)

    @Query("DELETE FROM room_events WHERE roomId = :roomId")
    suspend fun deleteByRoom(roomId: String)

    @Query("DELETE FROM room_events")
    suspend fun clear()
}

@Dao
interface InvitationDao {
    @Query("SELECT * FROM invitations ORDER BY createdAt DESC")
    fun observeInvitations(): Flow<List<InvitationEntity>>

    @Query("SELECT * FROM invitations WHERE roomId = :roomId ORDER BY createdAt DESC")
    fun observeInvitationsForRoom(roomId: String): Flow<List<InvitationEntity>>

    @Query("SELECT * FROM invitations WHERE invitationId = :invitationId")
    suspend fun getInvitation(invitationId: String): InvitationEntity?

    @Query("SELECT COUNT(*) FROM invitations WHERE roomId = :roomId AND inviteeDeviceId = :inviteeDeviceId AND status = 'PENDING'")
    suspend fun countPendingForUser(roomId: String, inviteeDeviceId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(invitation: InvitationEntity): Long

    @Query("UPDATE invitations SET status = :status, respondedAt = :respondedAt WHERE invitationId = :invitationId")
    suspend fun updateStatus(invitationId: String, status: String, respondedAt: Long)

    @Query("UPDATE invitations SET status = 'EXPIRED' WHERE status = 'PENDING' AND expiresAt < :now")
    suspend fun expireOldInvitations(now: Long)

    @Query("DELETE FROM invitations WHERE roomId = :roomId")
    suspend fun deleteByRoom(roomId: String)

    @Query("DELETE FROM invitations")
    suspend fun clear()
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE messageId = :messageId")
    suspend fun getMessage(messageId: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE status IN ('SENDING', 'FAILED') ORDER BY timestamp ASC")
    suspend fun getPendingOutgoing(): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(message: MessageEntity): Long

    @Query("UPDATE messages SET status = :status, ackCount = :ackCount, failureReason = :failureReason WHERE messageId = :messageId")
    suspend fun updateStatus(messageId: String, status: String, ackCount: Int, failureReason: String?)

    @Query("UPDATE messages SET status = 'SENDING', retryCount = retryCount + 1, failureReason = NULL WHERE messageId = :messageId")
    suspend fun markRetrying(messageId: String)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteConversationMessages(conversationId: String)

    @Query("DELETE FROM messages")
    suspend fun clear()
}

@Dao
interface DirectConversationDao {
    @Query("SELECT * FROM direct_conversations ORDER BY lastMessageTimestamp DESC")
    fun observeConversations(): Flow<List<DirectConversationEntity>>

    @Query("SELECT * FROM direct_conversations WHERE peerDeviceId = :peerDeviceId")
    fun observeConversation(peerDeviceId: String): Flow<DirectConversationEntity?>

    @Query("SELECT * FROM direct_conversations WHERE peerDeviceId = :peerDeviceId")
    suspend fun getConversation(peerDeviceId: String): DirectConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(conversation: DirectConversationEntity)

    @Query("UPDATE direct_conversations SET unreadCount = 0 WHERE peerDeviceId = :peerDeviceId")
    suspend fun clearUnread(peerDeviceId: String)

    @Query("UPDATE direct_conversations SET isBlocked = :blocked WHERE peerDeviceId = :peerDeviceId")
    suspend fun setBlocked(peerDeviceId: String, blocked: Boolean)

    @Query("DELETE FROM direct_conversations WHERE peerDeviceId = :peerDeviceId")
    suspend fun deleteConversation(peerDeviceId: String)

    @Query("DELETE FROM direct_conversations")
    suspend fun clear()
}

@Dao
interface BlockedUserDao {
    @Query("SELECT * FROM blocked_users ORDER BY blockedAt DESC")
    fun observeBlockedUsers(): Flow<List<BlockedUserEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM blocked_users WHERE deviceId = :deviceId)")
    suspend fun isBlocked(deviceId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun block(user: BlockedUserEntity)

    @Query("DELETE FROM blocked_users WHERE deviceId = :deviceId")
    suspend fun unblock(deviceId: String)

    @Query("DELETE FROM blocked_users")
    suspend fun clear()
}

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun getSettings(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettingsEntity)
}

@Dao
interface SyncRecordDao {
    @Query("SELECT * FROM sync_records WHERE peerDeviceId = :peerDeviceId AND roomId = :roomId")
    suspend fun getRecord(peerDeviceId: String, roomId: String): SyncRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: SyncRecordEntity)

    @Query("DELETE FROM sync_records")
    suspend fun clear()
}

@Dao
interface MeshBroadcastDao {
    @Query("SELECT * FROM mesh_broadcasts ORDER BY timestamp DESC LIMIT 200")
    fun observeBroadcasts(): Flow<List<MeshBroadcastEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(broadcast: MeshBroadcastEntity): Long

    @Query("DELETE FROM mesh_broadcasts WHERE timestamp < :cutoff")
    suspend fun pruneOlderThan(cutoff: Long)

    @Query("DELETE FROM mesh_broadcasts")
    suspend fun clear()
}

@Dao
interface MeshPacketDao {
    @Query("SELECT * FROM mesh_packets WHERE expiresAt > :now ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getActivePackets(now: Long, limit: Int): List<MeshPacketEntity>

    @Query("SELECT COUNT(*) FROM mesh_packets WHERE expiresAt > :now")
    fun observeActiveCount(now: Long): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(packet: MeshPacketEntity): Long

    @Query("UPDATE mesh_packets SET relayCount = relayCount + 1 WHERE eventId = :eventId")
    suspend fun incrementRelayCount(eventId: String)

    @Query("DELETE FROM mesh_packets WHERE expiresAt <= :now")
    suspend fun pruneExpired(now: Long)

    @Query("DELETE FROM mesh_packets")
    suspend fun clear()
}
