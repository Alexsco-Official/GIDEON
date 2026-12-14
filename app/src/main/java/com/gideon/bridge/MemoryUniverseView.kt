package com.gideon.bridge

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ================================================================
// MEMORY UNIVERSE — Phase Four ("Living Memory")
// ----------------------------------------------------------------
// "Every memory becomes an object. Recent memories orbit close.
//  Older memories drift away. Important memories become larger.
//  Searching memory becomes travelling through Gideon's universe."
//
// Honest scope note: there's no semantic/embedding data anywhere in
// this codebase to make "related memories attract one another" a
// real thing — that would need actual content analysis this app
// doesn't do. What's real here: distance from center = recency
// (ChatRoom.lastUpdated), size = importance (message count in that
// room), and same-day rooms get clustered into the same angular
// band as a defensible, honest stand-in for "related" rather than a
// fake semantic claim.
// ================================================================

data class MemoryNode(
    val room: ChatRoom,
    val messageCount: Int,
    val dayBucket: Long // start-of-day timestamp, used for clustering
)

class MemoryUniverseView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onNodeTap: ((ChatRoom) -> Unit)? = null

    private data class RuntimeNode(
        val node: MemoryNode,
        val orbitRadiusFactor: Float, // 0 = newest/closest, 1 = oldest/furthest
        val sizeFactor: Float,        // 0..1, log-scaled message count
        val baseAngleDeg: Float,
        val orbitSpeed: Float,        // degrees/sec — slower further out
        var screenX: Float = 0f,
        var screenY: Float = 0f,
        var screenRadius: Float = 0f
    )

    private var runtimeNodes: List<RuntimeNode> = emptyList()

    fun setRooms(nodes: List<MemoryNode>) {
        if (nodes.isEmpty()) {
            runtimeNodes = emptyList()
            invalidate()
            return
        }
        val oldest = nodes.minOf { it.room.lastUpdated }
        val newest = nodes.maxOf { it.room.lastUpdated }
        val hasRealSpread = newest > oldest
        val span = (newest - oldest).coerceAtLeast(1L)
        val maxCount = nodes.maxOf { it.messageCount }.coerceAtLeast(1)

        // group by day so same-day rooms share an angular band —
        // the "related memories attract" stand-in described above
        val dayGroups = nodes.map { it.dayBucket }.distinct().sorted()

        runtimeNodes = nodes.mapIndexed { i, n ->
            // Bug fix: with one room, or several updated at the exact
            // same instant, oldest == newest, so the old formula
            // divided by a degenerate span and pushed everything to
            // orbitRadiusFactor = 1 — the far edge — when a single
            // recent memory should sit close to center instead. Only
            // fall back to the oldest/newest ratio when there's an
            // actual time spread to measure.
            val radiusFactor = if (!hasRealSpread) {
                0.18f
            } else {
                val recency = (n.room.lastUpdated - oldest).toFloat() / span // 0..1, 1=newest
                (1f - recency).coerceIn(0.1f, 1f)
            }.let {
                // denser cluster: compress the whole range inward
                // instead of letting the oldest memory sit at the
                // literal screen edge
                0.15f + it * 0.55f
            }

            val sizeFactor = (kotlin.math.ln(1f + n.messageCount.toFloat()) /
                kotlin.math.ln(1f + maxCount.toFloat())).coerceIn(0.3f, 1f)

            val groupIndex = dayGroups.indexOf(n.dayBucket)
            val groupAngle = 360f * groupIndex / dayGroups.size
            val withinGroupOffset = (((n.room.id.hashCode() % 41) + 41) % 41) - 20 // -20..20 deg jitter

            RuntimeNode(
                node = n,
                orbitRadiusFactor = radiusFactor,
                sizeFactor = sizeFactor,
                baseAngleDeg = groupAngle + withinGroupOffset,
                orbitSpeed = 1.5f + (1f - radiusFactor) * 3f // closer = faster
            )
        }
        invalidate()
    }

    private val startTime = System.currentTimeMillis()
    private fun elapsed(): Float = (System.currentTimeMillis() - startTime) / 1000f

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

    private val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = Color.parseColor("#1E3A5F")
    }
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C8D6E8")
        textSize = 11f.dp
        textAlign = Paint.Align.CENTER
        setShadowLayer(4f.dp, 0f, 0f, Color.argb(200, 0, 0, 0)) // legibility over the starfield without a solid pill
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxRadius = min(width, height) / 2f * 0.88f
        if (maxRadius <= 0f) return
        val t = elapsed()

        // faint orbit rings for scale reference — three bands
        for (band in 1..3) {
            orbitPaint.alpha = 40
            canvas.drawCircle(cx, cy, maxRadius * band / 3f, orbitPaint)
        }

        for (rn in runtimeNodes) {
            val angle = Math.toRadians((rn.baseAngleDeg + t * rn.orbitSpeed).toDouble())
            val r = 24f.dp + rn.orbitRadiusFactor * (maxRadius - 24f.dp)
            val x = cx + cos(angle).toFloat() * r
            val y = cy + sin(angle).toFloat() * r
            val nodeRadius = 6f.dp + rn.sizeFactor * 20f.dp

            rn.screenX = x; rn.screenY = y; rn.screenRadius = nodeRadius

            // recency also controls brightness — "forgotten memories
            // slowly fade into the distance"
            val brightness = (140 + rn.orbitRadiusFactor.let { (1f - it) * 115f }).toInt().coerceIn(80, 255)
            val accent = Color.rgb(37, 99, 235) // app accent
            val lit = Color.rgb(
                (Color.red(accent) * brightness / 255f).toInt(),
                (Color.green(accent) * brightness / 255f).toInt(),
                (Color.blue(accent) * brightness / 255f).toInt()
            )

            glowPaint.shader = RadialGradient(
                x, y, nodeRadius * 2.4f,
                intArrayOf(Color.argb(90, Color.red(lit), Color.green(lit), Color.blue(lit)), Color.TRANSPARENT),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(x, y, nodeRadius * 2.4f, glowPaint)

            nodePaint.shader = RadialGradient(
                x, y, nodeRadius,
                intArrayOf(Color.WHITE, lit),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(x, y, nodeRadius, nodePaint)

            // label: truncated to fit, drawn every frame at the
            // node's current orbit position so it travels with it
            labelPaint.alpha = brightness.coerceIn(140, 230)
            canvas.drawText(truncateLabel(rn.node.room.name, nodeRadius), x, y + nodeRadius + 14f.dp, labelPaint)
        }
    }

    private fun truncateLabel(name: String, nodeRadius: Float): String {
        val maxChars = (10 + (nodeRadius / 2f.dp).toInt()).coerceIn(10, 22)
        return if (name.length <= maxChars) name else name.take(maxChars - 1).trimEnd() + "…"
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val hit = runtimeNodes
                .filter { distance(it.screenX, it.screenY, event.x, event.y) <= it.screenRadius + 16f.dp }
                .minByOrNull { distance(it.screenX, it.screenY, event.x, event.y) }
            hit?.let { onNodeTap?.invoke(it.node.room) }
            performClick()
            return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun distance(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x1 - x2; val dy = y1 - y2
        return sqrt(dx * dx + dy * dy)
    }

    private val Float.dp: Float
        get() = this * resources.displayMetrics.density
}
