package com.gideon.bridge

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// ================================================================
// Phase 10 — Knowledge Universe.
// ----------------------------------------------------------------
// Separate screen from ChatHistoryActivity/MemoryUniverseView on
// purpose — that screen visualizes conversations (chat rooms), this
// one visualizes the knowledge graph (concepts and their relationships,
// built up by Phases 2/3/6 on the backend). Different data, kept
// separate rather than forcing one screen to do both. Structure
// deliberately mirrors ChatHistoryActivity closely, same header
// pattern, same slide-up detail panel, so this feels consistent with
// the rest of the app rather than a bolted-on prototype.
// ================================================================
class KnowledgeUniverseActivity : AppCompatActivity() {

    private lateinit var universeView: KnowledgeUniverseView
    private lateinit var detailPanel: LinearLayout
    private lateinit var detailScroll: ScrollView
    private lateinit var detailContent: LinearLayout
    private lateinit var detailTitle: TextView
    private var panelOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val livingBg = GideonLivingBackground(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            state = CoreState.DORMANT
        }
        root.addView(livingBg)

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // ── HEADER ─────────────────────────────────────────────────
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16.dp, 48.dp, 16.dp, 16.dp)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#EB0D1B2E"), Color.parseColor("#8C0D1B2E"))
            )
        }

        val backBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_media_previous)
            setColorFilter(Color.parseColor("#2563EB"))
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(40.dp, 40.dp)
            setOnClickListener {
                finish()
                overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right)
            }
        }

        val titleTv = TextView(this).apply {
            text = "Knowledge"
            textSize = 18f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { setMargins(12.dp, 0, 0, 0) }
        }

        val refreshBtn = TextView(this).apply {
            text = "Refresh"
            textSize = 13f
            setTextColor(Color.parseColor("#2563EB"))
            setPadding(8.dp, 4.dp, 8.dp, 4.dp)
        }

        header.addView(backBtn)
        header.addView(titleTv)
        header.addView(refreshBtn)
        column.addView(header)

        // ── UNIVERSE + empty state + loading state ────────────────
        val universeFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        val emptyState = TextView(this).apply {
            text = "The knowledge graph is temporarily unavailable pending a verified, authenticated backend API."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#8494A8"))
            setLineSpacing(4f.dp, 1f)
            setPadding(32.dp, 0, 32.dp, 0)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER
            )
            visibility = View.VISIBLE
        }

        val loadingState = TextView(this).apply {
            text = "Loading..."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#8494A8"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER
            )
            visibility = View.GONE
        }

        universeView = KnowledgeUniverseView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
            onNodeTap = { node, related -> openNodeDetail(node, related) }
        }

        universeFrame.addView(universeView)
        universeFrame.addView(emptyState)
        universeFrame.addView(loadingState)
        column.addView(universeFrame)
        root.addView(column)

        // ── DETAIL PANEL ───────────────────────────────────────────
        detailPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#0A1424"), Color.parseColor("#060D18"))
            )
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.heightPixels * 0.5f).toInt(),
                Gravity.BOTTOM
            )
            elevation = 24f.dp
            translationY = resources.displayMetrics.heightPixels * 0.5f
        }

        val detailHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(20.dp, 16.dp, 12.dp, 12.dp)
        }
        detailTitle = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.parseColor("#8494A8"))
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(36.dp, 36.dp)
            setOnClickListener { closeDetail() }
        }
        detailHeader.addView(detailTitle)
        detailHeader.addView(closeBtn)
        detailPanel.addView(detailHeader)

        detailScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        detailContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.dp, 4.dp, 20.dp, 24.dp)
        }
        detailScroll.addView(detailContent)
        detailPanel.addView(detailScroll)

        root.addView(detailPanel)
        setContentView(root)

        universeView.setNodes(emptyList())
        refreshBtn.isEnabled = false
        refreshBtn.alpha = 0.5f
    }

    // ── DETAIL PANEL open/close ─────────────────────────────────
    private fun openNodeDetail(node: KnowledgeGraphNode, related: List<KnowledgeGraphNode>) {
        detailTitle.text = node.label
        detailContent.removeAllViews()

        addDetailRow("Category", node.category.replaceFirstChar { it.uppercase() })

        if (related.isEmpty()) {
            addDetailRow("Connections", "None yet")
        } else {
            val header = TextView(this).apply {
                text = "Connected to"
                textSize = 12f
                setTextColor(Color.parseColor("#6B8CB0"))
                setPadding(0, 12.dp, 0, 6.dp)
            }
            detailContent.addView(header)
            related.forEach { r ->
                val row = TextView(this).apply {
                    text = "•  ${r.label}"
                    textSize = 14f
                    setTextColor(Color.parseColor("#C8D6E8"))
                    setPadding(4.dp, 4.dp, 4.dp, 4.dp)
                }
                detailContent.addView(row)
            }
        }

        detailPanel.animate().cancel()
        detailPanel.animate()
            .translationY(0f)
            .setDuration(280)
            .setInterpolator(DecelerateInterpolator())
            .start()
        panelOpen = true
    }

    private fun addDetailRow(label: String, value: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 4.dp, 0, 4.dp)
        }
        val labelTv = TextView(this).apply {
            text = label
            textSize = 13f
            setTextColor(Color.parseColor("#6B8CB0"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueTv = TextView(this).apply {
            text = value
            textSize = 13f
            setTextColor(Color.WHITE)
        }
        row.addView(labelTv)
        row.addView(valueTv)
        detailContent.addView(row)
    }

    private fun closeDetail() {
        if (!panelOpen) return
        detailPanel.animate().cancel()
        detailPanel.animate()
            .translationY(detailPanel.height.toFloat())
            .setDuration(220)
            .setInterpolator(DecelerateInterpolator())
            .start()
        panelOpen = false
    }

    override fun onBackPressed() {
        if (panelOpen) {
            closeDetail()
        } else {
            super.onBackPressed()
        }
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density + 0.5f).toInt()

    private val Float.dp: Float
        get() = this * resources.displayMetrics.density
}
