package com.shilapi.xcertplay

import com.shilapi.xcertplay.media.CarPlayVideoLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPlayLargeDockTest {
    // A 720 x 1600 phone in portrait shows a 720 x 1544 canvas below its 56 px cutout.
    private val normal = CarPlayVideoLayout(0f, 56f, 720f, 1544f)
    private val layout = CarPlayLargeDock.layout(normal, 720, 1544)!!
    private val home = layout.parts[0].shown
    private val apps = layout.parts[1].shown
    private val clock = layout.parts[2].shown
    private val status = layout.parts[3].shown

    private val CarPlayVideoLayout.right get() = left + width
    private val CarPlayVideoLayout.bottom get() = top + height
    private val CarPlayVideoLayout.centre get() = left + width / 2

    /** The canvas point that a touch at view point [x], [y] reaches, through `content` as the touch mapper reads it. */
    private fun canvasPoint(x: Float, y: Float): Pair<Float, Float> =
        (x - layout.content.left) / layout.content.width * 720 to (y - layout.content.top) / layout.content.height * 1544

    private fun touchedCanvasPoint(x: Float, y: Float): Pair<Float, Float> {
        val part = layout.touched(x, y)!!
        return canvasPoint(
            part.source.left + (x - part.shown.left) / part.shown.width * part.source.width,
            part.source.top + (y - part.shown.top) / part.shown.height * part.source.height,
        )
    }

    @Test
    fun onlyAPortraitCanvasGetsALargeDock() {
        assertNull(CarPlayLargeDock.layout(CarPlayVideoLayout(0f, 0f, 1600f, 720f), 1600, 720))
        assertNull(CarPlayLargeDock.layout(CarPlayVideoLayout(0f, 0f, 720f, 720f), 720, 720))
        assertNull(CarPlayLargeDock.layout(CarPlayVideoLayout(0f, 0f, 0f, 0f), 720, 1544))
    }

    @Test
    fun theAppsAreInTheMiddleHomeAtTheLeftAndTheClockAboveTheStatusAtTheRight() {
        assertEquals(360f, apps.centre, 0.5f)
        assertTrue(home.right <= apps.left)
        assertTrue(clock.left >= apps.right)
        // The status part begins with room for a longer network name than "4G"; only that may reach the apps.
        assertTrue(status.left + 21 >= apps.right - 11)
        assertTrue(clock.bottom <= status.top)
    }

    @Test
    fun everythingLiesInsideTheBarAndTheBarInsideTheScreen() {
        for (part in layout.parts.map { it.shown }) {
            assertTrue("$part", part.left >= layout.bar.left && part.right <= layout.bar.right)
            assertTrue("$part", part.top >= layout.bar.top && part.bottom <= layout.bar.bottom)
        }
        assertTrue(layout.bar.left > normal.left && layout.bar.right < normal.right)
        assertTrue(layout.bar.top > layout.band.top && layout.bar.bottom < normal.bottom)
        assertEquals(normal.bottom, layout.band.bottom, 0.01f)
    }

    @Test
    fun thePartsAreEnlargedAsMuchAcrossAsDown() {
        val squeeze = layout.content.height / normal.height
        for ((part, scale) in layout.parts.zip(listOf(1.6f, 1.6f, 1.6f, 1f))) {
            assertEquals(scale, part.shown.width / part.source.width, 0.001f)
            assertEquals(scale, part.shown.height / (part.source.height / squeeze), 0.001f)
        }
    }

    @Test
    fun theGlassShowsNoContentOfTheDock() {
        val (before, after) = layout.glass.take(2).map { it.source }
        // On the iPhone's dock the clock ends by 182, the apps are at 257..462 and the signal begins at 540.
        assertTrue(before.left >= 182f && before.right <= 257f)
        assertTrue(after.left >= 462f && after.right <= 540f)
        // The apps reach 29 px up and down from the middle of the dock.
        val middle = layout.parts[1].source.let { it.top + it.height / 2 }
        for (around in layout.glass.drop(2).map { it.source }) {
            assertTrue(around.bottom <= middle - 29 || around.top >= middle + 29)
        }
    }

    @Test
    fun homeAndTheClockAreSymbolsAndTheColouredPartsAreNot() {
        assertEquals(listOf(true, false, true, false), layout.parts.map { it.symbol })
    }

    @Test
    fun theGlassFillsTheBarEverywhereButBehindTheApps() {
        val shown = layout.glass.map { it.shown }
        for (x in generateSequence(layout.bar.left + 1) { it + 3 }.takeWhile { it < layout.bar.right }) {
            for (y in generateSequence(layout.bar.top + 0.5f) { it + 2 }.takeWhile { it < layout.bar.bottom }) {
                val underApps = x >= apps.left + layout.fade && x <= apps.right - layout.fade &&
                    y >= apps.top + layout.fade && y <= apps.bottom - layout.fade
                assertTrue("$x, $y", underApps || shown.any { it.contains(x, y) })
            }
        }
    }

    @Test
    fun theCanvasAboveTheDockFillsTheScreenAboveTheBandSqueezedALittle() {
        val (_, canvasY) = canvasPoint(360f, layout.band.top)
        assertEquals(1544 - 104.4f, canvasY, 0.01f)
        val squeeze = layout.content.height / normal.height
        assertTrue("squeeze $squeeze", squeeze in 0.95f..0.97f)
        assertEquals(normal.width, layout.content.width, 0f)
    }

    @Test
    fun aTouchOnAnAppReachesItAlsoAboveAndBelowTheIcon() {
        // The middles of the three icons on the iPhone's dock, whose row is 52 px above the bottom of the canvas.
        for (icon in listOf(285.5f, 359.5f, 433.5f)) {
            val x = apps.centre + (icon - 359.5f) * 1.6f
            for (y in listOf(layout.band.top + 2, layout.bar.top + layout.bar.height / 2, layout.band.bottom - 2)) {
                val (canvasX, canvasY) = touchedCanvasPoint(x, y)
                assertEquals(icon, canvasX, 1f)
                assertTrue("$canvasY", canvasY in 1492f - 29..1492f + 29)
            }
        }
    }

    @Test
    fun aTouchAnywhereLeftOfTheAppsReachesHome() {
        for (x in listOf(1f, home.centre, apps.left - 1)) {
            val (canvasX, canvasY) = touchedCanvasPoint(x, layout.band.bottom - 1)
            assertTrue("$canvasX", canvasX in 38f..67f)
            assertTrue("$canvasY", canvasY in 1477f..1507f)
        }
    }

    @Test
    fun onlyATouchOnTheBandGoesToTheDock() {
        assertNull(layout.touched(360f, layout.band.top - 1))
        assertEquals(layout.touches.last(), layout.touched(719f, layout.band.bottom - 1))
    }

    @Test
    fun anotherCanvasKeepsTheSharesOfTheWidth() {
        val other = CarPlayLargeDock.layout(CarPlayVideoLayout(0f, 84f, 1080f, 2316f), 1080, 2316)!!
        for ((a, b) in layout.parts.zip(other.parts)) {
            assertEquals(a.shown.left * 1.5f, b.shown.left, 0.01f)
            assertEquals(a.shown.width * 1.5f, b.shown.width, 0.01f)
            assertEquals(a.shown.top * 1.5f, b.shown.top, 0.1f)
        }
    }
}
