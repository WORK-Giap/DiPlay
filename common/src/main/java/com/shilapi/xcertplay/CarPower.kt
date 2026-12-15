package com.shilapi.xcertplay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log

/**
 * Treats external power as the car's ignition, for a phone that charges only while the car runs.
 *
 * When power is cut, DiPlay ends CarPlay at once, so the iPhone goes back to its own speaker and screen,
 * and DiPlay does not connect on its own until power returns. After [SCREEN_OFF_MILLIS] the screen turns
 * off. When power returns, DiPlay opens and connects, also after the short cut while the engine cranks.
 *
 * Android does not deliver power broadcasts to manifest receivers, so a running component must
 * [attach] this. The DiPlay High performance accessibility service keeps the process running for it,
 * and turns the screen off through [screenOff].
 */
internal object CarPower {
    const val EXTRA_CONNECT = "com.shihab.diplay.CONNECT_ON_CAR_POWER"

    /** DiPlayActivity is exported. Only this process knows the token, so only its own launch can connect. */
    internal val launchToken: String = java.util.UUID.randomUUID().toString()

    /** Turns the screen off. Set by the accessibility service while it runs; an app cannot do this alone. */
    @Volatile var screenOff: (() -> Boolean)? = null

    private const val TAG = "DiPlayCarPower"
    private const val SCREEN_OFF_MILLIS = 10_000L
    /** One launch per power-on: DiPlay has no session yet between its launch and the connection start. */
    private const val RELAUNCH_GAP_MILLIS = 20_000L

    private val handler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var lastLaunch = 0L

    /**
     * Follows the power broadcasts themselves. The sticky battery state can still say "plugged" when
     * ACTION_POWER_DISCONNECTED arrives, so it only seeds this value.
     */
    @Volatile private var powered = true

    @Synchronized
    fun attach(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        powered = hasExternalPower(app)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        runCatching { app.registerReceiver(receiver, filter) }
            .onFailure { Log.w(TAG, "Could not watch car power: ${it.javaClass.simpleName}") }
    }

    /** False while DiPlay follows car power and the car is off: DiPlay must not connect on its own then. */
    fun allowsAutoConnect(context: Context): Boolean =
        !AirPlayPersistence.loadFollowCarPower(context) ||
            (if (appContext != null) powered else hasExternalPower(context))

    private fun hasExternalPower(context: Context): Boolean = runCatching {
        val battery = context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    }.getOrDefault(true)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.removeCallbacks(screenOffAfterCarOff)
            when (intent.action) {
                Intent.ACTION_POWER_DISCONNECTED -> {
                    powered = false
                    lastLaunch = 0L
                    carOff(context.applicationContext)
                    handler.postDelayed(screenOffAfterCarOff, SCREEN_OFF_MILLIS)
                }
                Intent.ACTION_POWER_CONNECTED -> {
                    powered = true
                    carOn(context.applicationContext)
                }
            }
        }
    }

    private fun carOff(context: Context) {
        if (!AirPlayPersistence.loadFollowCarPower(context) || !CarPlayBackgroundSession.hasSession()) return
        Log.i(TAG, "Car power is off: ending CarPlay")
        // Power may come back while the session closes, as when the engine cranks: connect again then.
        CarPlayBackgroundSession.stop { handler.post { if (powered) carOn(context) } }
    }

    private val screenOffAfterCarOff = Runnable {
        val context = appContext ?: return@Runnable
        if (powered || !AirPlayPersistence.loadFollowCarPower(context)) return@Runnable
        val power = context.getSystemService(PowerManager::class.java)
        if (power?.isInteractive == false) return@Runnable
        val turnedOff = screenOff?.invoke() ?: false
        Log.i(TAG, if (turnedOff) "Car power is off: screen off" else "Car power is off: could not turn the screen off")
    }

    private fun carOn(context: Context) {
        if (!powered || !AirPlayPersistence.loadFollowCarPower(context)) return
        // CarPlay is already running or closing; a closing session calls this again when it is done.
        if (CarPlayBackgroundSession.hasSession()) return
        val now = SystemClock.elapsedRealtime()
        if (lastLaunch != 0L && now - lastLaunch < RELAUNCH_GAP_MILLIS) return
        lastLaunch = now
        Log.i(TAG, "Car power is on: opening DiPlay")
        val launch = Intent(context, DiPlayActivity::class.java).apply {
            putExtra(EXTRA_CONNECT, launchToken)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { context.startActivity(launch) }
            .onFailure { Log.w(TAG, "Could not open DiPlay: ${it.javaClass.simpleName}") }
    }
}
