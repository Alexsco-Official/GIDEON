package com.gideon.bridge

import android.graphics.Canvas
import android.graphics.Paint

/**
 * One rotating segmented ring — a circle broken into a few arcs with
 * gaps between them, rather than one solid stroke, for the
 * "holographic scan ring" look rather than a plain circle outline.
 * GideonSplashView owns several of these at different radii/speeds.
 *
 * Also supports a "construction" phase: while printProgress < 1, the
 * ring draws itself as a single continuous arc growing clockwise from
 * the top (being "printed"), rather than the final segmented,
 * independently-rotating look — matching the brief's "printed by
 * light segments, then rotates independently" beat.
 */
class HolographicRing(
    private val radius: Float,
    private val strokeWidth: Float,
    private val degreesPerSecond: Float,
    private val segmentCount: Int = 5,
    private val segmentSweep: Float = 35f,
    private val color: Int = 0xFF2563EB.toInt()
) {
    private var rotation = 0f
    var alpha = 0f
    var printProgress = 1f // 0..1; reaches 1 once fully "printed" and rotation begins

    fun update(dtSeconds: Float) {
        if (printProgress >= 1f) {
            rotation = (rotation + degreesPerSecond * dtSeconds) % 360f
        }
    }

    fun draw(canvas: Canvas, cx: Float, cy: Float, paint: Paint) {
        if (alpha <= 0f) return
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokeWidth
        paint.color = color
        paint.alpha = (alpha * 255).toInt().coerceIn(0, 255)

        if (printProgress < 1f) {
            // construction phase — one continuous arc growing clockwise
            canvas.drawArc(
                cx - radius, cy - radius, cx + radius, cy + radius,
                -90f, 360f * printProgress, false, paint
            )
            return
        }

        val gap = 360f / segmentCount
        for (i in 0 until segmentCount) {
            val start = rotation + i * gap
            canvas.drawArc(
                cx - radius, cy - radius, cx + radius, cy + radius,
                start, segmentSweep, false, paint
            )
        }
    }
}
