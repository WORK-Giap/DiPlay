package com.shilapi.xcertplay

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Turns ColorOS "High performance mode" back on after each boot.
 *
 * ColorOS keeps the mode only in a non-persistent system property, so it is off after every restart,
 * and only its own Battery screen can turn it on. When the driver opts in, this service opens that
 * screen once per connection (that is, once per boot), turns the switch on, accepts the confirmation
 * and returns to DiPlay. It reads and touches only the Battery app's windows.
 */
class HighPerformanceKeeperService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var deadline = 0L
    private var lastAction = 0L
    private var scrolls = 0
    private var bootChecks = 0
    private var switchClicked = false
    private var switchClickTime = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        // The system keeps this service running, so it hosts the car power watcher too.
        CarPower.attach(this)
        // With no screen lock set, "lock screen" only turns the display off.
        if (Build.VERSION.SDK_INT >= 28) {
            CarPower.screenOff = { performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }
        }
        handler.postDelayed(::start, START_DELAY_MILLIS)
    }

    private fun start() {
        if (!AirPlayPersistence.loadKeepHighPerformance(this) || !isColorOsBattery(this)) return
        if (isHighPerformanceOn()) {
            Log.i(TAG, "High performance mode is already on")
            return
        }
        // DiPlay's own boot launch arrives late and would cover the Battery screen halfway through.
        // Wait for it and for CarPlay to settle; Back then returns to CarPlay.
        if (AirPlayPersistence.loadAutoStartOnBoot(this)) {
            val sinceLaunch = StartupDiagnosticSnapshot.millisSinceReceivedThisBoot(this)
            if (sinceLaunch == null && bootChecks++ < MAX_BOOT_CHECKS) {
                handler.postDelayed(::start, BOOT_CHECK_MILLIS)
                return
            }
            if (sinceLaunch != null && sinceLaunch < SETTLE_MILLIS) {
                handler.postDelayed(::start, SETTLE_MILLIS - sinceLaunch)
                return
            }
        }
        val opened = runCatching {
            startActivity(Intent(ACTION_BATTERY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        if (!opened) {
            Log.w(TAG, "Could not open the Battery screen")
            return
        }
        Log.i(TAG, "Opened the Battery screen to turn High performance mode on")
        deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        scrolls = 0
        switchClicked = false
        handler.postDelayed(::giveUpIfPending, TIMEOUT_MILLIS)
        handler.postDelayed(tick, TICK_MILLIS)
    }

    /** Checks the screen on a timer too: the Battery app sends no event after its dialog closes. */
    private val tick = object : Runnable {
        override fun run() {
            if (!pending()) return
            step()
            handler.postDelayed(this, TICK_MILLIS)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !pending()) return
        if (event.packageName?.toString() != GUARD_PACKAGE) return
        step()
    }

    private fun step() {
        val now = SystemClock.uptimeMillis()
        if (now - lastAction < ACTION_GAP_MILLIS) return
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        try {
            if (root.packageName?.toString() != GUARD_PACKAGE) return
            if (switchClicked && clickConfirm(root)) {
                lastAction = now
                return
            }
            val state = switchState(root)
            when (state) {
                true -> finish("High performance mode is on")
                // Wait for the confirmation dialog before clicking the switch a second time.
                false -> if ((!switchClicked || now - switchClickTime > RECLICK_MILLIS) && clickSwitchRow(root)) {
                    switchClicked = true
                    switchClickTime = now
                    lastAction = now
                    Log.i(TAG, "Clicked the High performance mode switch")
                }
                null -> if (scrolls < MAX_SCROLLS && scrollForward(root)) {
                    scrolls++
                    lastAction = now
                }
            }
            if (state != true && switchClicked && isHighPerformanceOn()) finish("High performance mode is on")
        } finally {
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        CarPower.screenOff = null
        super.onDestroy()
    }

    private fun pending() = deadline != 0L && SystemClock.uptimeMillis() < deadline

    private fun giveUpIfPending() {
        if (deadline == 0L) return
        Log.w(TAG, "Gave up turning High performance mode on")
        finish(null)
    }

    private fun finish(message: String?) {
        if (deadline == 0L) return
        deadline = 0L
        message?.let { Log.i(TAG, it) }
        handler.removeCallbacksAndMessages(null)
        // Back only closes the Battery screen: pressed over CarPlay it would leave CarPlay.
        val battery = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull() == GUARD_PACKAGE
        if (battery) performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({
            // Back usually returns to CarPlay. Open DiPlay only when something else is in front.
            val front = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            Log.i(TAG, "In front after Back: $front")
            if (!battery || front == packageName) return@postDelayed
            runCatching {
                startActivity(Intent(this, DiPlayActivity::class.java)
                    .setAction(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }, RETURN_DELAY_MILLIS)
    }

    /** The switch next to the High performance title: true or false, or null when it is not on screen. */
    private fun switchState(root: AccessibilityNodeInfo): Boolean? {
        val row = findRow(root) ?: return null
        try {
            return findSwitch(row)?.let { switch ->
                try { switch.isChecked } finally { @Suppress("DEPRECATION") switch.recycle() }
            }
        } finally {
            @Suppress("DEPRECATION")
            row.recycle()
        }
    }

    private fun clickSwitchRow(root: AccessibilityNodeInfo): Boolean {
        val row = findRow(root) ?: return false
        try {
            return row.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } finally {
            @Suppress("DEPRECATION")
            row.recycle()
        }
    }

    /** The clickable preference row that holds the High performance title. */
    private fun findRow(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val titles = titleTexts()
        var found: AccessibilityNodeInfo? = null
        visit(root) { node ->
            val text = node.text?.toString()?.trim()
            if (node.viewIdResourceName == "android:id/title" && text != null && titles.any { it.equals(text, true) }) {
                var current: AccessibilityNodeInfo? = AccessibilityNodeInfo.obtain(node)
                var depth = 0
                while (current != null && !current.isClickable && depth < 4) {
                    val parent = current.parent
                    @Suppress("DEPRECATION")
                    current.recycle()
                    current = parent
                    depth++
                }
                found = current?.takeIf { it.isClickable }
                true
            } else false
        }
        return found
    }

    private fun findSwitch(row: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var found: AccessibilityNodeInfo? = null
        visit(row) { node ->
            if (node.isCheckable && (node.viewIdResourceName == "android:id/switch_widget" ||
                    node.className?.toString()?.endsWith("Switch") == true)) {
                found = AccessibilityNodeInfo.obtain(node)
                true
            } else false
        }
        return found
    }

    /** The confirmation dialog's positive button. */
    private fun clickConfirm(root: AccessibilityNodeInfo): Boolean {
        val labels = confirmTexts()
        return visit(root) { node ->
            val label = node.text?.toString()?.trim()
            node.isEnabled && node.isClickable &&
                (node.viewIdResourceName == "android:id/button1" || (label != null && labels.any { it.equals(label, true) })) &&
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK).also { if (it) Log.i(TAG, "Confirmed High performance mode") }
        }
    }

    private fun scrollForward(root: AccessibilityNodeInfo): Boolean = visit(root) { node ->
        node.isScrollable && node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
    }

    private fun titleTexts(): List<String> = guardStrings(TITLE_STRINGS) + DEFAULT_TITLES

    private fun confirmTexts(): List<String> = guardStrings(CONFIRM_STRINGS) + DEFAULT_CONFIRMS

    /** Texts from the Battery app itself, so the match follows the phone's language. */
    private fun guardStrings(names: List<String>): List<String> = runCatching {
        val resources = packageManager.getResourcesForApplication(GUARD_PACKAGE)
        names.mapNotNull { name ->
            val id = resources.getIdentifier(name, "string", GUARD_PACKAGE)
            if (id == 0) null else runCatching { resources.getString(id).trim() }.getOrNull()
        }
    }.getOrDefault(emptyList())

    private fun visit(node: AccessibilityNodeInfo, depth: Int = 0, action: (AccessibilityNodeInfo) -> Boolean): Boolean {
        if (depth > 32) return false
        if (action(node)) return true
        for (i in 0 until node.childCount) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            try {
                if (visit(child, depth + 1, action)) return true
            } finally {
                @Suppress("DEPRECATION")
                child.recycle()
            }
        }
        return false
    }

    companion object {
        private const val TAG = "HighPerfKeeper"
        const val GUARD_PACKAGE = "com.coloros.oppoguardelf"
        private const val ACTION_BATTERY = Intent.ACTION_POWER_USAGE_SUMMARY
        private const val PROPERTY = "sys.oppo.high.performance"
        private const val START_DELAY_MILLIS = 6_000L
        private const val TIMEOUT_MILLIS = 30_000L
        private const val ACTION_GAP_MILLIS = 400L
        private const val RECLICK_MILLIS = 3_000L
        private const val RETURN_DELAY_MILLIS = 600L
        private const val TICK_MILLIS = 700L
        private const val BOOT_CHECK_MILLIS = 2_000L
        private const val MAX_BOOT_CHECKS = 45
        private const val SETTLE_MILLIS = 10_000L
        private const val MAX_SCROLLS = 6
        private val TITLE_STRINGS = listOf("high_performance_title", "high_performance_mode", "high_performance_switch")
        private val CONFIRM_STRINGS = listOf("high_performance_yes")
        private val DEFAULT_TITLES = listOf("High performance mode", "高性能模式")
        private val DEFAULT_CONFIRMS = listOf("OK", "确定")

        fun isColorOsBattery(context: Context): Boolean =
            runCatching { context.packageManager.getPackageInfo(GUARD_PACKAGE, 0); true }.getOrDefault(false)

        /** "1" while the mode is on; empty when the property cannot be read, which counts as off. */
        fun isHighPerformanceOn(): Boolean = runCatching {
            val get = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
            get.invoke(null, PROPERTY) as String
        }.getOrNull() == "1"

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = ComponentName(context, HighPerformanceKeeperService::class.java)
            val splitter = TextUtils.SimpleStringSplitter(':').apply { setString(enabled) }
            return splitter.any {
                it.equals(me.flattenToString(), true) || it.equals(me.flattenToShortString(), true)
            }
        }
    }
}
