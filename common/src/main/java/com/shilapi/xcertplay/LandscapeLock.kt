package com.shilapi.xcertplay

import android.app.Activity
import android.content.pm.ActivityInfo

/**
 * Keeps DiPlay's own screens in landscape when the driver turns on "Lock landscape".
 *
 * A phone or tablet used as the car screen can stand upright, lie flat, or run a system that resets
 * Android's rotation lock at every boot. The lock asks for sensor landscape on each DiPlay screen, so
 * the screen stays landscape in either direction without a system setting. When the lock is off, each
 * screen goes back to the orientation its manifest declares.
 */
object LandscapeLock {
    const val LOCKED_ORIENTATION = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

    fun enabled(activity: Activity): Boolean = AirPlayPersistence.loadLockLandscape(activity)

    /** Applies the saved choice to [activity]. Call it from onCreate and onResume. */
    fun apply(activity: Activity) {
        val wanted = orientationFor(enabled(activity), declaredOrientation(activity))
        if (activity.requestedOrientation != wanted) {
            runCatching { activity.requestedOrientation = wanted }
        }
    }

    /** The orientation to request: sensor landscape when locked, else the manifest's own value. */
    fun orientationFor(locked: Boolean, declared: Int): Int = if (locked) LOCKED_ORIENTATION else declared

    @Suppress("DEPRECATION")
    private fun declaredOrientation(activity: Activity): Int = runCatching {
        activity.packageManager.getActivityInfo(activity.componentName, 0).screenOrientation
    }.getOrDefault(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
}
