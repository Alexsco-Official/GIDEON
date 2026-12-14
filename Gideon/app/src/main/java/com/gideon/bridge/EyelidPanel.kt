package com.gideon.bridge

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader

/**
 * One curved metallic "eyelid" arc panel, matching the app icon's
 * armored eye-socket shape — a thick curved band with a brushed-metal
 * gradient and a seam line for the segmented-armor look. Two
 * instances (top and bottom) frame the iris.
 *
 * Honest note: this is a stylized approximation, not a pixel-perfect
 * recreation of the icon's eye-shaped (almond) socket — that shape
 * needs bezier curves with pointed corners, which isn't something I
 * can get right blind without visual iteration. Circular arcs capture
 * the same visual language (curved metal panels, brushed-gradient,
 * seam line) reliably; if you want the exact almond shape later, that's
 * a good next refinement once you can see this render.
 */
class EyelidPanel(
    private val isTop: Boolean,
    private val radius: Float,
    private val thickness: Float
) {
    var alpha = 0f
    var sweepProgress = 0f // 0..1, how much of the arc has swept into place

    private val path = Path()
    private val outerRect = RectF()
    private val innerRect = RectF()
    private val midRect = RectF()
    private var gradient: LinearGradient? = null
    private var lastCx = -1f
    private var lastCy = -1f

    fun draw(canvas: Canvas, cx: Float, cy: Float, paint: Paint) {
        if (alpha <= 0f || sweepProgress <= 0f) return

        if (gradient == null || cx != lastCx || cy != lastCy) {
            gradient = LinearGradient(
                cx - radius, cy - radius, cx + radius, cy - radius + thickness,
                intArrayOf(0xFFD8DEE8.toInt(), 0xFF8A93A6.toInt(), 0xFFC5CCDA.toInt()),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            lastCx = cx; lastCy = cy
        }

        val startAngle = if (isTop) 200f else 20f
        val fullSweep = 140f
        val sweep = fullSweep * sweepProgress
        val actualSweep = if (isTop) -sweep else sweep

        val outerR = radius
        val innerR = radius - thickness
        outerRect.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        innerRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)

        path.reset()
        path.arcTo(outerRect, startAngle, actualSweep, false)
        path.arcTo(innerRect, startAngle + actualSweep, -actualSweep, false)
        path.close()

        paint.shader = gradient
        paint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        paint.style = Paint.Style.FILL
        canvas.drawPath(path, paint)
        paint.shader = null

        // seam line — the segmented-armor look
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = 0xFF5A6478.toInt()
        paint.alpha = (alpha * 180).toInt().coerceIn(0, 255)
        val midR = (outerR + innerR) / 2f
        midRect.set(cx - midR, cy - midR, cx + midR, cy + midR)
        canvas.drawArc(midRect, startAngle, actualSweep, false, paint)
        paint.style = Paint.Style.FILL
    }
}
