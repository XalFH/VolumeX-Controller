package com.example.data

import android.media.AudioManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.R

/**
 * Supported Android audio streams mapped to real AudioManager constants.
 */
enum class VolumeStreamType(
    val streamId: Int,
    val key: String,
    @StringRes val labelRes: Int,
    @StringRes val descRes: Int,
    @DrawableRes val iconRes: Int,
    val defaultPercent: Int,
) {
    MEDIA(
        streamId = AudioManager.STREAM_MUSIC,
        key = "media",
        labelRes = R.string.stream_media,
        descRes = R.string.stream_media_desc,
        iconRes = R.drawable.ic_stream_media,
        defaultPercent = 60,
    ),
    RING(
        streamId = AudioManager.STREAM_RING,
        key = "ring",
        labelRes = R.string.stream_ring,
        descRes = R.string.stream_ring_desc,
        iconRes = R.drawable.ic_stream_ring,
        defaultPercent = 70,
    ),
    NOTIFICATION(
        streamId = AudioManager.STREAM_NOTIFICATION,
        key = "notification",
        labelRes = R.string.stream_notification,
        descRes = R.string.stream_notification_desc,
        iconRes = R.drawable.ic_stream_notif,
        defaultPercent = 65,
    ),
    ALARM(
        streamId = AudioManager.STREAM_ALARM,
        key = "alarm",
        labelRes = R.string.stream_alarm,
        descRes = R.string.stream_alarm_desc,
        iconRes = R.drawable.ic_stream_alarm,
        defaultPercent = 75,
    ),
    SYSTEM(
        streamId = AudioManager.STREAM_SYSTEM,
        key = "system",
        labelRes = R.string.stream_system,
        descRes = R.string.stream_system_desc,
        iconRes = R.drawable.ic_stream_system,
        defaultPercent = 50,
    ),
    CALL(
        streamId = AudioManager.STREAM_VOICE_CALL,
        key = "call",
        labelRes = R.string.stream_call,
        descRes = R.string.stream_call_desc,
        iconRes = R.drawable.ic_stream_call,
        defaultPercent = 80,
    );

    companion object {
        fun fromKey(key: String): VolumeStreamType? = entries.firstOrNull { it.key == key }
    }
}

data class StreamState(
    val type: VolumeStreamType,
    val current: Int,
    val min: Int,
    val max: Int,
    val isMuted: Boolean,
    val isFixedVolume: Boolean = false,
    val isDndBlocked: Boolean = false,
    val isRestricted: Boolean = false,
    val note: String? = null,
) {
    val percent: Int
        get() {
            if (max <= min) return if (max > 0 && current >= max) 100 else 0
            return (((current - min).toFloat() / (max - min).toFloat()) * 100f)
                .toInt()
                .coerceIn(0, 100)
        }

    val rawPercent: Int
        get() {
            if (max <= 0) return 0
            return ((current.toFloat() / max.toFloat()) * 100f).toInt().coerceIn(0, 100)
        }

    val canReachZero: Boolean
        get() = min == 0
}

enum class ThemeMode(val key: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: LIGHT
    }
}

data class VolumePreset(
    val id: String,
    val name: String,
    val levels: Map<VolumeStreamType, Int>, // percentage 0..100
    val isBuiltIn: Boolean = false,
    val iconKey: String = "tune",
) {
    companion object {
        fun defaultPresets(): List<VolumePreset> = listOf(
            VolumePreset(
                id = "builtin_silent",
                name = "Silent Mode",
                levels = mapOf(
                    VolumeStreamType.MEDIA to 0,
                    VolumeStreamType.RING to 0,
                    VolumeStreamType.NOTIFICATION to 0,
                    VolumeStreamType.ALARM to 50,
                    VolumeStreamType.SYSTEM to 0,
                    VolumeStreamType.CALL to 60,
                ),
                isBuiltIn = true,
                iconKey = "mute",
            ),
            VolumePreset(
                id = "builtin_normal",
                name = "Normal Mode",
                levels = mapOf(
                    VolumeStreamType.MEDIA to 60,
                    VolumeStreamType.RING to 70,
                    VolumeStreamType.NOTIFICATION to 65,
                    VolumeStreamType.ALARM to 75,
                    VolumeStreamType.SYSTEM to 50,
                    VolumeStreamType.CALL to 80,
                ),
                isBuiltIn = true,
                iconKey = "normal",
            ),
            VolumePreset(
                id = "builtin_max",
                name = "Maximum Volume",
                levels = mapOf(
                    VolumeStreamType.MEDIA to 100,
                    VolumeStreamType.RING to 100,
                    VolumeStreamType.NOTIFICATION to 100,
                    VolumeStreamType.ALARM to 100,
                    VolumeStreamType.SYSTEM to 100,
                    VolumeStreamType.CALL to 100,
                ),
                isBuiltIn = true,
                iconKey = "max",
            ),
            VolumePreset(
                id = "builtin_night",
                name = "Night Mode",
                levels = mapOf(
                    VolumeStreamType.MEDIA to 15,
                    VolumeStreamType.RING to 15,
                    VolumeStreamType.NOTIFICATION to 10,
                    VolumeStreamType.ALARM to 80,
                    VolumeStreamType.SYSTEM to 10,
                    VolumeStreamType.CALL to 50,
                ),
                isBuiltIn = true,
                iconKey = "night",
            ),
            VolumePreset(
                id = "builtin_custom",
                name = "Custom Mode",
                levels = mapOf(
                    VolumeStreamType.MEDIA to 45,
                    VolumeStreamType.RING to 55,
                    VolumeStreamType.NOTIFICATION to 40,
                    VolumeStreamType.ALARM to 85,
                    VolumeStreamType.SYSTEM to 30,
                    VolumeStreamType.CALL to 75,
                ),
                isBuiltIn = true,
                iconKey = "tune",
            ),
        )
    }
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val floatingEnabled: Boolean = false,
    val notificationEnabled: Boolean = false,
    val vibrationEnabled: Boolean = true,
    val floatingSizeDp: Int = 56,      // 48..72 dp
    val floatingOpacity: Float = 0.92f, // 0.35..1.0
    val floatingPosX: Int = 24,
    val floatingPosY: Int = 360,
    val activePresetId: String? = null,
)

sealed interface VolumeResult {
    data object Success : VolumeResult
    data class Blocked(val stream: VolumeStreamType, val reason: String, val needsDndAccess: Boolean = false) : VolumeResult
}

data class PresetApplyResult(
    val presetName: String,
    val appliedCount: Int,
    val blockedStreams: List<VolumeResult.Blocked>,
)
