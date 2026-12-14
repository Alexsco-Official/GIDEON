package com.gideon.bridge

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.random.Random

/**
 * A persistent connection between two fixed points, with a light
 * pulse traveling steadily along it — "data flowing through a neural
 * network." Deliberately different in character from
 * ElectricArcRenderer's arcs: those are brief, jagged, and random
 * (mechanical/electrical), these are calm, straight, persistent lines
 * with an unhurried traveling pulse (computational/neural). Having
 * both on screen together is what actually sells "advanced AI" rather
 * than just "sci-fi machine" — the arcs alone read as a machine
 * powering up; the links are what make it read as *thinking*.
 */
class NeuralLink(
    private val ax: Float, private val ay: Float,
    private val bx: Float, private val by: Float
) {
    var alpha = 0f
    private var pulseProgress = Random.nextFloat()
    private val pulseSpeed = 0.3f + Random.nextFloat() * 0.25f

    fun update(dtSeconds: Float) {
        pulseProgress += dtSeconds * pulseSpeed
        if (pulseProgress > 1f) pulseProgress -= 1f
    }

    fun draw(canvas: Canvas, linePaint: Paint, pulsePaint: Paint, pulseRadius: Float) {
        if (alpha <= 0f) return
        linePaint.alpha = (alpha * 70).toInt().coerceIn(0, 255)
        canvas.drawLine(ax, ay, bx, by, linePaint)

        val px = ax + (bx - ax) * pulseProgress
        val py = ay + (by - ay) * pulseProgress
        pulsePaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        canvas.drawCircle(px, py, pulseRadius, pulsePaint)
    }
}
