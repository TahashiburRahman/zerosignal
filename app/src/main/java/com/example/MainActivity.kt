package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.CreateRoomScreen
import com.example.ui.screens.DirectChatScreen
import com.example.ui.screens.InvitationsScreen
import com.example.ui.screens.MeshBroadcastScreen
import com.example.ui.screens.NearbyScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.RoomChatScreen
import com.example.ui.screens.RoomDetailScreen
import com.example.ui.screens.RoomsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.ZeroSignalTheme
import com.example.ui.viewmodel.ZeroSignalViewModel

object Routes {
    const val NEARBY = "nearby"
    const val ROOMS = "rooms"
    const val CHATS = "chats"
    const val INVITATIONS = "invitations"
    const val SETTINGS = "settings"
    const val CREATE_ROOM = "create_room"
    const val ROOM_CHAT = "room_chat/{roomId}"
    const val ROOM_DETAIL = "room_detail/{roomId}"
    const val DIRECT_CHAT = "direct_chat/{peerId}"
    const val MESH_BROADCAST = "mesh_broadcast"
    const val PRIVACY_SECURITY = "privacy_security"
    const val ABOUT = "about"

    fun roomChat(roomId: String) = "room_chat/$roomId"
    fun roomDetail(roomId: String) = "room_detail/$roomId"
    fun directChat(peerId: String) = "direct_chat/$peerId"
}

private data class TopTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val topTabs = listOf(
    TopTab(Routes.NEARBY, R.string.nav_nearby, Icons.Rounded.Radar, Icons.Outlined.Radar),
    TopTab(Routes.ROOMS, R.string.nav_rooms, Icons.Rounded.Groups, Icons.Outlined.Groups),
    TopTab(Routes.CHATS, R.string.nav_chats, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    TopTab(Routes.INVITATIONS, R.string.nav_invitations, Icons.Rounded.Mail, Icons.Outlined.MailOutline),
    TopTab(Routes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ZeroSignalApp
        setContent {
            val viewModel: ZeroSignalViewModel = viewModel(
                factory = ZeroSignalViewModel.Factory(app.container.repository),
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            var splashDone by remember { mutableStateOf(false) }

            ZeroSignalTheme(themeMode = uiState.settings.themeMode) {
                when {
                    !splashDone || uiState.isLoading -> {
                        SplashScreen(onFinished = { splashDone = true })
                    }
                    uiState.profile?.onboardingComplete != true -> {
                        OnboardingScreen(
                            onComplete = { username, avatarId, discoverable, visibility, invitePolicy ->
                                viewModel.completeOnboarding(
                                    username = username,
                                    avatarId = avatarId,
                                    discoverable = discoverable,
                                    visibilityMode = visibility,
                                    invitePolicy = invitePolicy,
                                )
                            },
                        )
                    }
                    else -> {
                        ZeroSignalMainApp(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun ZeroSignalMainApp(viewModel: ZeroSignalViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        if (uiState.profile?.discoverable == true) {
            viewModel.refreshDiscovery()
        }
    }

    val isTopTab = topTabs.any { it.route == currentRoute }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (isTopTab && !useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        topTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val badgeCount = when (tab.route) {
                                Routes.INVITATIONS -> uiState.pendingIncomingCount
                                Routes.CHATS -> uiState.directConversations.sumOf { it.unreadCount }
                                Routes.ROOMS -> uiState.rooms.sumOf { it.room.unreadCount }
                                else -> 0
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.NEARBY) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge { Text(badgeCount.toString()) }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isTopTab && useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        topTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.NEARBY) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.NEARBY,
                    ) {
                        composable(Routes.NEARBY) {
                            NearbyScreen(
                                uiState = uiState,
                                onRefresh = { viewModel.refreshDiscovery() },
                                onPermissionsResult = { viewModel.onPermissionsResult() },
                                onToggleDiscoverable = { viewModel.setDiscoverable(it) },
                                onStartDirectChat = { peer ->
                                    viewModel.startDirectChat(peer) { peerId ->
                                        navController.navigate(Routes.directChat(peerId))
                                    }
                                },
                                onInviteToRoom = { roomId, peer ->
                                    viewModel.sendRoomInvitation(roomId, peer)
                                },
                                onBlockPeer = { peer ->
                                    viewModel.blockUser(peer.deviceId, peer.displayName)
                                },
                                onOpenRooms = {
                                    navController.navigate(Routes.ROOMS) { launchSingleTop = true }
                                },
                                onOpenInvites = {
                                    navController.navigate(Routes.INVITATIONS) { launchSingleTop = true }
                                },
                                onOpenMeshBroadcast = {
                                    navController.navigate(Routes.MESH_BROADCAST) { launchSingleTop = true }
                                },
                                onToggleBackgroundService = { enabled ->
                                    viewModel.setBackgroundMeshService(enabled)
                                },
                            )
                        }

                        composable(Routes.MESH_BROADCAST) {
                            MeshBroadcastScreen(
                                broadcasts = uiState.meshBroadcasts,
                                connectedPeerCount = uiState.transportStatus.connectedPeerCount,
                                relayedPacketCount = uiState.transportStatus.relayedPacketCount,
                                bufferedPacketCount = uiState.bufferedMeshPackets,
                                meshRelayEnabled = uiState.settings.meshRelayEnabled,
                                localDeviceId = uiState.profile?.deviceId.orEmpty(),
                                onBack = { navController.popBackStack() },
                                onSendBroadcast = { channelTag, text ->
                                    viewModel.sendMeshBroadcast(channelTag, text)
                                },
                            )
                        }

                        composable(Routes.ROOMS) {
                            RoomsScreen(
                                rooms = uiState.rooms,
                                onOpenRoom = { roomId -> navController.navigate(Routes.roomChat(roomId)) },
                                onCreateRoom = { navController.navigate(Routes.CREATE_ROOM) },
                            )
                        }

                        composable(Routes.CREATE_ROOM) {
                            CreateRoomScreen(
                                onBack = { navController.popBackStack() },
                                onCreate = { name, desc, avatar, isPublic, invitePolicy ->
                                    viewModel.createRoom(name, desc, avatar, isPublic, invitePolicy) {
                                        navController.popBackStack()
                                    }
                                },
                            )
                        }

                        composable(
                            route = Routes.ROOM_CHAT,
                            arguments = listOf(navArgument("roomId") { type = NavType.StringType }),
                        ) { entry ->
                            val roomId = entry.arguments?.getString("roomId").orEmpty()
                            val room by viewModel.observeRoom(roomId).collectAsStateWithLifecycle(initialValue = null)
                            val members by viewModel.observeRoomMembers(roomId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val messages by viewModel.observeMessages(roomId).collectAsStateWithLifecycle(initialValue = emptyList())
                            RoomChatScreen(
                                room = room,
                                members = members,
                                messages = messages,
                                localDeviceId = uiState.profile?.deviceId.orEmpty(),
                                onBack = { navController.popBackStack() },
                                onOpenDetails = { navController.navigate(Routes.roomDetail(roomId)) },
                                onSendMessage = { viewModel.sendRoomMessage(roomId, it) },
                                onRetryMessage = { viewModel.retryMessage(it) },
                                onMarkRead = { viewModel.markRoomRead(roomId) },
                            )
                        }

                        composable(
                            route = Routes.ROOM_DETAIL,
                            arguments = listOf(navArgument("roomId") { type = NavType.StringType }),
                        ) { entry ->
                            val roomId = entry.arguments?.getString("roomId").orEmpty()
                            val room by viewModel.observeRoom(roomId).collectAsStateWithLifecycle(initialValue = null)
                            val members by viewModel.observeRoomMembers(roomId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val events by viewModel.observeRoomEvents(roomId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val invites by viewModel.observeRoomInvitations(roomId).collectAsStateWithLifecycle(initialValue = emptyList())
                            RoomDetailScreen(
                                room = room,
                                members = members,
                                events = events,
                                invitations = invites,
                                nearbyPeers = uiState.nearbyPeers,
                                localDeviceId = uiState.profile?.deviceId.orEmpty(),
                                onBack = { navController.popBackStack() },
                                onInvitePeer = { peer -> viewModel.sendRoomInvitation(roomId, peer) },
                                onCancelInvitation = { viewModel.cancelOutgoingInvitation(it) },
                                onUpdateRoom = { n, d, p -> viewModel.updateRoomDetails(roomId, n, d, p) },
                                onRemoveMember = { viewModel.removeRoomMember(roomId, it) },
                                onTransferAdmin = { viewModel.transferRoomAdmin(roomId, it) },
                                onLeaveRoom = {
                                    viewModel.leaveRoom(roomId) {
                                        navController.popBackStack(Routes.ROOMS, inclusive = false)
                                    }
                                },
                                onCloseRoom = { viewModel.closeRoom(roomId) },
                            )
                        }

                        composable(Routes.CHATS) {
                            ChatsScreen(
                                conversations = uiState.directConversations,
                                onOpenConversation = { peerId -> navController.navigate(Routes.directChat(peerId)) },
                                onGoToNearby = {
                                    navController.navigate(Routes.NEARBY) { launchSingleTop = true }
                                },
                            )
                        }

                        composable(
                            route = Routes.DIRECT_CHAT,
                            arguments = listOf(navArgument("peerId") { type = NavType.StringType }),
                        ) { entry ->
                            val peerId = entry.arguments?.getString("peerId").orEmpty()
                            val conv by viewModel.observeDirectConversation(peerId).collectAsStateWithLifecycle(initialValue = null)
                            val messages by viewModel.observeMessages(peerId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val isConnected = uiState.nearbyPeers.any { it.deviceId == peerId }
                            DirectChatScreen(
                                conversation = conv,
                                messages = messages,
                                localDeviceId = uiState.profile?.deviceId.orEmpty(),
                                isPeerConnected = isConnected,
                                onBack = { navController.popBackStack() },
                                onSendMessage = { viewModel.sendDirectMessage(peerId, it) },
                                onRetryMessage = { viewModel.retryMessage(it) },
                                onBlockUser = {
                                    viewModel.blockUser(peerId, conv?.peerUsername ?: "Peer")
                                },
                                onDeleteHistory = {
                                    viewModel.deleteDirectConversation(peerId) {
                                        navController.popBackStack()
                                    }
                                },
                                onMarkRead = { viewModel.markDirectRead(peerId) },
                            )
                        }

                        composable(Routes.INVITATIONS) {
                            InvitationsScreen(
                                invitations = uiState.invitations,
                                onAccept = { viewModel.respondToInvitation(it, accept = true) },
                                onDecline = { viewModel.respondToInvitation(it, accept = false) },
                                onCancelOutgoing = { viewModel.cancelOutgoingInvitation(it) },
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                profile = uiState.profile,
                                settings = uiState.settings,
                                blockedCount = uiState.blockedUsers.size,
                                onUpdateProfile = { name, avatar -> viewModel.updateProfile(name, avatar) },
                                onSetThemeMode = { viewModel.setThemeMode(it) },
                                onSetNotifications = { viewModel.setNotificationsEnabled(it) },
                                onSetMeshRelay = { viewModel.setMeshRelayEnabled(it) },
                                onOpenPrivacySecurity = { navController.navigate(Routes.PRIVACY_SECURITY) },
                                onOpenAbout = { navController.navigate(Routes.ABOUT) },
                            )
                        }

                        composable(Routes.PRIVACY_SECURITY) {
                            PrivacySecurityScreen(
                                profile = uiState.profile,
                                settings = uiState.settings,
                                blockedUsers = uiState.blockedUsers,
                                onBack = { navController.popBackStack() },
                                onUpdatePolicies = { disc, vis, inv, con ->
                                    viewModel.updatePrivacyPolicies(disc, vis, inv, con)
                                },
                                onSetMeshRelay = { viewModel.setMeshRelayEnabled(it) },
                                onSetBackgroundMeshService = { viewModel.setBackgroundMeshService(it) },
                                onUnblock = { viewModel.unblockUser(it) },
                                onWipeLocalData = { viewModel.wipeAllLocalData() },
                                onEmergencyPanicWipe = {
                                    viewModel.emergencyPanicWipe {
                                        navController.popBackStack(Routes.NEARBY, inclusive = false)
                                    }
                                },
                            )
                        }

                        composable(Routes.ABOUT) {
                            AboutScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}
