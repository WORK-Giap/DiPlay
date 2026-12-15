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

    /** The canvas point that a touch at view point [x], [y] reaches, through [content] as the touch mapper reads it. */
    private fun canvasPoint(content: CarPlayVideoLayout, x: Float, y: Float): Pair<Float, Float> =
        (x - content.left) / content.width * 720 to (y - content.top) / content.height * 1544

    @Test
    fun onlyAPortraitCanvasGetsALargeDock() {
        assertNull(CarPlayLargeDock.layout(CarPlayVideoLayout(0f, 0f, 1600f, 720f), 1600, 720))
        assertNull(CarPlayLargeDock.layout(CarPlayVideoLayout(0f, 0f, 720f, 720f), 720, 720))
        assertNull(CarPlayLargeDock.layout(CarPlayVideoLayout(0f, 0f, 0f, 0f), 720, 1544))
    }

    @Test
    fun theBandFillsTheBottomOfTheCanvasAndEnlargesTheDockEvenly() {
        assertEquals(1600f, layout.band.top + layout.band.height, 0.01f)
        assertEquals(720f, layout.band.width, 0.01f)
        val across = layout.band.width / layout.source.width
        val down = layout.band.height / (720 * CarPlayLargeDock.DOCK_HEIGHT_OF_WIDTH)
        assertEquals(1 / CarPlayLargeDock.SHOWN_WIDTH_OF_WIDTH, across, 0.001f)
        // The squeezed source is drawn back at the canvas scale times the enlargement, as wide as it is high.
        assertEquals(across, down, 0.001f)
    }

    @Test
    fun theCanvasAboveTheDockFillsTheScreenAboveTheBandSqueezedALittle() {
        val dockTop = 1544 - 720 * CarPlayLargeDock.DOCK_HEIGHT_OF_WIDTH
        assertEquals(layout.band.top, layout.content.top + dockTop * layout.content.height / 1544, 0.01f)
        val squeeze = layout.content.height / normal.height
        assertTrue("squeeze $squeeze", squeeze in 0.95f..0.97f)
        assertEquals(normal.width, layout.content.width, 0f)
    }

    @Test
    fun aTouchOnTheBandReachesThePointOfTheDockItShows() {
        // Home sits near canvas point (52, 1491); the band shows it enlarged from the band's top left corner.
        val enlarge = layout.band.width / (720 * CarPlayLargeDock.SHOWN_WIDTH_OF_WIDTH)
        val dockTop = 1544 - 720 * CarPlayLargeDock.DOCK_HEIGHT_OF_WIDTH
        val x = layout.band.left + 52 * enlarge
        val y = layout.band.top + (1491 - dockTop) * enlarge
        val (canvasX, canvasY) = canvasPoint(layout.content, layout.sourceX(x), layout.sourceY(y))
        assertEquals(52f, canvasX, 0.01f)
        assertEquals(1491f, canvasY, 0.01f)
    }

    @Test
    fun aTouchAboveTheBandReachesTheSameCanvasPointItShows() {
        val (canvasX, canvasY) = canvasPoint(layout.content, 360f, layout.band.top - 1f)
        assertEquals(360f, canvasX, 0.01f)
        assertTrue(canvasY < 1544 - 720 * CarPlayLargeDock.DOCK_HEIGHT_OF_WIDTH)
    }
}
