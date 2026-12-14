package com.gideon.bridge

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.hypot
import kotlin.random.Random

/**
 * One small metal fragment that flies in from an edge position toward
 * a target position/rotation along a curved (quadratic bezier) path,
 * then locks into place. Pooled the same way as Particle — GideonSplashView
 * owns a fixed-size array of these, reused across the whole sequence.
 *
 * The curve is deliberately bowed rather than a straight line — a
 * dead-straight line reads as random debris; a curved, eased arrival
 * reads as "guided," which is what the brief asked for ("never move
 * randomly... appear to be intelligently controlled").
 */
class MechanicalFragment {
    private var startX = 0f; private var startY = 0f
    private var controlX = 0f; private var controlY = 0f
    private var targetX = 0f; private var targetY = 0f
    private var startRotation = 0f
    private var targetRotation = 0f
    private var size = 6f
    private var progress = 0f      // 0..1 raw linear time
    var alpha = 0f
        private set
    var active = false
        private set
    var locked = false
        private set

    private val rect = RectF()

    fun launch(
        startX: Float, startY: Float,
        targetX: Float, targetY: Float,
        targetRotation: Float, size: Float
    ) {
        this.startX = startX; this.startY = startY
        this.targetX = targetX; this.targetY = targetY
        val dx = targetX - startX
        val dy = targetY - startY
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val bow = 50f + Random.nextFloat() * 40f
        val midX = (startX + targetX) / 2f
        val midY = (startY + targetY) / 2f
        // perpendicular offset from the straight-line midpoint bows the path
        controlX = midX - dy * (bow / dist)
        controlY = midY + dx * (bow / dist)
        startRotation = Random.nextFloat() * 360f
        this.targetRotation = targetRotation
        this.size = size
        progress = 0f
        alpha = 0f
        active = true
        locked = false
    }

    private fun bezier(t: Float, p0: Float, p1: Float, p2: Float): Float {
        val u = 1f - t
        return u * u * p0 + 2 * u * t * p1 + t * t * p2
    }

    /** ease-out cubic — fast departure, precise deceleration into the lock point */
    private fun eased(): Float {
        val t = 1f - progress
        return 1f - t * t * t
    }

    fun update(dtSeconds: Float, speed: Float) {
        if (!active || locked) return
        progress += dtSeconds * speed
        if (progress >= 1f) {
            progress = 1f
            locked = true
        }
        alpha = (progress / 0.2f).coerceIn(0f, 1f)
    }

    fun currentX(): Float = bezier(eased(), startX, controlX, targetX)
    fun currentY(): Float = bezier(eased(), startY, controlY, targetY)
    fun currentRotation(): Float = startRotation + (targetRotation - startRotation) * eased()

    fun fadeOut(dtSeconds: Float, rate: Float) {
        alpha = (alpha - dtSeconds * rate).coerceAtLeast(0f)
        if (alpha <= 0f) active = false
    }

    fun draw(canvas: Canvas, paint: Paint, edgePaint: Paint) {
        if (!active) return
        paint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        canvas.save()
        canvas.translate(currentX(), currentY())
        canvas.rotate(currentRotation())
        rect.set(-size / 2f, -size / 2f, size / 2f, size / 2f)
        canvas.drawRoundRect(rect, size * 0.2f, size * 0.2f, paint)
        // metallic edge highlight — a lighter stroke on top of the fill,
        // rather than a flat colored block, fakes a beveled metal edge
        edgePaint.alpha = (alpha * 160).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(rect, size * 0.2f, size * 0.2f, edgePaint)
        canvas.restore()
    }
}
