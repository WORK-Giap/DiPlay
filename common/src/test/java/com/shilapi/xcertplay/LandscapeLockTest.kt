package com.shilapi.xcertplay

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class LandscapeLockTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("xcertplay_airplay", Context.MODE_PRIVATE)

    @Before fun clearPreferences() = prefs.edit().clear().apply()

    @Test fun freshInstallLeavesTheScreenFree() {
        assertFalse(AirPlayPersistence.loadLockLandscape(context))
    }

    @Test fun choiceRoundTripsWithoutChangingOtherPreferences() {
        AirPlayPersistence.saveFps(context, 60)
        AirPlayPersistence.saveLockLandscape(context, true)
        assertTrue(AirPlayPersistence.loadLockLandscape(context))
        assertEquals(60, AirPlayPersistence.loadFps(context))
        AirPlayPersistence.saveLockLandscape(context, false)
        assertFalse(AirPlayPersistence.loadLockLandscape(context))
    }

    @Test fun lockAsksForEitherLandscapeAndUnlockRestoresTheDeclaredOrientation() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            LandscapeLock.orientationFor(true, ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR,
            LandscapeLock.orientationFor(false, ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            LandscapeLock.orientationFor(false, ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED))
    }

    @Test fun applyTurnsARunningScreenAndBack() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val declared = activity.requestedOrientation

        AirPlayPersistence.saveLockLandscape(activity, true)
        LandscapeLock.apply(activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, activity.requestedOrientation)

        AirPlayPersistence.saveLockLandscape(activity, false)
        LandscapeLock.apply(activity)
        assertEquals(declared, activity.requestedOrientation)
    }
}
