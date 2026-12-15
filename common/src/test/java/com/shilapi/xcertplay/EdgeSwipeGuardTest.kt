package com.shilapi.xcertplay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeSwipeGuardTest {
    private val guard = EdgeSwipeGuard()

    @Test fun onlyTheSecondSwipeInARowShowsTheBars() {
        assertFalse(guard.swiped(10_000))
        assertTrue(guard.swiped(11_000))
        // The next swipe starts over.
        assertFalse(guard.swiped(11_500))
    }

    @Test fun twoSwipesFarApartAreTwoAccidents() {
        assertFalse(guard.swiped(10_000))
        assertFalse(guard.swiped(10_001 + EdgeSwipeGuard.IN_A_ROW_MILLIS))
        assertTrue(guard.swiped(10_001 + 2 * EdgeSwipeGuard.IN_A_ROW_MILLIS))
    }
}
