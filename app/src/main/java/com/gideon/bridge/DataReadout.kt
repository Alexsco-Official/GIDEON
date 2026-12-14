package com.gideon.bridge

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A small floating text snippet (hex/binary/coordinate-like) orbiting
 * the iris — not meant to be readable, just enough visual noise to
 * suggest constant computation. Occasionally "solves" (flashes green,
 * fades out), then respawns as a new snippet at a new orbit position.
 */
class DataReadout(private val density: Float) {
    private var text = ""
    private var orbitAngle = 0f
    private var orbitRadius = 0f
    private var orbitSpeed = 0f
    var alpha = 0f
        private set
    private var solving = false
    private var solveProgress = 0f
    private var lifeTimer = 0f
    private var lifeSpan = 0f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f
        typeface = android.graphics.Typeface.MONOSPACE
    }

    companion object {
        private val samples = listOf(
            "0x4F2A", "0x9C11", "10110010", "01001101",
            "[42.7, -8.3]", "v:0.883", "\u03940.017", "0xA3F9",
            "11001010", "[12,88,4]", "sync::ok", "0x7E4B"
        )
    }

    fun spawn(cx: Float, cy: Float, minR: Float, maxR: Float) {
        text = samples.random()
        orbitAngle = Random.nextFloat() * (Math.PI * 2).toFloat()
        orbitRadius = minR + Random.nextFloat() * (maxR - minR)
        orbitSpeed = (0.25f + Random.nextFloat() * 0.35f) * (if (Random.nextBoolean()) 1f else -1f)
        alpha = 0f
        solving = false
        solveProgress = 0f
        lifeTimer = 0f
        lifeSpan = 1.6f + Random.nextFloat() * 1.4f
    }

    fun update(dtSeconds: Float, cx: Float, cy: Float, minR: Float, maxR: Float) {
        orbitAngle += dtSeconds * orbitSpeed
        lifeTimer += dtSeconds

        if (!solving && lifeTimer > lifeSpan) {
            solving = true
        }
        if (solving) {
            solveProgress += dtSeconds * 3f
            alpha = (1f - solveProgress).coerceAtLeast(0f)
            if (solveProgress >= 1f) spawn(cx, cy, minR, maxR)
        } else {
            alpha = (lifeTimer / 0.3f).coerceIn(0f, 1f)
        }
    }

    fun draw(canvas: Canvas, cx: Float, cy: Float, globalAlpha: Float) {
        if (alpha <= 0f || globalAlpha <= 0f) return
        val x = cx + (cos(orbitAngle) * orbitRadius)
        val y = cy + (sin(orbitAngle) * orbitRadius)
        paint.textSize = 11f * density
        paint.color = if (solving) 0xFF6EE7B7.toInt() else 0xFF64A8FF.toInt()
        paint.alpha = (alpha * globalAlpha * 200).toInt().coerceIn(0, 255)
        canvas.drawText(text, x, y, paint)
    }
}
