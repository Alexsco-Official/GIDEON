package com.gideon.bridge

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.random.Random

/**
 * Draws short-lived jagged "electric arc" bolts between two points.
 *
 * Uses BlurMaskFilter for the glow, which requires the HOST VIEW to
 * be on a software layer (View.setLayerType(LAYER_TYPE_SOFTWARE, ...))
 * — BlurMaskFilter is not supported on a hardware-accelerated canvas.
 * GideonSplashView only applies that layer type on API < 31, and uses
 * RenderEffect instead on API 31+ (the two are mutually exclusive —
 * see the comment in GideonSplashView for why). On API 31+ this class
 * still draws the arcs, just without the extra blur — sharper lines,
 * still fully functional, and the view-level RenderEffect blur picks
 * up the slack.
 */
class ElectricArcRenderer(useBlurGlow: Boolean) {

    private class Arc(
        var x1: Float, var y1: Float, var x2: Float, var y2: Float,
        var life: Float = 0f, var lifeSpan: Float = 0.22f
    )

    // fixed small pool — arcs are brief and infrequent, but still
    // pooled for consistency with the rest of the system
    private val pool = Array(24) { Arc(0f, 0f, 0f, 0f) }
    private val activeFlags = BooleanArray(pool.size)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = 0xFF9BC4FF.toInt()
        if (useBlurGlow) {
            maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL)
        }
    }
    private val flickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = 0xFFFFFFFF.toInt()
    }
    private val path = Path()
    private val flickerPath = Path()

    fun trigger(x1: Float, y1: Float, x2: Float, y2: Float) {
        val slot = activeFlags.indexOfFirst { !it }
        if (slot == -1) return
        val arc = pool[slot]
        arc.x1 = x1; arc.y1 = y1; arc.x2 = x2; arc.y2 = y2
        arc.life = 0f
        activeFlags[slot] = true
    }

    fun update(dtSeconds: Float) {
        for (i in pool.indices) {
            if (!activeFlags[i]) continue
            pool[i].life += dtSeconds
            if (pool[i].life >= pool[i].lifeSpan) activeFlags[i] = false
        }
    }

    private fun jaggedPath(target: Path, x1: Float, y1: Float, x2: Float, y2: Float, jitterAmount: Float) {
        target.reset()
        target.moveTo(x1, y1)
        val segments = 6
        for (s in 1 until segments) {
            val f = s / segments.toFloat()
            val jitter = (Random.nextFloat() - 0.5f) * jitterAmount
            val nx = x1 + (x2 - x1) * f + jitter
            val ny = y1 + (y2 - y1) * f + jitter
            target.lineTo(nx, ny)
        }
        target.lineTo(x2, y2)
    }

    fun draw(canvas: Canvas) {
        for (i in pool.indices) {
            if (!activeFlags[i]) continue
            val arc = pool[i]
            val t = arc.life / arc.lifeSpan
            val baseAlpha = ((1f - t) * 255).toInt().coerceIn(0, 255)

            paint.alpha = baseAlpha
            jaggedPath(path, arc.x1, arc.y1, arc.x2, arc.y2, jitterAmount = 14f)
            canvas.drawPath(path, paint)

            // second, thinner, whiter pass with independent jitter — the
            // two slightly-mismatched bolts read as electric flicker
            // rather than one clean, static line
            flickerPaint.alpha = (baseAlpha * 0.6f).toInt().coerceIn(0, 255)
            jaggedPath(flickerPath, arc.x1, arc.y1, arc.x2, arc.y2, jitterAmount = 20f)
            canvas.drawPath(flickerPath, flickerPaint)
        }
    }
}
