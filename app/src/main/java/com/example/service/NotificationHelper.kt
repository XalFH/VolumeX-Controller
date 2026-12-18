package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.AudioController
import com.example.data.VolumeStreamType

/**
 * Creates and updates the persistent volume controller notification with real action buttons.
 */
object NotificationHelper {

    const val CHANNEL_ID = "volume_controller_channel"
    const val NOTIFICATION_ID = 1001

    const val ACTION_VOL_DOWN = "com.volumex.controller.ACTION_VOL_DOWN"
    const val ACTION_VOL_UP = "com.volumex.controller.ACTION_VOL_UP"
    const val ACTION_VOL_MUTE = "com.volumex.controller.ACTION_VOL_MUTE"
    const val ACTION_STOP_SERVICE = "com.volumex.controller.ACTION_STOP_SERVICE"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    fun buildNotification(context: Context, audioController: AudioController): Notification {
        ensureChannel(context)
        val media = audioController.getStreamState(VolumeStreamType.MEDIA)
        val contentText = if (media.isMuted || media.percent == 0) {
            context.getString(R.string.notif_muted)
        } else {
            context.getString(R.string.notif_media_level, media.percent)
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            10,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val downPending = actionPendingIntent(context, ACTION_VOL_DOWN, 11)
        val mutePending = actionPendingIntent(context, ACTION_VOL_MUTE, 12)
        val upPending = actionPendingIntent(context, ACTION_VOL_UP, 13)
        val stopPending = actionPendingIntent(context, ACTION_STOP_SERVICE, 14)

        val muteIcon = if (media.isMuted || media.percent == 0) {
            R.drawable.ic_tile_volume
        } else {
            R.drawable.ic_volume_off
        }
        val muteLabel = if (media.isMuted || media.percent == 0) {
            context.getString(R.string.notif_action_unmute)
        } else {
            context.getString(R.string.notif_action_mute)
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_volume)
            .setContentTitle(context.getString(R.string.notif_title))
            .setContentText(contentText)
            .setProgress(100, media.percent, false)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(R.drawable.ic_minus, context.getString(R.string.notif_action_down), downPending)
            .addAction(muteIcon, muteLabel, mutePending)
            .addAction(R.drawable.ic_plus, context.getString(R.string.notif_action_up), upPending)
            .setDeleteIntent(stopPending)
            .build()
    }

    fun updateNotification(context: Context, audioController: AudioController) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            manager.notify(NOTIFICATION_ID, buildNotification(context, audioController))
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS may have been revoked at runtime
        }
    }

    private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, VolumeActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
