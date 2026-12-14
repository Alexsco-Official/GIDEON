package com.gideon.bridge

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.random.Random
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fixed-size pool of Particle objects, allocated once at construction
 * and reused for the rest of the app's life. spawn* methods just
 * claim a currently-dead slot and reset it — no `Particle()` calls
 * happen after init, and draw() reuses a single Paint (mutating
 * color/alpha per particle) instead of allocating one per draw call.
 */
class ParticleSystem(poolSize: Int = 90, private val density: Float = 1f) {

    private val pool = Array(poolSize) { Particle() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun claimSlot(): Particle? = pool.firstOrNull { !it.active }

    /** Slow ambient particles drifting through the background. */
    fun spawnDrift(width: Float, height: Float) {
        val p = claimSlot() ?: return
        p.reset(
            x = Random.nextFloat() * width,
            y = Random.nextFloat() * height,
            vx = (Random.nextFloat() - 0.5f) * 10f * density,
            vy = (Random.nextFloat() - 0.5f) * 10f * density,
            radius = (1.5f + Random.nextFloat() * 2f) * density,
            lifeSpan = 3f + Random.nextFloat() * 2f,
            color = 0xFF3D5A80.toInt()
        )
    }

    /** A tiny short-lived trail particle, dropped behind a moving fragment. */
    fun spawnTrail(x: Float, y: Float) {
        val p = claimSlot() ?: return
        p.reset(
            x = x, y = y,
            vx = (Random.nextFloat() - 0.5f) * 4f * density,
            vy = (Random.nextFloat() - 0.5f) * 4f * density,
            radius = (1f + Random.nextFloat() * 1.5f) * density,
            lifeSpan = 0.35f + Random.nextFloat() * 0.2f,
            color = 0xFF64A8FF.toInt()
        )
    }

    /** Particles bursting outward from a point, e.g. the reveal flash. */
    fun spawnBurst(cx: Float, cy: Float, count: Int, speed: Float) {
        repeat(count) {
            val p = claimSlot() ?: return
            val angle = Random.nextFloat() * (Math.PI * 2).toFloat()
            val thisSpeed = speed * density * (0.6f + Random.nextFloat() * 0.6f)
            p.reset(
                x = cx, y = cy,
                vx = cos(angle) * thisSpeed,
                vy = sin(angle) * thisSpeed,
                radius = (2f + Random.nextFloat() * 2f) * density,
                lifeSpan = 0.5f + Random.nextFloat() * 0.4f,
                color = 0xFFFFFFFF.toInt()
            )
        }
    }

    fun update(dtSeconds: Float) {
        for (p in pool) if (p.active) p.update(dtSeconds)
    }

    fun draw(canvas: Canvas) {
        for (p in pool) {
            if (!p.active) continue
            paint.color = p.color
            paint.alpha = (p.alpha * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(p.x, p.y, p.radius, paint)
        }
    }

    fun activeCount(): Int = pool.count { it.active }
}
