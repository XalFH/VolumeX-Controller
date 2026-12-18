package com.example.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.PresetApplyResult
import com.example.data.StreamState
import com.example.data.VolumePreset
import com.example.data.VolumeResult
import com.example.data.VolumeStreamType
import kotlin.math.roundToInt

/**
 * Direct wrapper around Android's AudioManager & NotificationManager.
 * Handles hardware fixed-volume detection, Do Not Disturb policy restrictions,
 * non-zero minimum volumes (e.g., call stream), and safe mute/unmute restoration.
 */
class AudioController(private val context: Context) {

    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val cachedUnmutedLevels = mutableMapOf<VolumeStreamType, Int>()

    fun hasDndAccess(): Boolean = notificationManager.isNotificationPolicyAccessGranted

    fun isVolumeFixed(): Boolean = audioManager.isVolumeFixed

    fun getRingerMode(): Int = audioManager.ringerMode

    fun getMinVolume(type: VolumeStreamType): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                audioManager.getStreamMinVolume(type.streamId)
            } catch (_: Exception) {
                0
            }
        } else {
            if (type == VolumeStreamType.CALL) 1 else 0
        }
    }

    fun getMaxVolume(type: VolumeStreamType): Int {
        return try {
            audioManager.getStreamMaxVolume(type.streamId)
        } catch (_: Exception) {
            0
        }
    }

    fun getStreamState(type: VolumeStreamType): StreamState {
        val max = getMaxVolume(type)
        val min = getMinVolume(type).coerceAtMost(max)
        val current = try {
            audioManager.getStreamVolume(type.streamId).coerceIn(min, max)
        } catch (_: Exception) {
            min
        }

        val fixed = isVolumeFixed()
        val dndActive = isStreamBlockedByDnd(type)
        val isStreamMuted = try {
            audioManager.isStreamMute(type.streamId) || (min == 0 && current == 0)
        } catch (_: Exception) {
            current == 0
        }

        val note = when {
            fixed -> "Output volume is fixed on this device"
            dndActive && !hasDndAccess() -> "Do Not Disturb active — grant DND access to change"
            type == VolumeStreamType.CALL && min > 0 ->
                "Android enforces a minimum call volume (${percentFor(min, min, max)}% floor)"
            else -> null
        }

        return StreamState(
            type = type,
            current = current,
            min = min,
            max = max,
            isMuted = isStreamMuted,
            isFixedVolume = fixed,
            isDndBlocked = dndActive && !hasDndAccess(),
            isRestricted = fixed || max <= 0,
            note = note,
        )
    }

    fun getAllStreamStates(): Map<VolumeStreamType, StreamState> =
        VolumeStreamType.entries.associateWith { getStreamState(it) }

    fun setStreamPercent(type: VolumeStreamType, percent: Int, showSystemUi: Boolean = false): VolumeResult {
        val max = getMaxVolume(type)
        val min = getMinVolume(type).coerceAtMost(max)
        val clamped = percent.coerceIn(0, 100)
        val targetIndex = if (max <= min) {
            max
        } else {
            min + ((clamped / 100f) * (max - min)).roundToInt()
        }
        return setStreamVolume(type, targetIndex, showSystemUi)
    }

    fun setStreamVolume(type: VolumeStreamType, targetIndex: Int, showSystemUi: Boolean = false): VolumeResult {
        if (isVolumeFixed()) {
            return VolumeResult.Blocked(type, "Hardware volume is fixed on this device.")
        }
        val max = getMaxVolume(type)
        val min = getMinVolume(type).coerceAtMost(max)
        if (max <= 0) {
            return VolumeResult.Blocked(type, "This audio stream is unavailable on this device.")
        }

        val safeTarget = targetIndex.coerceIn(min, max)
        val current = getStreamState(type).current

        // Protect DND-governed streams before attempting mutating to/from silent
        if (isDndSensitiveStream(type) && !hasDndAccess()) {
            val isSilentTransition = (safeTarget == 0 && current > 0) ||
                (safeTarget > 0 && isRingerSilent())
            if (isSilentTransition) {
                return VolumeResult.Blocked(
                    stream = type,
                    reason = "Android requires Do Not Disturb access to silence or un-silence ${type.name.lowercase()}.",
                    needsDndAccess = true,
                )
            }
        }

        if (current > min) {
            cachedUnmutedLevels[type] = current
        }

        val flags = if (showSystemUi) AudioManager.FLAG_SHOW_UI else 0
        return try {
            audioManager.setStreamVolume(type.streamId, safeTarget, flags)
            // Verify Android actually honored the change (e.g., OEM call restrictions)
            val after = audioManager.getStreamVolume(type.streamId)
            if (after != safeTarget && isDndSensitiveStream(type) && !hasDndAccess()) {
                VolumeResult.Blocked(
                    stream = type,
                    reason = "System policy blocked changing ${type.name.lowercase()} volume.",
                    needsDndAccess = true,
                )
            } else {
                VolumeResult.Success
            }
        } catch (_: SecurityException) {
            VolumeResult.Blocked(
                stream = type,
                reason = "Permission required: Do Not Disturb access is needed to change ${type.name.lowercase()} volume.",
                needsDndAccess = isDndSensitiveStream(type),
            )
        } catch (e: Exception) {
            VolumeResult.Blocked(
                stream = type,
                reason = e.localizedMessage ?: "Android restricted this volume adjustment.",
            )
        }
    }

    fun stepVolume(type: VolumeStreamType, delta: Int, showSystemUi: Boolean = false): VolumeResult {
        val state = getStreamState(type)
        val target = (state.current + delta).coerceIn(state.min, state.max)
        return setStreamVolume(type, target, showSystemUi)
    }

    fun toggleMute(type: VolumeStreamType, persistedFallback: Int? = null): VolumeResult {
        if (isVolumeFixed()) {
            return VolumeResult.Blocked(type, "Hardware volume is fixed on this device.")
        }
        val state = getStreamState(type)
        if (state.min > 0 && type == VolumeStreamType.CALL) {
            return VolumeResult.Blocked(
                type,
                "Android does not allow muting in-call voice volume to 0%.",
            )
        }

        if (isDndSensitiveStream(type) && !hasDndAccess()) {
            return VolumeResult.Blocked(
                stream = type,
                reason = "Grant Do Not Disturb access to mute or unmute ${type.name.lowercase()}.",
                needsDndAccess = true,
            )
        }

        return try {
            if (!state.isMuted && state.current > state.min) {
                cachedUnmutedLevels[type] = state.current
                audioManager.setStreamVolume(type.streamId, state.min, 0)
            } else {
                val restoreLevel = (cachedUnmutedLevels[type]
                    ?: persistedFallback
                    ?: ((state.max * (type.defaultPercent / 100f)).roundToInt()))
                    .coerceIn((state.min + 1).coerceAtMost(state.max), state.max)
                audioManager.setStreamVolume(type.streamId, restoreLevel, 0)
            }
            VolumeResult.Success
        } catch (_: SecurityException) {
            VolumeResult.Blocked(
                stream = type,
                reason = "Do Not Disturb access is required to mute ${type.name.lowercase()}.",
                needsDndAccess = isDndSensitiveStream(type),
            )
        } catch (e: Exception) {
            VolumeResult.Blocked(
                stream = type,
                reason = e.localizedMessage ?: "Unable to toggle mute.",
            )
        }
    }

    fun getLastCachedUnmuted(type: VolumeStreamType): Int? = cachedUnmutedLevels[type]

    fun applyPreset(preset: VolumePreset): PresetApplyResult {
        var applied = 0
        val blocked = mutableListOf<VolumeResult.Blocked>()
        VolumeStreamType.entries.forEach { stream ->
            val targetPct = preset.levels[stream] ?: return@forEach
            when (val res = setStreamPercent(stream, targetPct)) {
                VolumeResult.Success -> applied++
                is VolumeResult.Blocked -> blocked.add(res)
            }
        }
        return PresetApplyResult(
            presetName = preset.name,
            appliedCount = applied,
            blockedStreams = blocked,
        )
    }

    fun vibrateLight() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Exception) {
            // Silently ignore if vibrator unavailable
        }
    }

    private fun isDndSensitiveStream(type: VolumeStreamType): Boolean =
        type == VolumeStreamType.RING ||
            type == VolumeStreamType.NOTIFICATION ||
            type == VolumeStreamType.SYSTEM

    private fun isRingerSilent(): Boolean =
        audioManager.ringerMode == AudioManager.RINGER_MODE_SILENT

    private fun isStreamBlockedByDnd(type: VolumeStreamType): Boolean {
        if (!isDndSensitiveStream(type)) return false
        val filter = notificationManager.currentInterruptionFilter
        return filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN ||
            isRingerSilent()
    }

    private fun percentFor(value: Int, min: Int, max: Int): Int {
        if (max <= min) return 0
        return (((value - min).toFloat() / (max - min).toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    companion object {
        const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    }
}
