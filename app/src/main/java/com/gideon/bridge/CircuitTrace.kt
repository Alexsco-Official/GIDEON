package com.gideon.bridge

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.hypot
import kotlin.random.Random

/**
 * A single "PCB-style" circuit trace: two line segments (an inner
 * point near the eye, a bend, and an outer point near the screen
 * edge) — matching the angular circuit traces radiating from the eye
 * in the app icon, rather than straight radiating lines. Draws itself
 * in progressively (sweepProgress 0..1), lights up a small node at
 * the bend once reached, then runs a light pulse along its length on
 * a loop once fully drawn.
 */
class CircuitTrace(
    private val startX: Float, private val startY: Float,
    private val bendX: Float, private val bendY: Float,
    private val endX: Float, private val endY: Float
) {
    var alpha = 0f
    var sweepProgress = 0f

    private var pulseProgress = Random.nextFloat()
    private val pulseSpeed = 0.22f + Random.nextFloat() * 0.18f
    private val firstLength = hypot(bendX - startX, bendY - startY)
    private val secondLength = hypot(endX - bendX, endY - bendY)
    private val totalLength = firstLength + secondLength

    fun update(dtSeconds: Float) {
        if (sweepProgress >= 1f) {
            pulseProgress += dtSeconds * pulseSpeed
            if (pulseProgress > 1f) pulseProgress -= 1f
        }
    }

    fun draw(canvas: Canvas, linePaint: Paint, nodePaint: Paint, nodeRadius: Float) {
        if (alpha <= 0f || sweepProgress <= 0f) return
        val drawnLength = totalLength * sweepProgress
        linePaint.alpha = (alpha * 130).toInt().coerceIn(0, 255)

        if (drawnLength <= firstLength) {
            val f = if (firstLength > 0f) drawnLength / firstLength else 1f
            canvas.drawLine(startX, startY, startX + (bendX - startX) * f, startY + (bendY - startY) * f, linePaint)
        } else {
            canvas.drawLine(startX, startY, bendX, bendY, linePaint)
            val f = if (secondLength > 0f) ((drawnLength - firstLength) / secondLength).coerceIn(0f, 1f) else 1f
            canvas.drawLine(bendX, bendY, bendX + (endX - bendX) * f, bendY + (endY - bendY) * f, linePaint)

            nodePaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(bendX, bendY, nodeRadius, nodePaint)
        }

        if (sweepProgress >= 1f) {
            val pd = totalLength * pulseProgress
            val px: Float
            val py: Float
            if (pd <= firstLength) {
                val f = if (firstLength > 0f) pd / firstLength else 0f
                px = startX + (bendX - startX) * f
                py = startY + (bendY - startY) * f
            } else {
                val f = if (secondLength > 0f) ((pd - firstLength) / secondLength) else 0f
                px = bendX + (endX - bendX) * f
                py = bendY + (endY - bendY) * f
            }
            nodePaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(px, py, nodeRadius * 0.8f, nodePaint)
        }
    }
}
