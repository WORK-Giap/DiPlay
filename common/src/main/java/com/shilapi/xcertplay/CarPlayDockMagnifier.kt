package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import com.shilapi.xcertplay.media.CarPlayVideoLayout

/**
 * Shows [CarPlayLargeDock]'s bar over CarPlay's picture: parts of that picture again, enlarged. It draws the
 * [video] view's own texture, so it copies no frame and shows every frame the video view shows. It lies over
 * the video view at the same place and under the gesture layer, which maps touches on the bar with [toPicture].
 */
internal class CarPlayDockMagnifier(context: Context, private val video: TextureView) : View(context) {
    /** A part of the bar, whose edges fade into it: the dock behind the part is not exactly the bar's. */
    private class Drawn(part: CarPlayLargeDock.Part, fade: Float) {
        val shown = part.shown.rect()
        val matrix = part.matrix()
        val symbol = part.symbol
        val across = fadePaint(shown.left, 0f, shown.right, 0f, fade / shown.width())
        val down = fadePaint(0f, shown.top, 0f, shown.bottom, fade / shown.height())
    }

    private var layout: CarPlayLargeDock.Layout? = null
    private var band = RectF()
    private val bar = Path()
    private var glass = emptyList<Pair<RectF, Matrix>>()
    private var parts = emptyList<Drawn>()
    private var touched: Matrix? = null

    /** In night mode the dock's symbols are white. By day they can be black or white, and keep their background. */
    var night = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    private val symbolPaint = Paint().apply {
        // White, and the more opaque the lighter it was: nothing up to 60 %, which the dock stays below even over
        // a satellite map, and all from 85 %.
        val gain = 1 / (0.85f - 0.6f)
        colorFilter = ColorMatrixColorFilter(floatArrayOf(
            0f, 0f, 0f, 0f, 255f,
            0f, 0f, 0f, 0f, 255f,
            0f, 0f, 0f, 0f, 255f,
            0.213f * gain, 0.715f * gain, 0.072f * gain, 0f, -0.6f * gain * 255f,
        ))
    }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(46, 255, 255, 255)
        strokeWidth = resources.displayMetrics.density
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Shows the bar of [layout], or nothing when it is null. */
    fun show(layout: CarPlayLargeDock.Layout?) {
        visibility = if (layout == null) GONE else VISIBLE
        if (layout == this.layout) return
        this.layout = layout
        touched = null
        if (layout != null) {
            band = layout.band.rect()
            bar.reset()
            bar.addRoundRect(layout.bar.rect(), layout.radius, layout.radius, Path.Direction.CW)
            glass = layout.glass.map { it.shown.rect() to it.matrix() }
            parts = layout.parts.map { Drawn(it, layout.fade) }
        }
        invalidate()
    }

    /**
     * A copy of [event] with its points moved from the bar to the part of the picture they show, when the bar
     * is shown; the caller recycles it. A gesture stays with the part it began on. Null without a bar.
     */
    fun toPicture(event: MotionEvent): MotionEvent? {
        val layout = layout ?: return null
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touched = layout.touched(event.x, event.y)?.let { part -> Matrix().also { part.matrix().invert(it) } }
        }
        val matrix = touched ?: return null
        return MotionEvent.obtain(event).also { it.transform(matrix) }
    }

    fun bandContains(x: Float, y: Float): Boolean = layout?.band?.contains(x, y) == true

    override fun onDraw(canvas: Canvas) {
        // A texture can only be drawn by the hardware renderer, as the video view itself is.
        if (layout == null || !canvas.isHardwareAccelerated) return
        canvas.save()
        canvas.clipRect(band)
        canvas.drawColor(Color.BLACK)
        canvas.save()
        canvas.clipPath(bar)
        for ((shown, matrix) in glass) drawVideo(canvas, shown, matrix)
        canvas.restore()
        for (part in parts) {
            val alone = night && part.symbol
            val layer = canvas.saveLayer(part.shown, if (alone) symbolPaint else null)
            drawVideo(canvas, part.shown, part.matrix)
            // A symbol without its background has no edges to fade, and the filter would turn faded pixels white.
            if (!alone) {
                // The whole layer, whose edges lie between pixels.
                canvas.drawPaint(part.across)
                canvas.drawPaint(part.down)
            }
            canvas.restoreToCount(layer)
        }
        canvas.drawPath(bar, rim)
        canvas.restore()
    }

    /** The part of the video view's picture that [matrix] moves to [shown]. */
    private fun drawVideo(canvas: Canvas, shown: RectF, matrix: Matrix) {
        canvas.save()
        canvas.clipRect(shown)
        canvas.concat(matrix)
        video.draw(canvas)
        canvas.restore()
    }

    private companion object {
        fun CarPlayVideoLayout.rect() = RectF(left, top, left + width, top + height)

        fun CarPlayLargeDock.Part.matrix() = Matrix().also {
            it.setRectToRect(source.rect(), shown.rect(), Matrix.ScaleToFit.FILL)
        }

        /** Keeps the middle of what is drawn and lets it fade out over [share] of the way at both ends. */
        fun fadePaint(x0: Float, y0: Float, x1: Float, y1: Float, share: Float) = Paint().apply {
            shader = LinearGradient(x0, y0, x1, y1,
                intArrayOf(Color.TRANSPARENT, Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                floatArrayOf(0f, share, 1 - share, 1f), Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
    }
}
