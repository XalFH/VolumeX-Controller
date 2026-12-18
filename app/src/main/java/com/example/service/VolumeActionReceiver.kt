package com.example.service

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.quicksettings.TileService
import com.example.audio.AudioController
import com.example.data.PreferencesRepository
import com.example.data.VolumeStreamType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles volume action broadcasts triggered from the persistent notification.
 */
class VolumeActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val audioController = AudioController(appContext)
        val repository = PreferencesRepository(appContext)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = repository.getPreferences()
                when (intent.action) {
                    NotificationHelper.ACTION_VOL_UP -> {
                        audioController.stepVolume(VolumeStreamType.MEDIA, +1, showSystemUi = false)
                        if (prefs.vibrationEnabled) audioController.vibrateLight()
                    }
                    NotificationHelper.ACTION_VOL_DOWN -> {
                        audioController.stepVolume(VolumeStreamType.MEDIA, -1, showSystemUi = false)
                        if (prefs.vibrationEnabled) audioController.vibrateLight()
                    }
                    NotificationHelper.ACTION_VOL_MUTE -> {
                        val fallback = repository.getLastUnmutedVolume(VolumeStreamType.MEDIA)
                        val before = audioController.getStreamState(VolumeStreamType.MEDIA)
                        if (!before.isMuted && before.current > 0) {
                            repository.saveLastUnmutedVolume(VolumeStreamType.MEDIA, before.current)
                        }
                        audioController.toggleMute(VolumeStreamType.MEDIA, fallback)
                        if (prefs.vibrationEnabled) audioController.vibrateLight()
                    }
                    NotificationHelper.ACTION_STOP_SERVICE -> {
                        repository.setFloatingEnabled(false)
                        repository.setNotificationEnabled(false)
                        appContext.stopService(Intent(appContext, FloatingVolumeService::class.java))
                        return@launch
                    }
                }

                NotificationHelper.updateNotification(appContext, audioController)
                FloatingVolumeService.requestUiRefresh(appContext)
                try {
                    TileService.requestListeningState(
                        appContext,
                        ComponentName(appContext, VolumeQuickTileService::class.java),
                    )
                } catch (_: Exception) {
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
