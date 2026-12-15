package com.shilapi.xcertplay

/**
 * Optional: one swipe from the top or bottom edge does not bring hidden system bars back over CarPlay, where
 * the next tap would land on them instead of the dock. Android shows the bars for every such swipe; DiPlay
 * hides them again at once, unless it was the second swipe in a row.
 */
internal class EdgeSwipeGuard {
    private var lastSwipe: Long? = null

    /** The bars were swiped into view at [nowMillis]. True when they may stay. */
    fun swiped(nowMillis: Long): Boolean {
        val previous = lastSwipe
        val second = previous != null && nowMillis - previous in 0..IN_A_ROW_MILLIS
        lastSwipe = if (second) null else nowMillis
        return second
    }

    companion object {
        const val IN_A_ROW_MILLIS = 2_000L
    }
}
