package com.gideon.bridge

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// ================================================================
// GIDEON CORE — Phase One ("The Birth of Gideon")
// ----------------------------------------------------------------
// Replaces the flat GradientDrawable ring/orbCore/orbGlow views
// (5 separate Views animated with ValueAnimators moving in lockstep)
// with a single Canvas-drawn organism made of six layers, drawn
// back to front every frame:
//
//   Particle Field -> Outer Bloom -> Energy Halo -> Orbit Rings ->
//   Neural Layer -> Plasma Layer -> Quantum Heart -> Rim Glow
//
// One instance is reused everywhere the Core needs to appear — the
// full-screen voice overlay and the small main-screen orb both just
// drop this view in at whatever size they want. Nothing is
// hardcoded in dp; every layer is drawn relative to the view's own
// width/height, so it scales cleanly from a 64dp badge to a 280dp
// hero orb with no separate code path.
//
// Motion + color language (per the roadmap):
//   expansion = awareness   rotation = processing
//   pulse     = communication   ripple = listening
//   glow      = confidence   fragmentation = complex reasoning
//
//   dormant -> deep blue   listening -> electric cyan
//   thinking -> purple     executing -> white-blue
//   warning -> amber       danger -> red   offline -> gray
// ================================================================

enum class CoreState { DORMANT, LISTENING, THINKING, EXECUTING, WARNING, DANGER, OFFLINE }

class GideonCoreView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // ── PUBLIC API ───────────────────────────────────────────────
    var state: CoreState = CoreState.DORMANT
        set(value) { field = value; invalidate() }

    /** 0f..1f. Feed this directly from onRmsChanged (normalize first).
     *  Decays on its own each frame, so callers don't need to reset it. */
    var audioLevel: Float = 0f

    /** Phase Nine ("success changes brightness"): set to 1f from a real
     *  success signal (replyLiveData actually posting a completed
     *  reply) for a brief rim-glow/heart brightness boost. Decays on
     *  its own each frame, same pattern as audioLevel — no timer or
     *  manual reset needed from the caller. */
    var confidenceFlash: Float = 0f

    /** 0f..1f, gates Phase Five's visible-cognition layers: how many
     *  neural nodes appear and whether the Core visibly separates into
     *  satellite processing clusters. Set this from something real
     *  (e.g. input length/complexity) — see setup call sites — not
     *  left at a fixed value, or "thinking becomes visible" is just
     *  decoration again. */
    var thinkingIntensity: Float = 0.3f

    // ── EMOTIONAL COLOR LANGUAGE ────────────────────────────────
    private fun colorFor(s: CoreState): Int = when (s) {
        CoreState.DORMANT   -> Color.parseColor("#1D4ED8") // deep blue
        CoreState.LISTENING -> Color.parseColor("#22D3EE") // electric cyan
        CoreState.THINKING  -> Color.parseColor("#A855F7") // purple
        CoreState.EXECUTING -> Color.parseColor("#E0F2FE") // white-blue
        CoreState.WARNING   -> Color.parseColor("#F59E0B") // amber
        CoreState.DANGER    -> Color.parseColor("#EF4444") // red
        CoreState.OFFLINE   -> Color.parseColor("#64748B") // gray
    }

    private var currentColor = colorFor(CoreState.DORMANT)
    private val startTime = System.currentTimeMillis()
    private fun elapsed(): Float = (System.currentTimeMillis() - startTime) / 1000f

    // ── FRAME DRIVER ─────────────────────────────────────────────
    // A ~60fps ticker, same ValueAnimator pattern already used
    // elsewhere in this app (startIdleAnimation etc.) — kept
    // consistent rather than introducing Choreographer.
    private var clock: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        clock = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 16
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                audioLevel *= 0.90f // gentle decay so a stale rms value fades
                confidenceFlash *= 0.92f // slightly slower decay — a success flash should read as a moment, not a blip
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        clock?.cancel()
        clock = null
        super.onDetachedFromWindow()
    }

    // ── PAINTS (allocated once, reused every frame) ─────────────
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val neuralPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f
    }
    private val plasmaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clusterPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val capabilityDotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val capabilityLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f }
    private val capabilityLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        setShadowLayer(3f, 0f, 0f, Color.argb(200, 0, 0, 0))
    }

    /** Real, honest live routing — set from simple keyword matching
     *  against the actual message text (see routeCapabilities() in
     *  MainActivityRouter.kt), the same primitive string-matching
     *  technique GideonClient.normalizeAction already uses elsewhere
     *  in this app. NOT live AI intent analysis — no such signal
     *  exists. Empty set = no active routing, all nodes render at
     *  their normal baseline. */
    var activeCapabilities: Set<String> = emptySet()

    // Fixed, honest capability labels — every one of these maps to
    // something that actually exists elsewhere in this codebase
    // (ChatHistoryActivity/MemoryUniverseView, CommandsActivity,
    // GideonClient's real "weather" action trigger, the onboarding
    // card's own "study" and "focus" copy). Deliberately not
    // department names like the reference video's Sales/CRM/Marketing
    // — those would imply live agent routing this app doesn't have.
    // Angle/radiusFactor pairs give the organic, unevenly-orbiting
    // feel of the reference rather than a perfectly even circle.
    private data class CapabilityNode(val label: String, val angleDeg: Float, val radiusFactor: Float)
    private val capabilityNodes = listOf(
        CapabilityNode("Voice", -100f, 0.60f),
        CapabilityNode("Memory", -35f, 0.70f),
        CapabilityNode("Weather", 15f, 0.58f),
        CapabilityNode("Automation", 60f, 0.68f),
        CapabilityNode("Commands", 110f, 0.60f),
        CapabilityNode("Focus", 155f, 0.66f),
        CapabilityNode("Study", -155f, 0.62f)
    )

    private data class Particle(
        val angle: Float, val radiusFactor: Float,
        val speed: Float, val size: Float, val phase: Float
    )

    private val particles = List(22) { i ->
        Particle(
            angle = i * 360f / 22f,
            radiusFactor = 0.55f + (i % 5) * 0.09f,
            speed = 0.15f + (i % 4) * 0.08f,
            size = 1.5f + (i % 3) * 1f,
            phase = i * 0.37f
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radiusMax = min(width, height) / 2f
        if (radiusMax <= 0f) return

        val t = elapsed()
        currentColor = blendColor(currentColor, colorFor(state), 0.06f)

        // how "activated" the core is — drives rotation/particle speed
        val speed = when (state) {
            CoreState.THINKING -> 2.2f
            CoreState.EXECUTING -> 1.8f
            CoreState.WARNING, CoreState.DANGER -> 1.6f
            CoreState.LISTENING -> 1.4f
            CoreState.DORMANT -> 0.6f
            CoreState.OFFLINE -> 0.3f
        }
        val level = audioLevel.coerceIn(0f, 1f)
        val intensity = thinkingIntensity.coerceIn(0f, 1f)
        val isThinking = state == CoreState.THINKING || state == CoreState.EXECUTING

        drawParticleField(canvas, cx, cy, radiusMax, t, speed)
        drawOuterBloom(canvas, cx, cy, radiusMax, t, speed, level)
        drawEnergyHalo(canvas, cx, cy, radiusMax, t, speed, level)
        drawOrbitRings(canvas, cx, cy, radiusMax, t, speed + (if (isThinking) intensity * 1.2f else 0f))
        // Capability map: a fixed, always-present legend of what
        // Gideon can do — not gated by state like the neural layer,
        // since it's not showing live reasoning, just "what exists."
        // Gated by size instead: the 48dp chat-mode badge can't fit
        // readable labels, so this only renders at hero scale.
        if (width > 180f.dp) {
            drawCapabilityMap(canvas, cx, cy, radiusMax, t, isThinking)
        }
        if (isThinking) {
            drawNeuralLayer(canvas, cx, cy, radiusMax, t, intensity)
            // Phase Five: "large coding project -> the Core separates."
            // Below a threshold, a question is still just the Core
            // thinking to itself — small energy movement, no visible
            // split. Above it, satellite processing clusters peel off,
            // scaled by how many there are, not just an on/off switch.
            if (intensity > 0.55f) {
                drawProcessingClusters(canvas, cx, cy, radiusMax, t, intensity)
            }
        }
        drawPlasmaLayer(canvas, cx, cy, radiusMax, t, speed)
        drawQuantumHeart(canvas, cx, cy, radiusMax, t, speed, level)
        drawRimGlow(canvas, cx, cy, radiusMax, t, speed, level)
    }

    // 1. PARTICLE FIELD — outermost drifting dust, slow orbit
    private fun drawParticleField(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, speed: Float) {
        particlePaint.color = currentColor
        for (p in particles) {
            val a = Math.toRadians((p.angle + t * 12f * p.speed * speed).toDouble())
            val wobble = sin(t * p.speed + p.phase) * 0.05f
            val rad = r * (p.radiusFactor + wobble)
            val x = cx + cos(a).toFloat() * rad
            val y = cy + sin(a).toFloat() * rad
            particlePaint.alpha = (70 + 60 * sin(t * 0.8f + p.phase)).toInt().coerceIn(20, 130)
            c.drawCircle(x, y, p.size, particlePaint)
        }
    }

    // 1.5 OUTER BLOOM — a second, larger, slower glow sitting behind the
    // Energy Halo. Two glows at different scale/speed read as actual
    // depth (near light + far light-bleed) instead of one flat blur.
    private fun drawOuterBloom(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, speed: Float, level: Float) {
        val breathe = 0.92f + 0.08f * sin(t * 0.5f * speed + 1.7f) + level * 0.1f
        val radius = r * 1.05f * breathe
        if (radius <= 0f) return
        bloomPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(colorWithAlpha(currentColor, 36), colorWithAlpha(currentColor, 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, radius, bloomPaint)
    }

    // 2. ENERGY HALO — soft outer glow, breathes with state + voice
    private fun drawEnergyHalo(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, speed: Float, level: Float) {
        val breathe = 0.9f + 0.1f * sin(t * 1.1f * speed) + level * 0.15f
        val radius = r * 0.78f * breathe
        if (radius <= 0f) return
        haloPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(colorWithAlpha(currentColor, 90), colorWithAlpha(currentColor, 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, radius, haloPaint)
    }

    // 3. ORBIT RINGS — counter-rotating arcs (rotation = processing)
    private fun drawOrbitRings(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, speed: Float) {
        val radii = floatArrayOf(r * 0.95f, r * 0.80f, r * 0.65f)
        val rotations = floatArrayOf(t * 18f * speed, -t * 26f * speed, t * 34f * speed)
        val alphas = intArrayOf(50, 80, 110)
        val widths = floatArrayOf(1f, 1.3f, 1.6f)
        for (i in radii.indices) {
            c.save()
            c.rotate(rotations[i], cx, cy)
            ringPaint.color = currentColor
            ringPaint.alpha = alphas[i]
            ringPaint.strokeWidth = widths[i]
            // an open arc rather than a closed circle — reads as motion,
            // not a static outline
            val rect = RectF(cx - radii[i], cy - radii[i], cx + radii[i], cy + radii[i])
            c.drawArc(rect, 0f, 300f, false, ringPaint)
            c.restore()
        }
    }

    // CAPABILITY MAP — fixed labeled nodes linked back to the core,
    // the "what Gideon can do" legend. Connecting lines and dots dim
    // at rest, brighten and pulse during thinking — "glows/pulses
    // generically during thinking," not tied to which capability was
    // actually used, since the app has no real per-category routing
    // signal to draw from honestly.
    private fun drawCapabilityMap(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, isThinking: Boolean) {
        val baseAlpha = if (isThinking) 130 else 70
        val pulse = if (isThinking) (20 * sin(t * 3f)).toInt() else 0

        capabilityNodes.forEachIndexed { i, node ->
            val phase = i * 0.9f
            // slow angular wobble (±6°) + gentle breathing distance —
            // not a full orbit (would make labels hard to track), but
            // enough continuous motion that it doesn't read as frozen
            val wobbleAngle = node.angleDeg + sin(t * 0.3f + phase) * 6f
            val breathe = 1f + 0.04f * sin(t * 0.5f + phase * 1.3f)
            val rad = Math.toRadians(wobbleAngle.toDouble())
            val dist = r * node.radiusFactor * breathe
            val x = cx + cos(rad).toFloat() * dist
            val y = cy + sin(rad).toFloat() * dist

            // Live routing: when activeCapabilities is non-empty, the
            // matching node(s) brighten and pulse faster; everything
            // else dims further, so the highlight actually reads as a
            // highlight rather than getting lost among 7 equal dots.
            val isRouting = activeCapabilities.isNotEmpty()
            val isActive = node.label in activeCapabilities
            val routePulse = if (isActive) (30 * sin(t * 5f + phase)).toInt() else 0
            val lineAlphaBase = when {
                isActive -> baseAlpha + 90
                isRouting -> (baseAlpha * 0.35f).toInt()
                else -> baseAlpha
            }

            capabilityLinePaint.color = currentColor
            capabilityLinePaint.alpha = (lineAlphaBase + pulse + routePulse).coerceIn(15, 255)
            capabilityLinePaint.strokeWidth = if (isActive) 2f else 1f
            c.drawLine(cx, cy, x, y, capabilityLinePaint)

            val dotRadius = when {
                isActive -> (if (isThinking) 6f else 5f).dp
                else -> if (isThinking) 4f.dp else 3f.dp
            }
            capabilityDotPaint.shader = RadialGradient(
                x, y, dotRadius * 2f,
                intArrayOf(Color.WHITE, currentColor),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            val dotAlphaBase = when {
                isActive -> baseAlpha + pulse + routePulse + 90
                isRouting -> ((baseAlpha + pulse) * 0.4f).toInt()
                else -> baseAlpha + pulse + 40
            }
            capabilityDotPaint.alpha = dotAlphaBase.coerceIn(40, 255)
            c.drawCircle(x, y, dotRadius, capabilityDotPaint)

            capabilityLabelPaint.textSize = if (isActive) 12f.dp else 11f.dp
            capabilityLabelPaint.color = if (isActive) Color.WHITE else Color.parseColor("#C8D6E8")
            capabilityLabelPaint.alpha = when {
                isActive -> 255
                isRouting -> 70
                else -> (baseAlpha + 60).coerceIn(90, 220)
            }
            // label sits further out than the dot, on the same radial
            // line, so it reads as attached to its node rather than
            // floating independently
            val labelX = cx + cos(rad).toFloat() * (dist + 13f.dp)
            val labelY = cy + sin(rad).toFloat() * (dist + 13f.dp)
            c.drawText(node.label, labelX, labelY, capabilityLabelPaint)
        }
    }

    // 4. NEURAL LAYER — connecting links between orbiting nodes.
    //    Only drawn while thinking/executing: "reasoning branches
    //    become visible."
    private fun drawNeuralLayer(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, intensity: Float) {
        val nodeCount = 3 + (intensity * 7).toInt() // 3 (simple question) .. 10 (complex task)
        val nodes = (0 until nodeCount).map { i ->
            val a = Math.toRadians((i * 360f / nodeCount + t * 40f).toDouble())
            val rad = r * 0.5f
            PointF(cx + cos(a).toFloat() * rad, cy + sin(a).toFloat() * rad)
        }
        neuralPaint.color = currentColor
        for (i in nodes.indices) {
            val next = nodes[(i + 1) % nodes.size]
            neuralPaint.alpha = (60 + 40 * sin(t * 2f + i)).toInt().coerceIn(20, 100)
            c.drawLine(nodes[i].x, nodes[i].y, next.x, next.y, neuralPaint)
            c.drawLine(nodes[i].x, nodes[i].y, cx, cy, neuralPaint)
        }
    }

    // PROCESSING CLUSTERS — "the Core separates" for genuinely complex
    // tasks. 2 satellites at the threshold, up to 4 at full intensity,
    // each its own small pulsing node linked back to the heart —
    // distinct from the neural layer's thin connective mesh, this
    // reads as separate work happening, not just more connections.
    private fun drawProcessingClusters(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, intensity: Float) {
        val clusterCount = 2 + ((intensity - 0.55f) / 0.45f * 2f).toInt().coerceIn(0, 2) // 2..4
        val orbitRadius = r * 0.62f
        for (i in 0 until clusterCount) {
            val angle = Math.toRadians((i * 360f / clusterCount + t * 55f).toDouble())
            val x = cx + cos(angle).toFloat() * orbitRadius
            val y = cy + sin(angle).toFloat() * orbitRadius
            val pulse = 0.85f + 0.15f * sin(t * 3f + i * 1.3f)
            val clusterRadius = r * 0.09f * pulse

            neuralPaint.alpha = 70
            c.drawLine(x, y, cx, cy, neuralPaint)

            clusterPaint.shader = RadialGradient(
                x, y, clusterRadius,
                intArrayOf(Color.WHITE, currentColor),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            c.drawCircle(x, y, clusterRadius, clusterPaint)
        }
    }

    // 5. PLASMA LAYER — irregular wobbling blob under the core,
    //    not a flat gradient oval
    private fun drawPlasmaLayer(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, speed: Float) {
        val baseR = r * 0.42f
        val points = 10
        val path = Path()
        for (i in 0..points) {
            val a = i * 360f / points
            val rad = Math.toRadians(a.toDouble())
            val wobble = sin(Math.toRadians((a * 3).toDouble()) + t * speed * 1.3).toFloat()
            val radius = baseR * (1f + wobble * 0.12f)
            val x = cx + cos(rad).toFloat() * radius
            val y = cy + sin(rad).toFloat() * radius
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        plasmaPaint.shader = RadialGradient(
            cx, cy, baseR * 1.15f,
            intArrayOf(colorWithAlpha(currentColor, 160), colorWithAlpha(currentColor, 40)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        c.drawPath(path, plasmaPaint)
    }

    // 6. QUANTUM HEART — innermost core. Pulse = communication;
    //    reacts to live voice amplitude, not just a canned loop.
    private fun drawQuantumHeart(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, speed: Float, level: Float) {
        val basePulse = 0.9f + 0.08f * sin(t * 2.2f * speed)
        val voicePulse = level * 0.25f
        val successPulse = confidenceFlash * 0.15f
        val radius = r * 0.26f * (basePulse + voicePulse + successPulse)
        if (radius <= 0f) return
        heartPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(Color.WHITE, currentColor, colorWithAlpha(currentColor, 200)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, radius, heartPaint)
    }

    // 7. RIM GLOW — a thin, bright edge light traced right around the
    // Quantum Heart. Distinct from the Halo/Bloom (soft, wide falloff):
    // this is a tight, near-opaque line — "glow = confidence" reads
    // strongest as a crisp edge, not another blur.
    private fun drawRimGlow(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, speed: Float, level: Float) {
        val basePulse = 0.9f + 0.08f * sin(t * 2.2f * speed)
        val voicePulse = level * 0.25f
        val heartRadius = r * 0.26f * (basePulse + voicePulse)
        val confidence = when (state) {
            CoreState.EXECUTING -> 1f
            CoreState.THINKING -> 0.85f
            CoreState.LISTENING -> 0.7f + level * 0.3f
            CoreState.WARNING, CoreState.DANGER -> 0.9f
            CoreState.DORMANT -> 0.35f
            CoreState.OFFLINE -> 0.15f
        } + confidenceFlash * 0.3f // real success signal briefly overrides the state-based baseline
        rimPaint.color = Color.WHITE
        rimPaint.alpha = (140 * confidence).toInt().coerceIn(0, 255)
        rimPaint.strokeWidth = 1.5f + confidence
        c.drawCircle(cx, cy, heartRadius * 1.02f, rimPaint)
    }

    // ── COLOR HELPERS ────────────────────────────────────────────
    private fun colorWithAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    private fun blendColor(from: Int, to: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        val r = Color.red(from) + ((Color.red(to) - Color.red(from)) * f).toInt()
        val g = Color.green(from) + ((Color.green(to) - Color.green(from)) * f).toInt()
        val b = Color.blue(from) + ((Color.blue(to) - Color.blue(from)) * f).toInt()
        return Color.rgb(r, g, b)
    }
}
