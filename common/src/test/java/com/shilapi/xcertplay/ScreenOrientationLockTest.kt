package com.shilapi.xcertplay

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import com.shilapi.xcertplay.ScreenOrientationLock.Choice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class ScreenOrientationLockTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("xcertplay_airplay", Context.MODE_PRIVATE)

    @Before fun clearPreferences() = prefs.edit().clear().apply()

    @Test fun freshInstallFollowsTheSensor() {
        assertEquals(Choice.SENSOR, AirPlayPersistence.loadScreenOrientation(context))
    }

    @Test fun theOlderLandscapeLockReadsAsLandscapeUntilAChoiceIsSaved() {
        prefs.edit().putBoolean("lock_landscape", true).apply()
        assertEquals(Choice.LANDSCAPE, AirPlayPersistence.loadScreenOrientation(context))

        AirPlayPersistence.saveScreenOrientation(context, Choice.PORTRAIT)
        assertEquals(Choice.PORTRAIT, AirPlayPersistence.loadScreenOrientation(context))
        assertFalse(prefs.contains("lock_landscape"))
    }

    @Test fun theOlderLockOffReadsAsFollowSensor() {
        prefs.edit().putBoolean("lock_landscape", false).apply()
        assertEquals(Choice.SENSOR, AirPlayPersistence.loadScreenOrientation(context))
    }

    @Test fun everyChoiceRoundTripsWithoutChangingOtherPreferences() {
        AirPlayPersistence.saveFps(context, 60)
        for (choice in Choice.entries) {
            AirPlayPersistence.saveScreenOrientation(context, choice)
            assertEquals(choice, AirPlayPersistence.loadScreenOrientation(context))
            assertEquals(choice.key, prefs.getString("screen_orientation", null))
        }
        assertEquals(60, AirPlayPersistence.loadFps(context))
    }

    @Test fun anUnknownStoredValueFallsBackToFollowSensor() {
        prefs.edit().putString("screen_orientation", "diagonal").apply()
        assertEquals(Choice.SENSOR, AirPlayPersistence.loadScreenOrientation(context))
    }

    @Test fun landscapeAndPortraitAllowEitherWayUpAndSensorKeepsTheDeclaredOrientation() {
        val declared = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            ScreenOrientationLock.orientationFor(Choice.LANDSCAPE, declared))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            ScreenOrientationLock.orientationFor(Choice.PORTRAIT, declared))
        assertEquals(declared, ScreenOrientationLock.orientationFor(Choice.SENSOR, declared))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            ScreenOrientationLock.orientationFor(Choice.SENSOR, ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED))
    }

    @Test fun applyTurnsARunningScreenAndBack() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val declared = activity.requestedOrientation

        AirPlayPersistence.saveScreenOrientation(activity, Choice.LANDSCAPE)
        ScreenOrientationLock.apply(activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, activity.requestedOrientation)

        AirPlayPersistence.saveScreenOrientation(activity, Choice.PORTRAIT)
        ScreenOrientationLock.apply(activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, activity.requestedOrientation)

        AirPlayPersistence.saveScreenOrientation(activity, Choice.SENSOR)
        ScreenOrientationLock.apply(activity)
        assertEquals(declared, activity.requestedOrientation)
    }
}
