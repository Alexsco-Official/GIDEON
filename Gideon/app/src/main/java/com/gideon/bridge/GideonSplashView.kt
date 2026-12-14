package com.gideon.bridge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.Choreographer
import android.view.View
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// ================================================================
// GideonSplashView — "Digital Consciousness" boot sequence
// ----------------------------------------------------------------
// Implements the scoped version of the 12-stage brief. Three things
// from the original brief are deliberately NOT implemented as
// literally described, with the reasoning kept here rather than
// buried in chat history:
//
// 1. "Thousands" of networked particles -> scoped to 44 (see
//    NeuralNetworkField's own doc comment). Real-time proximity
//    checking is O(n^2); thousands of particles is millions of
//    checks per refresh, a real risk of dropped frames or worse on
//    mid-range Android hardware.
//
// 2. True gravitational lensing ("light curves around the center")
//    -> approximated as an accelerating particle collapse toward
//    center instead. Actual pixel-space light bending needs a
//    fragment shader (RuntimeShader/AGSL, API 33+ only) — not
//    something broadly compatible enough to build this on.
//
// 3. "Intelligent" collision-avoiding circuit routing -> the traces
//    use randomized angular distribution with enough spacing to look
//    like clean PCB routing in the vast majority of cases, not a true
//    maze-routing/pathfinding algorithm (a genuinely bigger, separate
//    piece of engineering than this effect needs).
//
// Same engineering approach as every prior version: one
// Choreographer-driven frame loop, pooled objects where it matters,
// cached gradients, hardware-accelerated rendering only, all sizes
// scaled by device density.
// ================================================================
class GideonSplashView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Phase {
        EMPTY_SPACE, NEURAL_FORMATION, DISTORTION, QUANTUM_SCAN,
        CIRCUIT_GROWTH, MECHANICAL_ASSEMBLY, IRIS_CONSTRUCTION,
        AI_THINKING, IGNITION, SETTLED
    }

    var onPhaseChanged: ((Phase) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9BC4FF.toInt() }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1f; color = 0xFF9BC4FF.toInt()
    }
    private val scanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9BC4FF.toInt() }
    private val vignettePaint = Paint()
    private val density = context.resources.displayMetrics.density

    private val neuralField = NeuralNetworkField(count = 44, density = density)
    private val core = EnergyCore()
    private var traces: List<CircuitTrace> = emptyList()
    private var irisRings: List<HolographicRing> = emptyList()
    private var fragments: Array<MechanicalFragment> = arrayOf()
    private var readouts: List<DataReadout> = emptyList()
    private lateinit var eyelidTop: EyelidPanel
    private lateinit var eyelidBottom: EyelidPanel

    private var backgroundGradient: RadialGradient? = null
    private var cx = 0f
    private var cy = 0f
    private var irisOuter = 0f
    private var elapsed = 0f
    private var phase = Phase.EMPTY_SPACE
    private var running = false
    private var lastFrameNanos = 0L

    private var scanY = 0f
    private var fragmentsLaunched = 0
    private var fragmentLaunchTimer = 0f
    private var readoutSpawnTimer = 0f
    private var pupilContractDone = false

    // ── PHASE TIMELINE (seconds) ────────────────────────────────
    companion object {
        private const val T_EMPTY_SPACE = 1.5f
        private const val T_NEURAL_FORMATION = 3.3f
        private const val T_DISTORTION = 4.2f
        private const val T_QUANTUM_SCAN = 5.0f
        private const val T_CIRCUIT_GROWTH = 6.6f
        private const val T_MECHANICAL_ASSEMBLY = 8.2f
        private const val T_IRIS_CONSTRUCTION = 9.4f
        private const val T_AI_THINKING = 10.8f
        private const val T_IGNITION = 11.7f
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        android.util.Log.d("GideonSplash", "onSizeChanged: w=$w h=$h density=$density")
        cx = w / 2f
        cy = h / 2f

        val bgRadius = hypot(w / 2f, h / 2f)
        backgroundGradient = RadialGradient(
            cx, cy, bgRadius,
            intArrayOf(0xFF060B14.toInt(), 0xFF000000.toInt()),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        vignettePaint.shader = RadialGradient(
            cx, cy, bgRadius * 0.78f,
            intArrayOf(0x00000000, 0xCC000000.toInt()),
            floatArrayOf(0.6f, 1f), Shader.TileMode.CLAMP
        )

        core.radius = 7f * density
        core.glowRadius = 46f * density

        irisOuter = 100f * density
        irisRings = listOf(
            HolographicRing(radius = irisOuter, strokeWidth = 4f * density, degreesPerSecond = 8f, segmentCount = 1, segmentSweep = 360f, color = 0xFF3D5A80.toInt()),
            HolographicRing(radius = irisOuter * 0.82f, strokeWidth = 2f * density, degreesPerSecond = -16f, segmentCount = 10, segmentSweep = 24f, color = 0xFF64A8FF.toInt()),
            HolographicRing(radius = irisOuter * 0.64f, strokeWidth = 2f * density, degreesPerSecond = 20f, segmentCount = 6, segmentSweep = 40f, color = 0xFF2563EB.toInt()),
            HolographicRing(radius = irisOuter * 0.46f, strokeWidth = 1.5f * density, degreesPerSecond = -28f, segmentCount = 14, segmentSweep = 14f, color = 0xFF9BC4FF.toInt())
        ).onEach { it.printProgress = 0f }

        eyelidTop = EyelidPanel(isTop = true, radius = irisOuter * 1.35f, thickness = 26f * density)
        eyelidBottom = EyelidPanel(isTop = false, radius = irisOuter * 1.35f, thickness = 26f * density)

        traces = buildCircuitTraces(w.toFloat(), h.toFloat(), irisOuter)
        fragments = Array(36) { MechanicalFragment() }
        readouts = List(6) { DataReadout(density) }

        neuralField.spawnAll(w.toFloat(), h.toFloat())
    }

    private fun buildCircuitTraces(w: Float, h: Float, irisOuter: Float): List<CircuitTrace> {
        val count = 12
        val list = mutableListOf<CircuitTrace>()
        for (i in 0 until count) {
            val angle = (i.toDouble() / count) * 2 * Math.PI + Random.nextDouble(-0.15, 0.15)
            val startR = irisOuter * 1.4f
            val sx = cx + (cos(angle) * startR).toFloat()
            val sy = cy + (sin(angle) * startR).toFloat()
            val bendR = startR + (hypot(w, h) * 0.18f)
            val bx = cx + (cos(angle) * bendR).toFloat()
            val by = cy + (sin(angle) * bendR).toFloat() + (if (i % 2 == 0) -40f else 40f) * density
            val endR = bendR + (hypot(w, h) * 0.22f)
            val ex = cx + (cos(angle) * endR).toFloat()
            val ey = cy + (sin(angle) * endR).toFloat()
            list.add(CircuitTrace(sx, sy, bx, by, ex, ey))
        }
        return list
    }

    /** Target positions for the mechanical-assembly fragments — a ring housing just outside the iris. */
    private fun fragmentTarget(index: Int, total: Int): Triple<Float, Float, Float> {
        val angle = (index.toDouble() / total) * 2 * Math.PI
        val r = irisOuter * 1.12f
        val x = cx + (cos(angle) * r).toFloat()
        val y = cy + (sin(angle) * r).toFloat()
        return Triple(x, y, Math.toDegrees(angle).toFloat())
    }

    private fun randomEdgePoint(): Pair<Float, Float> {
        val w = width.toFloat(); val h = height.toFloat()
        return when (Random.nextInt(4)) {
            0 -> Random.nextFloat() * w to -20f
            1 -> Random.nextFloat() * w to h + 20f
            2 -> -20f to Random.nextFloat() * h
            else -> w + 20f to Random.nextFloat() * h
        }
    }

    // ── LIFECYCLE ────────────────────────────────────────────────

    fun start() {
        if (running) return
        android.util.Log.d("GideonSplash", "start() called, width=$width height=$height")
        running = true
        elapsed = 0f
        phase = Phase.EMPTY_SPACE
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stop()
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val dt = if (lastFrameNanos == 0L) 1f / 60f
                     else ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
            lastFrameNanos = frameTimeNanos
            elapsed += dt
            try {
                update(dt)
                invalidate()
            } catch (e: Exception) {
                android.util.Log.e("GideonSplash", "frame update crashed, stopping loop", e)
                running = false
                return
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    // ── UPDATE ───────────────────────────────────────────────────

    private fun update(dt: Float) {
        val newPhase = when {
            elapsed < T_EMPTY_SPACE -> Phase.EMPTY_SPACE
            elapsed < T_NEURAL_FORMATION -> Phase.NEURAL_FORMATION
            elapsed < T_DISTORTION -> Phase.DISTORTION
            elapsed < T_QUANTUM_SCAN -> Phase.QUANTUM_SCAN
            elapsed < T_CIRCUIT_GROWTH -> Phase.CIRCUIT_GROWTH
            elapsed < T_MECHANICAL_ASSEMBLY -> Phase.MECHANICAL_ASSEMBLY
            elapsed < T_IRIS_CONSTRUCTION -> Phase.IRIS_CONSTRUCTION
            elapsed < T_AI_THINKING -> Phase.AI_THINKING
            elapsed < T_IGNITION -> Phase.IGNITION
            else -> Phase.SETTLED
        }
        if (newPhase != phase) {
            phase = newPhase
            android.util.Log.d("GideonSplash", "phase -> $phase at elapsed=$elapsed")
            onPhaseChanged?.invoke(phase)
            onPhaseEnter(phase)
        }

        core.update(dt)
        for (r in irisRings) r.update(dt)
        for (t in traces) t.update(dt)
        for (f in fragments) if (f.active) f.update(dt, speed = 0.55f)

        when (phase) {
            Phase.EMPTY_SPACE -> {
                val p = (elapsed / T_EMPTY_SPACE).coerceIn(0f, 1f)
                neuralField.setAlpha(p)
                neuralField.update(dt)
            }

            Phase.NEURAL_FORMATION -> {
                neuralField.setAlpha(1f)
                neuralField.update(dt)
            }

            Phase.DISTORTION -> {
                val local = elapsed - T_NEURAL_FORMATION
                if (local > 0.3f) {
                    neuralField.update(dt)
                }
                // fade the network out as it collapses inward, so the
                // transition into the quantum scan doesn't look like a
                // sudden pop
                val collapseP = ((local - 0.3f) / 0.6f).coerceIn(0f, 1f)
                neuralField.setAlpha((1f - collapseP * 0.4f).coerceIn(0f, 1f))
            }

            Phase.QUANTUM_SCAN -> {
                val p = ((elapsed - T_DISTORTION) / (T_QUANTUM_SCAN - T_DISTORTION)).coerceIn(0f, 1f)
                scanY = p * height
                neuralField.markVertexIfPassed(scanY)
                neuralField.setAlpha((1f - p * 0.5f).coerceIn(0.3f, 1f))
                neuralField.update(dt)
            }

            Phase.CIRCUIT_GROWTH -> {
                val p = ((elapsed - T_QUANTUM_SCAN) / (T_CIRCUIT_GROWTH - T_QUANTUM_SCAN)).coerceIn(0f, 1f)
                traces.forEachIndexed { i, t ->
                    val staggeredP = ((p * traces.size - i * 0.5f)).coerceIn(0f, 1f)
                    t.alpha = if (staggeredP > 0f) 1f else 0f
                    t.sweepProgress = staggeredP
                }
            }

            Phase.MECHANICAL_ASSEMBLY -> {
                val p = ((elapsed - T_CIRCUIT_GROWTH) / (T_MECHANICAL_ASSEMBLY - T_CIRCUIT_GROWTH)).coerceIn(0f, 1f)
                eyelidTop.alpha = p; eyelidTop.sweepProgress = p
                eyelidBottom.alpha = p; eyelidBottom.sweepProgress = p

                fragmentLaunchTimer += dt
                if (fragmentLaunchTimer > 0.045f && fragmentsLaunched < fragments.size) {
                    fragmentLaunchTimer = 0f
                    val (sx, sy) = randomEdgePoint()
                    val (tx, ty, tr) = fragmentTarget(fragmentsLaunched, fragments.size)
                    fragments[fragmentsLaunched].launch(sx, sy, tx, ty, tr, size = 7f * density)
                    fragmentsLaunched++
                }
            }

            Phase.IRIS_CONSTRUCTION -> {
                val p = ((elapsed - T_MECHANICAL_ASSEMBLY) / (T_IRIS_CONSTRUCTION - T_MECHANICAL_ASSEMBLY)).coerceIn(0f, 1f)
                irisRings.forEachIndexed { i, r ->
                    r.alpha = 1f
                    val staggeredP = ((p * irisRings.size - i * 0.6f)).coerceIn(0f, 1f)
                    r.printProgress = staggeredP
                }
                for (f in fragments) if (f.active) f.fadeOut(dt, rate = 1.5f)
            }

            Phase.AI_THINKING -> {
                readoutSpawnTimer += dt
                readouts.forEachIndexed { i, r ->
                    if (readoutSpawnTimer > i * 0.25f) {
                        r.update(dt, cx, cy, irisOuter * 1.5f, irisOuter * 2.0f)
                    }
                }
                if (readoutSpawnTimer < 0.05f) {
                    for (r in readouts) r.spawn(cx, cy, irisOuter * 1.5f, irisOuter * 2.0f)
                }
            }

            Phase.IGNITION -> {
                val local = elapsed - T_AI_THINKING
                if (local < 0.5f) {
                    // full freeze beat — nothing advances
                } else {
                    val p = ((local - 0.5f) / 0.4f).coerceIn(0f, 1f)
                    // contract then overshoot-expand, like a human pupil reacting to light
                    core.pupilScale = if (p < 0.4f) 1f - p * 0.6f else 0.76f + (p - 0.4f) * 1.2f
                    core.alpha = (core.alpha + dt * 3f).coerceIn(0f, 1f)
                    core.brightness = (core.brightness + dt * 1.5f).coerceIn(1f, 1.9f)
                    core.rayAlpha = (core.rayAlpha + dt * 2f).coerceIn(0f, 1f)
                }
            }

            Phase.SETTLED -> {
                core.brightness = (core.brightness + (1.1f - core.brightness) * dt * 2f)
                core.pupilScale = (core.pupilScale + (1f - core.pupilScale) * dt * 3f)
                core.rayAlpha = (core.rayAlpha - dt * 0.6f).coerceAtLeast(0.15f)
            }
        }
    }

    private fun onPhaseEnter(newPhase: Phase) {
        when (newPhase) {
            Phase.DISTORTION -> neuralField.beginCollapse(cx, cy)
            else -> { /* no setup needed for other phases */ }
        }
    }

    // ── DRAW ─────────────────────────────────────────────────────

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        backgroundGradient?.let {
            paint.shader = it
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
        }

        neuralField.draw(canvas)

        if (phase == Phase.QUANTUM_SCAN) {
            scanPaint.alpha = 220
            canvas.drawRect(0f, scanY - 1.5f * density, width.toFloat(), scanY + 1.5f * density, scanPaint)
        }

        for (t in traces) t.draw(canvas, paint, nodePaint, nodeRadius = 3f * density)

        paint.style = Paint.Style.FILL
        for (f in fragments) f.draw(canvas, paint, edgePaint)

        for (r in irisRings) r.draw(canvas, cx, cy, paint)
        core.draw(canvas, cx, cy, paint)
        core.drawRays(canvas, cx, cy, paint, length = 130f * density)

        eyelidTop.draw(canvas, cx, cy, paint)
        eyelidBottom.draw(canvas, cx, cy, paint)

        if (phase == Phase.AI_THINKING || phase == Phase.IGNITION) {
            val fadeAlpha = if (phase == Phase.IGNITION) 0.4f else 1f
            for (r in readouts) r.draw(canvas, cx, cy, fadeAlpha)
        }

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)
    }
}
