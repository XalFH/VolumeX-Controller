package com.example.ui

import android.Manifest
import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioController
import com.example.data.AppPreferences
import com.example.data.PreferencesRepository
import com.example.data.StreamState
import com.example.data.ThemeMode
import com.example.data.VolumePreset
import com.example.data.VolumeResult
import com.example.data.VolumeStreamType
import com.example.service.FloatingVolumeService
import com.example.service.VolumeQuickTileService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class VolumeUiState(
    val streams: Map<VolumeStreamType, StreamState> = emptyMap(),
    val presets: List<VolumePreset> = VolumePreset.defaultPresets(),
    val preferences: AppPreferences = AppPreferences(),
    val hasOverlayPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val hasDndAccess: Boolean = false,
    val isVolumeFixed: Boolean = false,
)

sealed interface VolumeUiEvent {
    data class Message(val text: String, val suggestDndSettings: Boolean = false) : VolumeUiEvent
}

class VolumeViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context = application.applicationContext
    private val audioController = AudioController(context)
    private val repository = PreferencesRepository(context)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _uiState = MutableStateFlow(
        VolumeUiState(
            streams = audioController.getAllStreamStates(),
            hasOverlayPermission = Settings.canDrawOverlays(context),
            hasNotificationPermission = checkNotificationPermission(),
            hasDndAccess = audioController.hasDndAccess(),
            isVolumeFixed = audioController.isVolumeFixed(),
        )
    )
    val uiState: StateFlow<VolumeUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<VolumeUiEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<VolumeUiEvent> = _events.asSharedFlow()

    private var isReceiverRegistered = false
    private var isObserverRegistered = false

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshSystemState()
        }
    }

    private val volumeObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            refreshSystemState()
        }
    }

    init {
        registerListeners()
        viewModelScope.launch {
            repository.preferencesFlow.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
        viewModelScope.launch {
            repository.presetsFlow.collect { presets ->
                _uiState.update { it.copy(presets = presets) }
            }
        }
    }

    fun onResume() {
        refreshSystemState()
        // If overlay permission was just granted while floating toggle is enabled, sync service
        val state = _uiState.value
        if (state.preferences.floatingEnabled && !state.hasOverlayPermission) {
            viewModelScope.launch {
                repository.setFloatingEnabled(false)
            }
        } else {
            FloatingVolumeService.startOrSync(context, state.preferences)
        }
    }

    fun refreshSystemState() {
        _uiState.update {
            it.copy(
                streams = audioController.getAllStreamStates(),
                hasOverlayPermission = Settings.canDrawOverlays(context),
                hasNotificationPermission = checkNotificationPermission(),
                hasDndAccess = audioController.hasDndAccess(),
                isVolumeFixed = audioController.isVolumeFixed(),
            )
        }
        notifyQuickTile()
    }

    fun setStreamPercent(type: VolumeStreamType, percent: Int) {
        val result = audioController.setStreamPercent(type, percent, showSystemUi = false)
        handleVolumeResult(result, vibrate = false)
        viewModelScope.launch {
            repository.setActivePresetId(null)
        }
        refreshSystemState()
        FloatingVolumeService.requestUiRefresh(context)
    }

    fun stepStream(type: VolumeStreamType, delta: Int) {
        val result = audioController.stepVolume(type, delta, showSystemUi = false)
        handleVolumeResult(result, vibrate = true)
        viewModelScope.launch {
            repository.setActivePresetId(null)
        }
        refreshSystemState()
        FloatingVolumeService.requestUiRefresh(context)
    }

    fun toggleMute(type: VolumeStreamType) {
        viewModelScope.launch {
            val before = audioController.getStreamState(type)
            val fallback = repository.getLastUnmutedVolume(type)
            if (!before.isMuted && before.current > before.min) {
                repository.saveLastUnmutedVolume(type, before.current)
            }
            val result = audioController.toggleMute(type, fallback)
            handleVolumeResult(result, vibrate = true)
            repository.setActivePresetId(null)
            refreshSystemState()
            FloatingVolumeService.requestUiRefresh(context)
        }
    }

    fun applyPreset(preset: VolumePreset) {
        val result = audioController.applyPreset(preset)
        if (_uiState.value.preferences.vibrationEnabled) {
            audioController.vibrateLight()
        }
        viewModelScope.launch {
            repository.setActivePresetId(preset.id)
        }
        refreshSystemState()
        FloatingVolumeService.requestUiRefresh(context)

        if (result.blockedStreams.isEmpty()) {
            _events.tryEmit(VolumeUiEvent.Message("Applied ${preset.name}"))
        } else {
            val needsDnd = result.blockedStreams.any { it.needsDndAccess }
            val names = result.blockedStreams.joinToString(", ") {
                it.stream.name.lowercase().replaceFirstChar(Char::uppercase)
            }
            val msg = if (needsDnd) {
                "Applied ${preset.name} • $names need Do Not Disturb access"
            } else {
                "Applied ${preset.name} • $names restricted by Android"
            }
            _events.tryEmit(VolumeUiEvent.Message(msg, suggestDndSettings = needsDnd))
        }
    }

    fun savePreset(name: String, levels: Map<VolumeStreamType, Int>, existingId: String? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val existing = existingId?.let { id -> _uiState.value.presets.firstOrNull { it.id == id } }
        val preset = VolumePreset(
            id = existing?.id ?: "custom_${UUID.randomUUID().toString().take(8)}",
            name = trimmed,
            levels = VolumeStreamType.entries.associateWith { (levels[it] ?: it.defaultPercent).coerceIn(0, 100) },
            isBuiltIn = existing?.isBuiltIn ?: false,
            iconKey = existing?.iconKey ?: "tune",
        )
        viewModelScope.launch {
            repository.upsertPreset(preset)
            _events.tryEmit(VolumeUiEvent.Message("Saved “${preset.name}”"))
        }
    }

    fun deletePreset(preset: VolumePreset) {
        if (preset.isBuiltIn) return
        viewModelScope.launch {
            repository.deletePreset(preset.id)
            _events.tryEmit(VolumeUiEvent.Message("Deleted “${preset.name}”"))
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setVibrationEnabled(enabled)
            if (enabled) audioController.vibrateLight()
        }
    }

    fun setFloatingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFloatingEnabled(enabled)
            val updated = _uiState.value.preferences.copy(floatingEnabled = enabled)
            FloatingVolumeService.startOrSync(context, updated)
        }
    }

    fun setNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNotificationEnabled(enabled)
            val updated = _uiState.value.preferences.copy(notificationEnabled = enabled)
            FloatingVolumeService.startOrSync(context, updated)
        }
    }

    fun setFloatingSizeDp(sizeDp: Int) {
        viewModelScope.launch {
            repository.setFloatingSizeDp(sizeDp)
        }
    }

    fun setFloatingOpacity(opacity: Float) {
        viewModelScope.launch {
            repository.setFloatingOpacity(opacity)
        }
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            repository.resetAll()
            context.stopService(Intent(context, FloatingVolumeService::class.java))
            _events.tryEmit(VolumeUiEvent.Message("Settings restored to defaults"))
        }
    }

    fun currentStreamPercentages(): Map<VolumeStreamType, Int> =
        VolumeStreamType.entries.associateWith { type ->
            _uiState.value.streams[type]?.percent ?: type.defaultPercent
        }

    fun emitMessage(text: String) {
        _events.tryEmit(VolumeUiEvent.Message(text))
    }

    private fun handleVolumeResult(result: VolumeResult, vibrate: Boolean) {
        when (result) {
            VolumeResult.Success -> {
                if (vibrate && _uiState.value.preferences.vibrationEnabled) {
                    audioController.vibrateLight()
                }
            }
            is VolumeResult.Blocked -> {
                _events.tryEmit(
                    VolumeUiEvent.Message(
                        text = result.reason,
                        suggestDndSettings = result.needsDndAccess,
                    )
                )
            }
        }
    }

    private fun checkNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun notifyQuickTile() {
        try {
            TileService.requestListeningState(
                context,
                ComponentName(context, VolumeQuickTileService::class.java),
            )
        } catch (_: Exception) {
        }
    }

    private fun registerListeners() {
        if (!isReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(AudioController.ACTION_VOLUME_CHANGED)
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            }
            ContextCompat.registerReceiver(
                context,
                volumeReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            isReceiverRegistered = true
        }
        if (!isObserverRegistered) {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver,
            )
            isObserverRegistered = true
        }
    }

    override fun onCleared() {
        if (isReceiverRegistered) {
            try {
                context.unregisterReceiver(volumeReceiver)
            } catch (_: Exception) {
            }
            isReceiverRegistered = false
        }
        if (isObserverRegistered) {
            try {
                context.contentResolver.unregisterContentObserver(volumeObserver)
            } catch (_: Exception) {
            }
            isObserverRegistered = false
        }
        super.onCleared()
    }
}
