package com.shilapi.xcertplay

import com.shilapi.xcertplay.media.CarPlayVideoLayout

/**
 * Optional: a bigger CarPlay dock at the bottom of a portrait screen. There the iPhone draws CarPlay at least
 * about 360 points wide, whatever size or resolution DiPlay declares, so on a phone-sized screen the dock's
 * icons stay about 5 mm wide. DiPlay draws its own bar over the iPhone's dock and shows the dock's parts in
 * it again, enlarged: Home at the left, the apps in the middle, and at the right the clock above the signal
 * and battery. CarPlay above the dock is squeezed a little to make room, so the bar covers nothing of it. A
 * touch on a part goes to that part of the iPhone's dock. The parts come from DiPlay's own video view, so the
 * iPhone knows nothing of the bar.
 */
object CarPlayLargeDock {
    /**
     * Everything below is in pixels of a canvas this wide. The iPhone keeps the canvas width in points, so on
     * another canvas its dock keeps these shares of the width. Seen with iOS 27 on a 720 x 1544 canvas.
     */
    private const val REFERENCE_WIDTH = 720f

    /** The iPhone's dock with its margins at the bottom of the canvas: a 90 px bar, 7 px above the bottom. */
    private const val DOCK_HEIGHT = 104.4f

    /** DiPlay's bar and the room around it. */
    private const val BAR_HEIGHT = 140f
    private const val BAR_SIDE_MARGIN = 10f
    private const val BAR_TOP_MARGIN = 8f
    private const val BAR_BOTTOM_MARGIN = 10f
    private const val BAR_RADIUS = 48f
    private const val BAND_HEIGHT = BAR_TOP_MARGIN + BAR_HEIGHT + BAR_BOTTOM_MARGIN

    /** The parts fade into the bar over this length at their edges. */
    private const val FADE = 6f

    /**
     * In view pixels: the [source] part of the drawn picture is shown at [shown]. A [symbol] has one colour,
     * white in night mode, so there it can be shown without the piece of dock behind it.
     */
    data class Part(val source: CarPlayVideoLayout, val shown: CarPlayVideoLayout, val symbol: Boolean = false)

    /**
     * In view pixels: [content] is where the whole canvas is drawn, squeezed; [band] is the strip below it
     * that covers the iPhone's dock. In the band lies the [bar], with corners of [radius]. The bar is
     * filled with [glass], empty pieces of the iPhone's dock, and on it lie the [parts], whose edges fade out
     * over [fade]. [touches] divides the band: a touch in `shown` goes to its point of `source`.
     */
    data class Layout(
        val content: CarPlayVideoLayout,
        val band: CarPlayVideoLayout,
        val bar: CarPlayVideoLayout,
        val radius: Float,
        val glass: List<Part>,
        val parts: List<Part>,
        val fade: Float,
        val touches: List<Part>,
    ) {
        /** Where a touch that begins at [x], [y] goes: the nearest of [touches], or null outside the band. */
        fun touched(x: Float, y: Float): Part? =
            if (band.contains(x, y)) touches.firstOrNull { x < it.shown.left + it.shown.width } ?: touches.last() else null
    }

    /**
     * The layout for a [canvasWidth] x [canvasHeight] canvas that is otherwise drawn at [normal], or null when
     * the canvas is not portrait.
     */
    fun layout(normal: CarPlayVideoLayout, canvasWidth: Int, canvasHeight: Int): Layout? {
        if (canvasWidth <= 0 || canvasHeight <= canvasWidth || normal.width <= 0f || normal.height <= 0f) return null
        val canvas = canvasHeight * REFERENCE_WIDTH / canvasWidth
        val unit = normal.width / REFERENCE_WIDTH
        val bandHeight = BAND_HEIGHT * unit
        val bandTop = normal.top + normal.height - bandHeight
        // View pixels per reference pixel, down the squeezed canvas: the canvas above the dock fills the screen
        // above the band.
        val squeezed = (normal.height - bandHeight) / (canvas - DOCK_HEIGHT)
        val dockMiddle = normal.top + (canvas - DOCK_HEIGHT / 2) * squeezed
        val barMiddle = bandTop + (BAR_TOP_MARGIN + BAR_HEIGHT / 2) * unit

        /** [left]..[right] of the iPhone's dock, from [top] to [bottom] around its middle. */
        fun source(left: Float, right: Float, top: Float, bottom: Float) = CarPlayVideoLayout(
            normal.left + left * unit, dockMiddle + top * squeezed, (right - left) * unit, (bottom - top) * squeezed)
        fun source(left: Float, right: Float, halfHeight: Float) = source(left, right, -halfHeight, halfHeight)

        /** [left]..[right] of the iPhone's dock, [scale] times bigger around [centre], [below] the bar's middle. */
        fun part(left: Float, right: Float, halfHeight: Float, scale: Float, centre: Float, below: Float = 0f): Part {
            val width = (right - left) * scale * unit
            val height = 2 * halfHeight * scale * unit
            return Part(source(left, right, halfHeight), CarPlayVideoLayout(
                normal.left + centre * unit - width / 2, barMiddle + below * unit - height / 2, width, height))
        }

        // Home is 30 px wide around 52.5, the clock about 66 around 144, the three apps 58 each from 257 to 462.
        val home = part(left = 30f, right = 75f, halfHeight = 22f, scale = 1.6f, centre = 98f).copy(symbol = true)
        val apps = part(left = 250f, right = 469f, halfHeight = 36f, scale = 1.6f, centre = 360f)
        val clock = part(left = 103f, right = 185f, halfHeight = 15f, scale = 1.6f, centre = 624f, below = -20f)
            .copy(symbol = true)
        // The signal, network name and battery end at 691 and begin at 559 with "4G"; longer names begin earlier.
        val status = part(left = 538f, right = 699f, halfHeight = 18f, scale = 1f, centre = 617.5f, below = 26f)

        fun left(shown: CarPlayVideoLayout) = (shown.left - normal.left) / unit
        fun right(shown: CarPlayVideoLayout) = left(shown) + shown.width / unit

        /**
         * The bar from [left] to [right], filled with [sourceLeft]..[sourceRight] of the iPhone's dock. The dock
         * is translucent, so its shade changes along it: the piece is the one beside the apps on that side.
         */
        fun glass(left: Float, right: Float, sourceLeft: Float, sourceRight: Float) = Part(
            source(sourceLeft, sourceRight, 38f), CarPlayVideoLayout(normal.left + left * unit,
                barMiddle - BAR_HEIGHT / 2 * unit, (right - left) * unit, BAR_HEIGHT * unit))

        /**
         * The bar above and below the apps, filled with the iPhone's dock above and below its apps: from [inner]
         * to [outer] away from its middle.
         */
        fun glassAroundApps(inner: Float, outer: Float): List<Part> {
            val barTop = barMiddle - BAR_HEIGHT / 2 * unit
            val height = apps.shown.top + FADE * unit - barTop
            return listOf(
                Part(source(250f, 469f, -outer, -inner), CarPlayVideoLayout(apps.shown.left, barTop, apps.shown.width, height)),
                Part(source(250f, 469f, inner, outer), CarPlayVideoLayout(
                    apps.shown.left, barTop + BAR_HEIGHT * unit - height, apps.shown.width, height)),
            )
        }

        /** The whole height of the band from [left] to [right] goes to [part] of the dock. */
        fun touch(left: Float, right: Float, part: CarPlayVideoLayout) = Part(part, CarPlayVideoLayout(
            normal.left + left * unit, bandTop, (right - left) * unit, bandHeight))

        return Layout(
            content = CarPlayVideoLayout(normal.left, normal.top, normal.width, canvas * squeezed),
            band = CarPlayVideoLayout(normal.left, bandTop, normal.width, bandHeight),
            bar = CarPlayVideoLayout(normal.left + BAR_SIDE_MARGIN * unit, bandTop + BAR_TOP_MARGIN * unit,
                normal.width - 2 * BAR_SIDE_MARGIN * unit, BAR_HEIGHT * unit),
            radius = BAR_RADIUS * unit,
            glass = listOf(
                glass(BAR_SIDE_MARGIN, left(apps.shown) + FADE, 196f, 250f),
                glass(right(apps.shown) - FADE, REFERENCE_WIDTH - BAR_SIDE_MARGIN, 469f, 534f),
            ) + glassAroundApps(inner = 32f, outer = 41f),
            parts = listOf(home, apps, clock, status),
            fade = FADE * unit,
            // Home and the apps are hit anywhere above and below them too, as a driver aims badly.
            touches = listOf(
                touch(0f, left(apps.shown), source(40f, 65f, 12f)),
                touch(left(apps.shown), right(apps.shown), source(250f, 469f, 26f)),
                touch(right(apps.shown), REFERENCE_WIDTH, source(538f, 699f, 18f)),
            ),
        )
    }
}
