package com.gideon.bridge

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/**
 * The pulsing light at the center. This is a plain class rather than
 * its own View — see the architecture note at the top of
 * GideonSplashView.kt for why one unified custom View with several
 * owned helper classes (this, ParticleSystem, the fragments, the
 * rings) is the more performant and easier-to-synchronize choice than
 * layering multiple independently-invalidating custom Views.
 */
class EnergyCore {
    var radius = 6f
    var glowRadius = 40f
    var alpha = 0f
    var brightness = 1f     // multiplier, pushed above 1 during the energy-charge beat
    var rayAlpha = 0f       // god-rays, only meaningful during charge/reveal
    var pupilScale = 1f     // extra scale multiplier for the contract/dilate ignition beat
    private var breathPhase = 0f
    private var rayPhase = 0f
    private var reflectionPhase = 0f

    fun update(dtSeconds: Float) {
        breathPhase += dtSeconds * 1.4f
        rayPhase += dtSeconds * 0.6f
        reflectionPhase += dtSeconds * 0.25f
    }

    /** Thin light rays radiating from the core — the "energy awakening" god-ray look. */
    fun drawRays(canvas: Canvas, cx: Float, cy: Float, paint: Paint, length: Float, rayCount: Int = 8) {
        if (rayAlpha <= 0f) return
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = 0xFF9BC4FF.toInt()
        for (i in 0 until rayCount) {
            val angle = Math.toRadians((i * (360.0 / rayCount)) + rayPhase * 12.0)
            val flicker = 0.7f + 0.3f * sin(rayPhase * 3f + i)
            paint.alpha = (rayAlpha * flicker * 180).toInt().coerceIn(0, 255)
            val ex = cx + (cos(angle) * length).toFloat()
            val ey = cy + (sin(angle) * length).toFloat()
            canvas.drawLine(cx, cy, ex, ey, paint)
        }
        paint.style = Paint.Style.FILL
    }

    /**
     * Iris aperture blades around the core — reads as a perceiving eye
     * ("something is looking at you") rather than just a power light.
     */
    fun drawIris(canvas: Canvas, cx: Float, cy: Float, paint: Paint, bladeLength: Float, bladeCount: Int = 7) {
        if (alpha <= 0f) return
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = 0xFFFFFFFF.toInt()
        val innerR = bladeLength * 0.55f
        for (i in 0 until bladeCount) {
            val angle = Math.toRadians((i * (360.0 / bladeCount)) + breathPhase * 4.0)
            val ix = cx + (cos(angle) * innerR).toFloat()
            val iy = cy + (sin(angle) * innerR).toFloat()
            val ox = cx + (cos(angle) * bladeLength).toFloat()
            val oy = cy + (sin(angle) * bladeLength).toFloat()
            paint.alpha = (alpha * 140).toInt().coerceIn(0, 255)
            canvas.drawLine(ix, iy, ox, oy, paint)
        }
        paint.style = Paint.Style.FILL
    }

    fun draw(canvas: Canvas, cx: Float, cy: Float, paint: Paint) {
        if (alpha <= 0f) return
        val breath = (0.85f + 0.12f * sin(breathPhase) + 0.05f * sin(breathPhase * 2.7f + 1.3f)) * brightness * pupilScale
        val r = (glowRadius * breath).coerceAtLeast(1f)

        paint.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(0x991D4ED8.toInt(), 0x00000000),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        paint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null

        paint.color = 0xFFFFFFFF.toInt()
        paint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        val pupilR = (radius * breath).coerceAtLeast(1f)
        canvas.drawCircle(cx, cy, pupilR, paint)

        // lens-flare highlight — a small offset reflection dot, matching
        // the icon's glint.
        if (alpha > 0.3f) {
            paint.alpha = (alpha * 200).toInt().coerceIn(0, 255)
            canvas.drawCircle(cx + pupilR * 1.6f, cy - pupilR * 1.6f, pupilR * 0.5f, paint)
        }

        // slow-drifting secondary reflection streak — a stylized
        // approximation of "environmental reflection." There's no real
        // scene to reflect, so this is a moving highlight rather than
        // true reflection mapping, but it's what breaks up the pupil
        // from looking like a static flat light.
        if (alpha > 0.5f) {
            val streakAngle = reflectionPhase
            val sx = cx + (cos(streakAngle) * glowRadius * 0.5f)
            val sy = cy + (sin(streakAngle) * glowRadius * 0.5f)
            paint.alpha = (alpha * 60).toInt().coerceIn(0, 255)
            canvas.drawCircle(sx, sy, pupilR * 0.3f, paint)
        }
    }
}
