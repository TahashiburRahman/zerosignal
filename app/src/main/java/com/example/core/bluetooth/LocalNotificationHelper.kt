package com.example.core.bluetooth

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.R

class LocalNotificationHelper(private val context: Context) {

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val inviteChannel = NotificationChannel(
                CHANNEL_INVITATIONS,
                context.getString(R.string.notif_channel_invitations),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Incoming offline room invitations"
            }
            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notif_channel_messages),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Incoming encrypted offline messages"
            }
            manager.createNotificationChannel(inviteChannel)
            manager.createNotificationChannel(msgChannel)
        }
    }

    fun notifyInvitation(roomName: String, inviterUsername: String, notificationId: Int) {
        if (!BluetoothPermissionHelper.hasNotificationPermission(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_INVITATIONS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Room invitation: $roomName")
            .setContentText("$inviterUsername invited you to join offline. Open Invites to accept or decline.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }

    fun notifyMessage(senderName: String, preview: String, roomName: String?, notificationId: Int) {
        if (!BluetoothPermissionHelper.hasNotificationPermission(context)) return
        val title = if (roomName != null) "$senderName · $roomName" else senderName
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(preview)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked
        }
    }

    companion object {
        const val CHANNEL_INVITATIONS = "zs_invitations"
        const val CHANNEL_MESSAGES = "zs_messages"
    }
}
