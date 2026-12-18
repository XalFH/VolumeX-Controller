package com.example

import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioController
import com.example.data.PreferencesRepository
import com.example.data.ThemeMode
import com.example.data.VolumePreset
import com.example.data.VolumeResult
import com.example.data.VolumeStreamType
import com.example.service.NotificationHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VolumeControllerRobolectricTest {

    private lateinit var context: Context
    private lateinit var audioController: AudioController
    private lateinit var audioManager: AudioManager
    private lateinit var repository: PreferencesRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        audioController = AudioController(context)
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        repository = PreferencesRepository(context)
        runBlocking { repository.resetAll() }
    }

    @Test
    fun appNameAndAllSixStreamsExist() {
        assertEquals("Volume Controller", context.getString(R.string.app_name))
        val states = audioController.getAllStreamStates()
        assertEquals(6, states.size)
        VolumeStreamType.entries.forEach { type ->
            assertNotNull("Missing stream state for $type", states[type])
        }
    }

    @Test
    fun setMediaVolumePercentUpdatesAudioManager() {
        val result = audioController.setStreamPercent(VolumeStreamType.MEDIA, 80)
        assertEquals(VolumeResult.Success, result)
        val state = audioController.getStreamState(VolumeStreamType.MEDIA)
        val actual = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        assertEquals(actual, state.current)
        assertTrue("Expected media volume > 0", actual > 0)
    }

    @Test
    fun muteAndUnmuteRestoresMediaVolume() {
        audioController.setStreamPercent(VolumeStreamType.MEDIA, 60)
        val before = audioController.getStreamState(VolumeStreamType.MEDIA).current
        assertTrue(before > 0)

        val muteResult = audioController.toggleMute(VolumeStreamType.MEDIA)
        assertEquals(VolumeResult.Success, muteResult)
        assertEquals(0, audioController.getStreamState(VolumeStreamType.MEDIA).current)

        val unmuteResult = audioController.toggleMute(VolumeStreamType.MEDIA)
        assertEquals(VolumeResult.Success, unmuteResult)
        assertEquals(before, audioController.getStreamState(VolumeStreamType.MEDIA).current)
    }

    @Test
    fun applyMaximumPresetRaisesMediaAndAlarm() {
        val maxPreset = VolumePreset.defaultPresets().first { it.id == "builtin_max" }
        val result = audioController.applyPreset(maxPreset)
        assertTrue(result.appliedCount >= 2)
        val media = audioController.getStreamState(VolumeStreamType.MEDIA)
        val alarm = audioController.getStreamState(VolumeStreamType.ALARM)
        assertEquals(media.max, media.current)
        assertEquals(alarm.max, alarm.current)
    }

    @Test
    fun preferencesAndCustomPresetsPersistInDataStore() = runBlocking {
        // Default theme must be LIGHT on first launch
        assertEquals(ThemeMode.LIGHT, repository.getPreferences().themeMode)

        repository.setThemeMode(ThemeMode.DARK)
        repository.setVibrationEnabled(false)
        repository.setFloatingSizeDp(64)
        repository.setFloatingOpacity(0.7f)
        repository.setFloatingPosition(120, 480)

        val prefs = repository.getPreferences()
        assertEquals(ThemeMode.DARK, prefs.themeMode)
        assertFalse(prefs.vibrationEnabled)
        assertEquals(64, prefs.floatingSizeDp)
        assertEquals(0.7f, prefs.floatingOpacity, 0.01f)
        assertEquals(120, prefs.floatingPosX)
        assertEquals(480, prefs.floatingPosY)

        val custom = VolumePreset(
            id = "custom_gym",
            name = "Gym Mode",
            levels = VolumeStreamType.entries.associateWith { 90 },
            isBuiltIn = false,
        )
        repository.upsertPreset(custom)
        val afterAdd = repository.presetsFlow.first()
        assertTrue(afterAdd.any { it.id == "custom_gym" && it.name == "Gym Mode" })

        repository.deletePreset("custom_gym")
        val afterDelete = repository.presetsFlow.first()
        assertFalse(afterDelete.any { it.id == "custom_gym" })

        // Reset restores Light default
        repository.resetAll()
        assertEquals(ThemeMode.LIGHT, repository.getPreferences().themeMode)
    }

    @Test
    fun persistentNotificationBuildsWithThreeActions() {
        val notification = NotificationHelper.buildNotification(context, audioController)
        assertNotNull(notification)
        assertEquals(3, notification.actions.size)
        assertEquals(
            context.getString(R.string.notif_action_down),
            notification.actions[0].title,
        )
        assertEquals(
            context.getString(R.string.notif_action_up),
            notification.actions[2].title,
        )
    }
}
