package com.shilapi.xcertplay

import android.app.Activity
import android.content.pm.ActivityInfo

/**
 * Keeps DiPlay's own screens in the orientation the driver picks under "Screen orientation".
 *
 * A phone or tablet used as the car screen can be mounted landscape or upright, lie flat, or run a
 * system that resets Android's rotation lock at every boot. Landscape and Portrait ask for that
 * orientation on each DiPlay screen, either way up, so the screen keeps it without a system setting.
 * Follow sensor gives each screen back the orientation its manifest declares.
 */
object ScreenOrientationLock {
    /** Stable preference values; never persist enum ordinals. The order is the order in Settings. */
    enum class Choice(val key: String) {
        LANDSCAPE("landscape"),
        PORTRAIT("portrait"),
        SENSOR("sensor");

        companion object {
            fun fromKey(key: String?): Choice? = entries.firstOrNull { it.key == key }
        }
    }

    fun choice(activity: Activity): Choice = AirPlayPersistence.loadScreenOrientation(activity)

    /** Applies the saved choice to [activity]. Call it from onCreate and onResume. */
    fun apply(activity: Activity) {
        val wanted = orientationFor(choice(activity), declaredOrientation(activity))
        if (activity.requestedOrientation != wanted) {
            runCatching { activity.requestedOrientation = wanted }
        }
    }

    /** The orientation to request for [choice]; Follow sensor keeps the manifest's own value. */
    fun orientationFor(choice: Choice, declared: Int): Int = when (choice) {
        Choice.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        Choice.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        Choice.SENSOR -> declared
    }

    @Suppress("DEPRECATION")
    private fun declaredOrientation(activity: Activity): Int = runCatching {
        activity.packageManager.getActivityInfo(activity.componentName, 0).screenOrientation
    }.getOrDefault(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
}
