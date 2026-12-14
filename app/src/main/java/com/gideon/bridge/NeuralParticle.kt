package com.gideon.bridge

import kotlin.math.sin
import kotlin.random.Random

/**
 * A single particle for the neural-network formation stage. Moves
 * with organic drift via layered sine waves at mismatched frequencies
 * per axis/particle (a cheap, correct approximation of Perlin-noise
 * motion — real Perlin/Simplex noise is a bigger algorithm than this
 * effect needs; layered sine at irrational-ish frequency ratios reads
 * as organic/non-repeating over the ~2s window this stage runs for).
 */
class NeuralParticle {
    var x = 0f
    var y = 0f
    var alpha = 0f
    var active = false

    // wireframe-vertex mode, set once the quantum-scan line has passed this particle
    var isVertex = false

    private var baseX = 0f
    private var baseY = 0f
    private var phaseX = 0f
    private var phaseY = 0f
    private var freqX = 0f
    private var freqY = 0f
    private var driftRange = 0f
    private var collapseTargetX = 0f
    private var collapseTargetY = 0f
    private var collapsing = false
    private var collapseProgress = 0f

    fun spawn(x: Float, y: Float, driftRange: Float) {
        baseX = x; baseY = y
        this.x = x; this.y = y
        phaseX = Random.nextFloat() * 6.28f
        phaseY = Random.nextFloat() * 6.28f
        freqX = 0.35f + Random.nextFloat() * 0.25f
        freqY = 0.31f + Random.nextFloat() * 0.27f
        this.driftRange = driftRange
        alpha = 0f
        active = true
        isVertex = false
        collapsing = false
    }

    fun beginCollapse(targetX: Float, targetY: Float) {
        collapsing = true
        collapseProgress = 0f
        collapseTargetX = targetX
        collapseTargetY = targetY
    }

    fun update(dtSeconds: Float, time: Float) {
        if (!active) return
        if (collapsing) {
            collapseProgress = (collapseProgress + dtSeconds * 1.6f).coerceAtMost(1f)
            // ease-in — starts slow, accelerates inward, like being pulled by gravity
            val t = collapseProgress * collapseProgress
            x = x + (collapseTargetX - x) * t * 0.15f
            y = y + (collapseTargetY - y) * t * 0.15f
        } else {
            x = baseX + sin(time * freqX + phaseX) * driftRange
            y = baseY + sin(time * freqY + phaseY) * driftRange
        }
    }
}
