package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppSettingsEntity
import com.example.data.local.BlockedUserEntity
import com.example.data.local.DirectConversationEntity
import com.example.data.local.InvitationEntity
import com.example.data.local.MeshBroadcastEntity
import com.example.data.local.MessageEntity
import com.example.data.local.RoomEntity
import com.example.data.local.RoomEventEntity
import com.example.data.local.RoomMemberEntity
import com.example.data.local.UserProfileEntity
import com.example.data.model.ActionResult
import com.example.data.model.NearbyPeer
import com.example.data.model.RoomListItem
import com.example.data.model.TransportStatus
import com.example.data.repository.ZeroSignalRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ZeroSignalUiState(
    val isLoading: Boolean = true,
    val profile: UserProfileEntity? = null,
    val settings: AppSettingsEntity = AppSettingsEntity(),
    val rooms: List<RoomListItem> = emptyList(),
    val invitations: List<InvitationEntity> = emptyList(),
    val pendingIncomingCount: Int = 0,
    val directConversations: List<DirectConversationEntity> = emptyList(),
    val blockedUsers: List<BlockedUserEntity> = emptyList(),
    val nearbyPeers: List<NearbyPeer> = emptyList(),
    val transportStatus: TransportStatus = TransportStatus(),
    val totalUnreadMessages: Int = 0,
    val meshBroadcasts: List<MeshBroadcastEntity> = emptyList(),
    val bufferedMeshPackets: Int = 0,
)

class ZeroSignalViewModel(
    private val repository: ZeroSignalRepository,
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val baseDataFlow = combine(
        repository.profileFlow,
        repository.settingsFlow,
        repository.roomsFlow,
        repository.allMembersFlow,
        repository.invitationsFlow,
    ) { profile, settings, rooms, members, invitations ->
        BaseData(profile, settings ?: AppSettingsEntity(), rooms, members, invitations)
    }

    private val secondaryDataFlow = combine(
        repository.directConversationsFlow,
        repository.blockedUsersFlow,
        repository.nearbyPeersFlow,
        repository.transportStatusFlow,
    ) { directChats, blocked, peers, status ->
        SecondaryData(directChats, blocked, peers, status)
    }

    private val meshDataFlow = combine(
        repository.meshBroadcastsFlow,
        repository.bufferedPacketsCountFlow,
    ) { broadcasts, bufferedCount ->
        broadcasts to bufferedCount
    }

    val uiState: StateFlow<ZeroSignalUiState> = combine(
        baseDataFlow,
        secondaryDataFlow,
        meshDataFlow,
    ) { base, sec, mesh ->
        val blockedIds = sec.blocked.map { it.deviceId }.toSet()
        val roomItems = base.rooms.map { room ->
            val memberCount = base.members.count { it.roomId == room.roomId }
            val isAdmin = base.profile?.deviceId == room.adminDeviceId
            RoomListItem(room = room, memberCount = memberCount, isAdmin = isAdmin)
        }
        val pendingIncoming = base.invitations.count {
            it.direction == "INCOMING" && it.status == ZeroSignalRepository.STATUS_PENDING
        }
        val unreadRooms = base.rooms.sumOf { it.unreadCount }
        val unreadDirect = sec.directChats.sumOf { it.unreadCount }

        ZeroSignalUiState(
            isLoading = false,
            profile = base.profile,
            settings = base.settings,
            rooms = roomItems,
            invitations = base.invitations,
            pendingIncomingCount = pendingIncoming,
            directConversations = sec.directChats,
            blockedUsers = sec.blocked,
            nearbyPeers = sec.peers.map { it.copy(isBlocked = it.deviceId in blockedIds) },
            transportStatus = sec.status,
            totalUnreadMessages = unreadRooms + unreadDirect,
            meshBroadcasts = mesh.first,
            bufferedMeshPackets = mesh.second,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ZeroSignalUiState(),
    )

    fun observeRoom(roomId: String): Flow<RoomEntity?> = repository.observeRoom(roomId)
    fun observeRoomMembers(roomId: String): Flow<List<RoomMemberEntity>> = repository.observeRoomMembers(roomId)
    fun observeRoomEvents(roomId: String): Flow<List<RoomEventEntity>> = repository.observeRoomEvents(roomId)
    fun observeRoomInvitations(roomId: String): Flow<List<InvitationEntity>> = repository.observeRoomInvitations(roomId)
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> = repository.observeMessages(conversationId)
    fun observeDirectConversation(peerDeviceId: String): Flow<DirectConversationEntity?> = repository.observeDirectConversation(peerDeviceId)

    fun completeOnboarding(
        username: String,
        avatarId: String,
        discoverable: Boolean,
        visibilityMode: String,
        invitePolicy: String,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.completeOnboarding(username, avatarId, discoverable, visibilityMode, invitePolicy)
            onDone()
        }
    }

    fun updateProfile(username: String, avatarId: String) {
        viewModelScope.launch {
            emitResult(repository.updateProfile(username, avatarId))
        }
    }

    fun updatePrivacyPolicies(
        discoverable: Boolean,
        visibilityMode: String,
        invitePolicy: String,
        contactPolicy: String,
    ) {
        viewModelScope.launch {
            repository.updatePrivacyPolicies(discoverable, visibilityMode, invitePolicy, contactPolicy)
            _events.tryEmit("Privacy preferences saved")
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(themeMode = mode) }
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(notificationsEnabled = enabled) }
        }
    }

    fun setDiscoverable(enabled: Boolean) {
        repository.setDiscoverable(enabled)
        _events.tryEmit(if (enabled) "BLE visibility enabled" else "BLE visibility hidden")
    }

    fun refreshDiscovery() {
        viewModelScope.launch {
            _isRefreshing.value = true
            repository.refreshDiscovery()
            _isRefreshing.value = false
        }
    }

    fun createRoom(
        name: String,
        description: String,
        avatarId: String,
        isPublicDiscoverable: Boolean,
        invitePolicy: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            val result = repository.createRoom(name, description, avatarId, isPublicDiscoverable, invitePolicy)
            emitResult(result)
            if (result is ActionResult.Success) onSuccess()
        }
    }

    fun updateRoomDetails(roomId: String, name: String, description: String, isPublic: Boolean) {
        viewModelScope.launch {
            emitResult(repository.updateRoomDetails(roomId, name, description, isPublic))
        }
    }

    fun removeRoomMember(roomId: String, targetDeviceId: String) {
        viewModelScope.launch {
            emitResult(repository.removeRoomMember(roomId, targetDeviceId))
        }
    }

    fun transferRoomAdmin(roomId: String, newAdminDeviceId: String) {
        viewModelScope.launch {
            emitResult(repository.transferRoomAdmin(roomId, newAdminDeviceId))
        }
    }

    fun leaveRoom(roomId: String, onLeft: () -> Unit) {
        viewModelScope.launch {
            val res = repository.leaveRoom(roomId)
            emitResult(res)
            if (res is ActionResult.Success) onLeft()
        }
    }

    fun closeRoom(roomId: String) {
        viewModelScope.launch {
            emitResult(repository.closeRoom(roomId))
        }
    }

    fun sendRoomInvitation(roomId: String, peer: NearbyPeer) {
        viewModelScope.launch {
            emitResult(repository.sendRoomInvitation(roomId, peer))
        }
    }

    fun respondToInvitation(invitationId: String, accept: Boolean) {
        viewModelScope.launch {
            emitResult(repository.respondToInvitation(invitationId, accept))
        }
    }

    fun cancelOutgoingInvitation(invitationId: String) {
        viewModelScope.launch {
            emitResult(repository.cancelOutgoingInvitation(invitationId))
        }
    }

    fun sendRoomMessage(roomId: String, text: String) {
        viewModelScope.launch {
            val res = repository.sendRoomMessage(roomId, text)
            if (res is ActionResult.Failure) {
                _events.tryEmit(res.reason)
            }
        }
    }

    fun startDirectChat(peer: NearbyPeer, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val conv = repository.startOrOpenDirectChat(peer)
            onReady(conv.peerDeviceId)
        }
    }

    fun sendDirectMessage(peerDeviceId: String, text: String) {
        viewModelScope.launch {
            val res = repository.sendDirectMessage(peerDeviceId, text)
            if (res is ActionResult.Failure) {
                _events.tryEmit(res.reason)
            }
        }
    }

    fun retryMessage(messageId: String) {
        viewModelScope.launch {
            emitResult(repository.retryMessage(messageId))
        }
    }

    fun markRoomRead(roomId: String) {
        viewModelScope.launch { repository.markRoomRead(roomId) }
    }

    fun markDirectRead(peerDeviceId: String) {
        viewModelScope.launch { repository.markDirectRead(peerDeviceId) }
    }

    fun deleteDirectConversation(peerDeviceId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteDirectConversation(peerDeviceId)
            _events.tryEmit("Local conversation deleted")
            onDone()
        }
    }

    fun blockUser(deviceId: String, username: String) {
        viewModelScope.launch {
            repository.blockUser(deviceId, username)
            _events.tryEmit("$username blocked")
        }
    }

    fun unblockUser(deviceId: String) {
        viewModelScope.launch {
            repository.unblockUser(deviceId)
            _events.tryEmit("User unblocked")
        }
    }

    fun wipeAllLocalData() {
        viewModelScope.launch {
            repository.wipeAllLocalData()
            _events.tryEmit("Local rooms, chats, and invitations wiped. Device identity kept.")
        }
    }

    fun sendMeshBroadcast(channelTag: String, text: String) {
        viewModelScope.launch {
            emitResult(repository.sendMeshBroadcast(channelTag, text))
        }
    }

    fun setMeshRelayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(meshRelayEnabled = enabled) }
            _events.tryEmit(
                if (enabled) "Multi-hop mesh relay enabled"
                else "Multi-hop mesh relay paused (direct links only)",
            )
        }
    }

    fun setBackgroundMeshService(enabled: Boolean) {
        repository.setBackgroundMeshService(enabled)
        _events.tryEmit(
            if (enabled) "Screen-off mesh service started"
            else "Screen-off mesh service stopped",
        )
    }

    fun emergencyPanicWipe(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.emergencyPanicWipe()
            _events.tryEmit("Emergency wipe complete: radio stopped, mesh buffer & chats erased.")
            onDone()
        }
    }

    fun onPermissionsResult() {
        repository.refreshDiscovery()
    }

    private fun emitResult(result: ActionResult) {
        when (result) {
            is ActionResult.Success -> _events.tryEmit(result.message)
            is ActionResult.Failure -> _events.tryEmit(result.reason)
        }
    }

    private data class BaseData(
        val profile: UserProfileEntity?,
        val settings: AppSettingsEntity,
        val rooms: List<RoomEntity>,
        val members: List<RoomMemberEntity>,
        val invitations: List<InvitationEntity>,
    )

    private data class SecondaryData(
        val directChats: List<DirectConversationEntity>,
        val blocked: List<BlockedUserEntity>,
        val peers: List<NearbyPeer>,
        val status: TransportStatus,
    )

    class Factory(private val repository: ZeroSignalRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ZeroSignalViewModel(repository) as T
        }
    }
}
