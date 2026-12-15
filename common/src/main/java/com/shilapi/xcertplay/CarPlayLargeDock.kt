package com.shilapi.xcertplay

import com.shilapi.xcertplay.media.CarPlayVideoLayout

/**
 * Optional: a bigger CarPlay dock at the bottom of a portrait screen. There the iPhone draws CarPlay at least
 * about 360 points wide, whatever size or resolution DiPlay declares, so on a phone-sized screen the dock's
 * icons stay about 5 mm wide. DiPlay shows the dock's left part again, enlarged across the bottom of the
 * screen: Home, the clock and the apps. The signal and battery at its right are left out. CarPlay above the
 * dock is squeezed a little to make room, so the band covers nothing of it. A touch on the band goes to the
 * point of the dock it shows. DiPlay draws the band from its own video view, so the iPhone knows nothing of it.
 */
object CarPlayLargeDock {
    /**
     * The dock with its margins at the bottom of the canvas, as a share of the canvas width: the iPhone keeps
     * the width in points, so the dock's height follows the width. Seen with iOS 27 on a 720 x 1544 canvas: a
     * 90 px bar 7 px above the bottom.
     */
    const val DOCK_HEIGHT_OF_WIDTH = 0.145f

    /**
     * The left part of the dock that the band shows, as a share of the canvas width. On that canvas Home ends
     * near 0.1, the clock near 0.25 and three apps, centred, near 0.64; a fourth app would end near 0.69.
     */
    const val SHOWN_WIDTH_OF_WIDTH = 0.7f

    /**
     * In view pixels: [content] is where the whole canvas is drawn, squeezed; [band] is where the enlarged
     * dock is shown; [source] is the part of the drawn picture that the band shows.
     */
    data class Layout(val content: CarPlayVideoLayout, val band: CarPlayVideoLayout, val source: CarPlayVideoLayout) {
        /** The point of the drawn picture that point [x], [y] of the band shows. */
        fun sourceX(x: Float): Float = source.left + (x - band.left) * source.width / band.width
        fun sourceY(y: Float): Float = source.top + (y - band.top) * source.height / band.height
    }

    /**
     * The layout for a [canvasWidth] x [canvasHeight] canvas that is otherwise drawn at [normal], or null when
     * the canvas is not portrait.
     */
    fun layout(normal: CarPlayVideoLayout, canvasWidth: Int, canvasHeight: Int): Layout? {
        if (canvasWidth <= 0 || canvasHeight <= canvasWidth || normal.width <= 0f || normal.height <= 0f) return null
        val pixel = normal.width / canvasWidth
        val dock = canvasWidth * DOCK_HEIGHT_OF_WIDTH
        val shown = canvasWidth * SHOWN_WIDTH_OF_WIDTH
        val bandHeight = dock * pixel * canvasWidth / shown
        // View pixels per canvas pixel, down the squeezed canvas: the canvas above the dock fills the screen
        // above the band.
        val squeezed = (normal.height - bandHeight) / (canvasHeight - dock)
        return Layout(
            content = CarPlayVideoLayout(normal.left, normal.top, normal.width, canvasHeight * squeezed),
            band = CarPlayVideoLayout(normal.left, normal.top + normal.height - bandHeight, normal.width, bandHeight),
            source = CarPlayVideoLayout(normal.left, normal.top + (canvasHeight - dock) * squeezed, shown * pixel, dock * squeezed),
        )
    }
}
