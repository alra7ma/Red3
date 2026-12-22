package com.example

import android.view.KeyEvent
import com.example.notifications.AlarmAlertSoundPlayer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AlarmAlertSoundPlayerTest {

    @Test
    fun `volume up and volume down keys stop alarm while other keys do not`() {
        assertTrue(AlarmAlertSoundPlayer.isVolumeKey(KeyEvent.KEYCODE_VOLUME_UP))
        assertTrue(AlarmAlertSoundPlayer.isVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFalse(AlarmAlertSoundPlayer.isVolumeKey(KeyEvent.KEYCODE_BACK))
        assertFalse(AlarmAlertSoundPlayer.isVolumeKey(KeyEvent.KEYCODE_HOME))
    }

    @Test
    fun `volume changed broadcast is ignored during programmatic boost grace window`() {
        assertFalse(
            AlarmAlertSoundPlayer.shouldStopForVolumeBroadcast(
                action = AlarmAlertSoundPlayer.VOLUME_CHANGED_ACTION,
                nowElapsedMs = 1_200L,
                ignoreUntilElapsedMs = 1_450L,
            )
        )
        assertTrue(
            AlarmAlertSoundPlayer.shouldStopForVolumeBroadcast(
                action = AlarmAlertSoundPlayer.VOLUME_CHANGED_ACTION,
                nowElapsedMs = 1_450L,
                ignoreUntilElapsedMs = 1_450L,
            )
        )
        assertFalse(
            AlarmAlertSoundPlayer.shouldStopForVolumeBroadcast(
                action = "android.intent.action.OTHER",
                nowElapsedMs = 5_000L,
                ignoreUntilElapsedMs = 0L,
            )
        )
    }
}
