package com.gideon.bridge

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

// ================================================================
// GIDEON LIVING BACKGROUND — Phase Two ("The Living World")
// ----------------------------------------------------------------
// Sits behind everything as the first child of mainContent, replacing
// the static GradientDrawable that used to live on `backgroundGradient`.
// Not wallpaper — an environment: procedural fog drifts, stars
// twinkle and parallax, energy streams flow, and a single soft light
// distortion breathes near where the orb sits, tinted by whatever
// CoreState Gideon is currently in. "The world reacts to Gideon's
// thoughts" — this view is how that shows up outside the orb itself.
//
// Deliberately restrained: everything here sits at low alpha behind
// the UI. The Core (GideonCoreView) is still the one bright, busy
// thing on screen — this layer should read as atmosphere, not compete
// with it.
// ================================================================

class GideonLivingBackground @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** Tints fog + light distortion toward the current emotional color.
     *  Update this alongside GideonCoreView.state so the environment
     *  follows Gideon's mood, not just the orb. */
    var state: CoreState = CoreState.DORMANT

    private fun colorFor(s: CoreState): Int = when (s) {
        CoreState.DORMANT   -> Color.parseColor("#1D4ED8")
        CoreState.LISTENING -> Color.parseColor("#22D3EE")
        CoreState.THINKING  -> Color.parseColor("#A855F7")
        CoreState.EXECUTING -> Color.parseColor("#E0F2FE")
        CoreState.WARNING   -> Color.parseColor("#F59E0B")
        CoreState.DANGER    -> Color.parseColor("#EF4444")
        CoreState.OFFLINE   -> Color.parseColor("#64748B")
    }

    private var currentColor = colorFor(CoreState.DORMANT)
    private val startTime = System.currentTimeMillis()
    private fun elapsed(): Float = (System.currentTimeMillis() - startTime) / 1000f

    // ── FRAME DRIVER (same pattern as GideonCoreView) ────────────
    private var clock: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        clock = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 16
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        clock?.cancel()
        clock = null
        super.onDetachedFromWindow()
    }

    // ── PAINTS ────────────────────────────────────────────────────
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val fogPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val streamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val distortionPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Real device-tilt parallax (see setTilt()) — a 2D trick, but the
    // actual payoff the 3D attempt never delivered: tilting the phone
    // visibly shifts the stars, closer ones moving more than farther
    // ones, same principle as true 3D parallax without the engine risk.
    private var tiltX: Float = 0f
    private var tiltY: Float = 0f

    fun setTilt(x: Float, y: Float) {
        tiltX = x
        tiltY = y
    }

    // ── FIELD DATA (normalized 0..1 positions, resolved to px in onDraw) ──
    private data class Star(
        val nx: Float, val ny: Float, val size: Float,
        val twinkleSpeed: Float, val phase: Float, val driftSpeed: Float,
        val depth: Float // 0..1, higher = closer = moves more with tilt
    )

    private val stars = List(70) { i ->
        val rnd = pseudoRandom(i)
        Star(
            nx = rnd,
            ny = pseudoRandom(i * 7 + 3),
            size = 1f + pseudoRandom(i * 13 + 1) * 1.8f,
            twinkleSpeed = 0.4f + pseudoRandom(i * 5 + 2) * 1.2f,
            phase = pseudoRandom(i * 11 + 4) * 6.28f,
            driftSpeed = 0.005f + pseudoRandom(i * 17 + 5) * 0.01f,
            depth = pseudoRandom(i * 19 + 6)
        )
    }

    private fun pseudoRandom(seed: Int): Float {
        val x = sin(seed.toDouble() * 12.9898) * 43758.5453
        return (x - kotlin.math.floor(x)).toFloat()
    }

    // ── FIELD DATA (normalized 0..1 positions, resolved to px in onDraw) ──
    private data class Fog(
        val nx: Float, val ny: Float, val radiusFactor: Float,
        val speedX: Float, val speedY: Float, val phase: Float
    )

    private val fogBlobs = listOf(
        Fog(0.2f, 0.25f, 0.55f, 0.03f, 0.02f, 0f),
        Fog(0.8f, 0.65f, 0.60f, 0.02f, 0.035f, 2.1f),
        Fog(0.5f, 0.85f, 0.50f, 0.025f, 0.018f, 4.4f)
    )

    private data class Stream(val ny: Float, val speed: Float, val amplitude: Float, val phase: Float)
    private val streams = listOf(
        Stream(0.30f, 0.05f, 0.06f, 0f),
        Stream(0.55f, 0.035f, 0.045f, 1.8f),
        Stream(0.75f, 0.045f, 0.05f, 3.5f)
    )

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val t = elapsed()
        currentColor = blendColor(currentColor, colorFor(state), 0.02f)

        drawProceduralFog(canvas, w, h, t)
        drawStarfield(canvas, w, h, t)
        drawEnergyStreams(canvas, w, h, t)
        drawLightDistortion(canvas, w, h, t)
    }

    // PROCEDURAL FOG — large soft color blobs drifting on independent
    // slow paths, very low alpha, tinted by current state
    private fun drawProceduralFog(c: Canvas, w: Float, h: Float, t: Float) {
        for (f in fogBlobs) {
            val x = w * (f.nx + sin(t * f.speedX + f.phase) * 0.08f)
            val y = h * (f.ny + cos(t * f.speedY + f.phase) * 0.08f)
            val radius = w * f.radiusFactor
            if (radius <= 0f) continue
            fogPaint.shader = RadialGradient(
                x, y, radius,
                intArrayOf(colorWithAlpha(currentColor, 18), colorWithAlpha(currentColor, 0)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            c.drawCircle(x, y, radius, fogPaint)
        }
    }

    // STARFIELD — twinkling dots with slow downward drift, plus real
    // device-tilt parallax: closer stars (higher depth) shift more
    // than farther ones when the phone tilts, same principle as true
    // 3D parallax without needing a 3D engine at all.
    private fun drawStarfield(c: Canvas, w: Float, h: Float, t: Float) {
        for (s in stars) {
            val y = (s.ny + t * s.driftSpeed) % 1f
            val x = s.nx
            val twinkle = 0.4f + 0.6f * ((sin(t * s.twinkleSpeed + s.phase) + 1f) / 2f)
            starPaint.alpha = (twinkle * 200).toInt().coerceIn(30, 200)
            val parallaxX = x * w + tiltX * s.depth * 40f
            val parallaxY = y * h + tiltY * s.depth * 40f
            c.drawCircle(parallaxX, parallaxY, s.size, starPaint)
        }
    }

    // ENERGY STREAMS — flowing horizontal current lines, sine-wobbled,
    // scrolling slowly left-to-right ("energy streams" in the roadmap)
    private fun drawEnergyStreams(c: Canvas, w: Float, h: Float, t: Float) {
        streamPaint.color = currentColor
        for (s in streams) {
            streamPaint.alpha = 26
            streamPaint.strokeWidth = 1.5f
            var prevX = -0.05f * w
            var prevY = h * (s.ny + sin(t * s.speed + s.phase) * s.amplitude)
            val segments = 24
            for (i in 1..segments) {
                val nx = -0.05f + 1.1f * (i / segments.toFloat())
                val x = nx * w
                val y = h * (s.ny + sin(nx * 6.28f + t * s.speed * 4f + s.phase) * s.amplitude)
                c.drawLine(prevX, prevY, x, y, streamPaint)
                prevX = x; prevY = y
            }
        }
    }

    // LIGHT DISTORTION — a single large, very soft glow near where the
    // orb sits, breathing opposite the Core's own halo so the room
    // itself feels like it's responding rather than repeating
    private fun drawLightDistortion(c: Canvas, w: Float, h: Float, t: Float) {
        val cx = w * 0.5f
        val cy = h * 0.32f
        val breathe = 0.85f + 0.15f * sin(t * 0.35f + 3.14f)
        val radius = w * 0.9f * breathe
        if (radius <= 0f) return
        distortionPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(colorWithAlpha(currentColor, 22), colorWithAlpha(currentColor, 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, radius, distortionPaint)
    }

    // ── HELPERS ──────────────────────────────────────────────────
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
