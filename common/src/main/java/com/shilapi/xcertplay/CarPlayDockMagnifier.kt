package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.view.MotionEvent
import android.view.TextureView
import android.view.View

/**
 * Shows [CarPlayLargeDock]'s band: part of CarPlay's picture again, enlarged, over the picture. It draws the
 * [video] view's own texture, so it copies no frame and shows every frame the video view shows. It lies over
 * the video view at the same place and under the gesture layer, which maps touches on the band with [toPicture].
 */
internal class CarPlayDockMagnifier(context: Context, private val video: TextureView) : View(context) {
    private var band: RectF? = null
    private val sourceToBand = Matrix()
    private val bandToSource = Matrix()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Shows the band of [layout], or nothing when it is null. */
    fun show(layout: CarPlayLargeDock.Layout?) {
        val next = layout?.let { RectF(it.band.left, it.band.top, it.band.left + it.band.width, it.band.top + it.band.height) }
        if (layout != null) {
            sourceToBand.setRectToRect(
                RectF(layout.source.left, layout.source.top, layout.source.left + layout.source.width, layout.source.top + layout.source.height),
                next, Matrix.ScaleToFit.FILL,
            )
            sourceToBand.invert(bandToSource)
        }
        band = next
        visibility = if (next == null) GONE else VISIBLE
        invalidate()
    }

    /**
     * A copy of [event] with its points moved from the band to the point of the picture they show, when the
     * band is shown; the caller recycles it. Null without a band.
     */
    fun toPicture(event: MotionEvent): MotionEvent? {
        if (band == null) return null
        return MotionEvent.obtain(event).also { it.transform(bandToSource) }
    }

    fun bandContains(x: Float, y: Float): Boolean = band?.contains(x, y) == true

    override fun onDraw(canvas: Canvas) {
        val band = band ?: return
        // A texture can only be drawn by the hardware renderer, as the video view itself is.
        if (!canvas.isHardwareAccelerated) return
        canvas.save()
        canvas.clipRect(band)
        canvas.drawColor(Color.BLACK)
        canvas.concat(sourceToBand)
        video.draw(canvas)
        canvas.restore()
    }
}
