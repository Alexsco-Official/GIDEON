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
// KNOWLEDGE UNIVERSE — Phase 10 ("Visual Canvas")
// ----------------------------------------------------------------
// Same visual DNA as MemoryUniverseView (glow, orbit rings, gentle
// rotation, tap-to-open) deliberately reused rather than rebuilt from
// scratch — that view already proved this style works and compiles
// cleanly. This is a separate file, not an edit to that one, so the
// existing chat-room Memory screen is untouched.
//
// What's actually different from MemoryUniverseView, on purpose:
//   - Distance from center = connectivity, not recency. A concept
//     doesn't really have a meaningful "age" the way a conversation
//     does; how connected it is to other concepts is the more honest
//     signal here. Well-linked nodes sit near the center, isolated
//     ones drift toward the edge.
//   - Angular clustering by category instead of by day — same
//     "related things share an angular band" trick, just keyed to
//     data that's actually semantic now.
//   - Color per category, not one fixed blue for everything.
//   - Real connection lines drawn between related nodes. This was
//     the single biggest gap in the original: despite being called a
//     "universe," it never drew a single line between anything, so
//     no relationship was ever actually visible.
// ================================================================

data class KnowledgeGraphNode(
    val id: String,
    val label: String,
    val category: String,
    val relatedTo: List<String>
)

class KnowledgeUniverseView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onNodeTap: ((KnowledgeGraphNode, List<KnowledgeGraphNode>) -> Unit)? = null

    private data class RuntimeNode(
        val node: KnowledgeGraphNode,
        val orbitRadiusFactor: Float, // 0 = highly connected/central, 1 = isolated/edge
        val sizeFactor: Float,        // 0..1, log-scaled by connection count
        val baseAngleDeg: Float,
        val orbitSpeed: Float,
        val color: Int,
        var screenX: Float = 0f,
        var screenY: Float = 0f,
        var screenRadius: Float = 0f
    )

    private var runtimeNodes: List<RuntimeNode> = emptyList()
    private var connectionPairs: List<Pair<RuntimeNode, RuntimeNode>> = emptyList()

    private val categoryPalette = listOf(
        Color.parseColor("#2563EB"), // blue
        Color.parseColor("#7C3AED"), // purple
        Color.parseColor("#059669"), // green
        Color.parseColor("#DC2626"), // red
        Color.parseColor("#D97706"), // amber
        Color.parseColor("#DB2777"), // pink
        Color.parseColor("#0891B2"), // cyan
        Color.parseColor("#65A30D"), // lime
    )

    private fun colorForCategory(category: String): Int {
        val h = category.lowercase().hashCode().let { if (it < 0) -it else it }
        return categoryPalette[h % categoryPalette.size]
    }

    fun setNodes(nodes: List<KnowledgeGraphNode>) {
        if (nodes.isEmpty()) {
            runtimeNodes = emptyList()
            connectionPairs = emptyList()
            invalidate()
            return
        }

        val maxConnections = nodes.maxOf { it.relatedTo.size }.coerceAtLeast(1)
        val categories = nodes.map { it.category }.distinct().sorted()

        runtimeNodes = nodes.map { n ->
            val connectivity = n.relatedTo.size.toFloat() / maxConnections // 0..1, 1 = most connected
            // more connected => smaller factor => closer to center. Same
            // "compress inward, don't let anything sit at the literal
            // edge" pattern MemoryUniverseView already uses.
            val radiusFactor = 0.15f + (1f - connectivity) * 0.55f

            val sizeFactor = (kotlin.math.ln(1f + n.relatedTo.size.toFloat()) /
                kotlin.math.ln(1f + maxConnections.toFloat())).coerceIn(0.3f, 1f)

            val groupIndex = categories.indexOf(n.category)
            val groupAngle = 360f * groupIndex / categories.size
            val withinGroupOffset = (((n.id.hashCode() % 41) + 41) % 41) - 20

            RuntimeNode(
                node = n,
                orbitRadiusFactor = radiusFactor,
                sizeFactor = sizeFactor,
                baseAngleDeg = groupAngle + withinGroupOffset,
                orbitSpeed = 1.5f + (1f - radiusFactor) * 3f,
                color = colorForCategory(n.category)
            )
        }

        // build the connection-line list once here, not per frame —
        // relations are stored bidirectionally by the backend (A->B
        // and B->A both exist), so dedupe into one line per pair
        val byId = runtimeNodes.associateBy { it.node.id }
        val seen = mutableSetOf<String>()
        val pairs = mutableListOf<Pair<RuntimeNode, RuntimeNode>>()
        for (rn in runtimeNodes) {
            for (relId in rn.node.relatedTo) {
                val other = byId[relId] ?: continue
                val key = listOf(rn.node.id, relId).sorted().joinToString("|")
                if (key in seen) continue
                seen += key
                pairs += rn to other
            }
        }
        connectionPairs = pairs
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
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f.dp
        color = Color.parseColor("#4A6FA5")
    }
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C8D6E8")
        textSize = 11f.dp
        textAlign = Paint.Align.CENTER
        setShadowLayer(4f.dp, 0f, 0f, Color.argb(200, 0, 0, 0))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxRadius = min(width, height) / 2f * 0.88f
        if (maxRadius <= 0f) return
        val t = elapsed()

        for (band in 1..3) {
            orbitPaint.alpha = 40
            canvas.drawCircle(cx, cy, maxRadius * band / 3f, orbitPaint)
        }

        // pass 1 — every node's current screen position, computed
        // once so the line pass below can use final coordinates
        for (rn in runtimeNodes) {
            val angle = Math.toRadians((rn.baseAngleDeg + t * rn.orbitSpeed).toDouble())
            val r = 24f.dp + rn.orbitRadiusFactor * (maxRadius - 24f.dp)
            rn.screenX = cx + cos(angle).toFloat() * r
            rn.screenY = cy + sin(angle).toFloat() * r
            rn.screenRadius = 6f.dp + rn.sizeFactor * 20f.dp
        }

        // pass 2 — relationship lines, drawn under the nodes so they
        // read as connections rather than overlapping clutter
        for ((a, b) in connectionPairs) {
            linePaint.alpha = 90
            canvas.drawLine(a.screenX, a.screenY, b.screenX, b.screenY, linePaint)
        }

        // pass 3 — the nodes themselves
        for (rn in runtimeNodes) {
            val x = rn.screenX
            val y = rn.screenY
            val nodeRadius = rn.screenRadius

            val brightness = (140 + rn.orbitRadiusFactor.let { (1f - it) * 115f }).toInt().coerceIn(80, 255)
            val lit = Color.rgb(
                (Color.red(rn.color) * brightness / 255f).toInt(),
                (Color.green(rn.color) * brightness / 255f).toInt(),
                (Color.blue(rn.color) * brightness / 255f).toInt()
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

            labelPaint.alpha = brightness.coerceIn(140, 230)
            canvas.drawText(truncateLabel(rn.node.label, nodeRadius), x, y + nodeRadius + 14f.dp, labelPaint)
        }
    }

    private fun truncateLabel(label: String, nodeRadius: Float): String {
        val maxChars = (10 + (nodeRadius / 2f.dp).toInt()).coerceIn(10, 22)
        return if (label.length <= maxChars) label else label.take(maxChars - 1).trimEnd() + "…"
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val hit = runtimeNodes
                .filter { distance(it.screenX, it.screenY, event.x, event.y) <= it.screenRadius + 16f.dp }
                .minByOrNull { distance(it.screenX, it.screenY, event.x, event.y) }
            hit?.let { tapped ->
                val related = tapped.node.relatedTo.mapNotNull { relId ->
                    runtimeNodes.find { it.node.id == relId }?.node
                }
                onNodeTap?.invoke(tapped.node, related)
            }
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
