package com.gideon.bridge

/**
 * A single lightweight particle. These are pooled (see ParticleSystem)
 * rather than allocated on every spawn — at 60fps, allocating and
 * garbage-collecting objects every frame is exactly what causes janky
 * animation on mid/low-end hardware, so the pool exists specifically
 * to avoid that.
 */
class Particle {
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var radius = 2f
    var alpha = 0f
    var life = 0f        // seconds since spawn
    var lifeSpan = 1f     // seconds until death
    var color = 0xFF64A8FF.toInt()
    var active = false

    fun reset(
        x: Float, y: Float, vx: Float, vy: Float,
        radius: Float, lifeSpan: Float, color: Int
    ) {
        this.x = x; this.y = y
        this.vx = vx; this.vy = vy
        this.radius = radius
        this.lifeSpan = lifeSpan
        this.color = color
        this.life = 0f
        this.alpha = 0f
        this.active = true
    }

    /** Advances the particle; returns false once it has died. */
    fun update(dtSeconds: Float): Boolean {
        if (!active) return false
        life += dtSeconds
        if (life >= lifeSpan) {
            active = false
            return false
        }
        x += vx * dtSeconds
        y += vy * dtSeconds
        val t = life / lifeSpan
        // fade in quickly, hold, fade out — avoids a hard pop in/out
        alpha = when {
            t < 0.15f -> t / 0.15f
            t > 0.75f -> 1f - (t - 0.75f) / 0.25f
            else -> 1f
        }.coerceIn(0f, 1f)
        return true
    }
}
