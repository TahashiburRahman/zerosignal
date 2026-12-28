package com.example.core.protocol

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class AvatarPreset(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val startColor: Color,
    val endColor: Color,
)

object AvatarCatalog {
    val userAvatars: List<AvatarPreset> = listOf(
        AvatarPreset("avatar_signal_cyan", "Signal", Icons.Rounded.Radar, Color(0xFF00E5FF), Color(0xFF007799)),
        AvatarPreset("avatar_pulse_green", "Pulse", Icons.Rounded.Waves, Color(0xFF00E676), Color(0xFF007A42)),
        AvatarPreset("avatar_shield_blue", "Shield", Icons.Rounded.Shield, Color(0xFF38BDF8), Color(0xFF1D4ED8)),
        AvatarPreset("avatar_node_teal", "Node", Icons.Rounded.Hub, Color(0xFF2DD4BF), Color(0xFF0F766E)),
        AvatarPreset("avatar_beacon_amber", "Beacon", Icons.Rounded.CellTower, Color(0xFFFFCA28), Color(0xFFC26A00)),
        AvatarPreset("avatar_cipher_indigo", "Cipher", Icons.Rounded.Key, Color(0xFF818CF8), Color(0xFF4338CA)),
        AvatarPreset("avatar_bolt_lime", "Spark", Icons.Rounded.Bolt, Color(0xFFA3E635), Color(0xFF3F6212)),
        AvatarPreset("avatar_compass_slate", "Vector", Icons.Rounded.Explore, Color(0xFF67E8F9), Color(0xFF1E3A5F)),
    )

    val roomAvatars: List<AvatarPreset> = listOf(
        AvatarPreset("room_hub_cyan", "Relay", Icons.Rounded.Hub, Color(0xFF00E5FF), Color(0xFF005B73)),
        AvatarPreset("room_squad_green", "Squad", Icons.Rounded.Groups, Color(0xFF00E676), Color(0xFF046C3B)),
        AvatarPreset("room_vault_shield", "Vault", Icons.Rounded.Security, Color(0xFF60A5FA), Color(0xFF1E40AF)),
        AvatarPreset("room_tower_amber", "Tower", Icons.Rounded.Router, Color(0xFFFFB74D), Color(0xFFB45309)),
        AvatarPreset("room_radar_teal", "Sector", Icons.Rounded.Radar, Color(0xFF2DD4BF), Color(0xFF115E59)),
        AvatarPreset("room_print_violet", "Keyroom", Icons.Rounded.Fingerprint, Color(0xFFA78BFA), Color(0xFF5B21B6)),
    )

    fun resolve(id: String): AvatarPreset {
        return userAvatars.firstOrNull { it.id == id }
            ?: roomAvatars.firstOrNull { it.id == id }
            ?: userAvatars.first()
    }
}
