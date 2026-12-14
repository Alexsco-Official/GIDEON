package com.gideon.bridge

import android.app.AlertDialog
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
// Phase Four — Living Memory.
// ----------------------------------------------------------------
// This used to be a flat vertical scroll of every message from every
// room, grouped by a plain text label. Replaced with MemoryUniverseView:
// each room is a glowing node — closer to center + brighter = more
// recent, bigger = more messages in it. Tapping a node slides up a
// panel with that room's actual conversation (same bubble rendering
// as before, just scoped to one room and reached by tapping into the
// universe instead of scrolling past it).
// ================================================================
class ChatHistoryActivity : AppCompatActivity() {

    private lateinit var universeView: MemoryUniverseView
    private lateinit var detailPanel: LinearLayout
    private lateinit var detailScroll: ScrollView
    private lateinit var detailContent: LinearLayout
    private lateinit var detailTitle: TextView
    private lateinit var roomManager: ChatRoomManager
    private var panelOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        roomManager = ChatRoomManager(this)

        val root = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Phase Two's living background, reused here too — the memory
        // universe is still Gideon's universe, not a separate world.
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

        // ── HEADER (glass, matching the rest of the app) ──────────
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
            text = "Memory"
            textSize = 18f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { setMargins(12.dp, 0, 0, 0) }
        }

        val clearBtn = TextView(this).apply {
            text = "Clear"
            textSize = 13f
            setTextColor(Color.parseColor("#EF4444"))
            setPadding(8.dp, 4.dp, 8.dp, 4.dp)
        }

        header.addView(backBtn)
        header.addView(titleTv)
        header.addView(clearBtn)
        column.addView(header)

        // ── UNIVERSE + empty state, stacked in a FrameLayout ──────
        val universeFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        val emptyState = TextView(this).apply {
            text = "No memories yet.\nStart a conversation and it'll show up here."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#8494A8"))
            setLineSpacing(4f.dp, 1f)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER
            )
            visibility = View.GONE
        }

        universeView = MemoryUniverseView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
            onNodeTap = { room -> openRoomDetail(room) }
        }

        universeFrame.addView(emptyState)
        universeFrame.addView(universeView)
        column.addView(universeFrame)
        root.addView(column)

        // ── DETAIL PANEL — slides up from the bottom on node tap ──
        detailPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#0A1424"), Color.parseColor("#060D18"))
            )
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.heightPixels * 0.62f).toInt(),
                Gravity.BOTTOM
            )
            elevation = 24f.dp
            translationY = resources.displayMetrics.heightPixels * 0.62f // start hidden below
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
            setPadding(16.dp, 4.dp, 16.dp, 24.dp)
        }
        detailScroll.addView(detailContent)
        detailPanel.addView(detailScroll)

        root.addView(detailPanel)
        setContentView(root)

        refreshUniverse(emptyState)

        clearBtn.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Clear memory")
                .setMessage("This will permanently delete every conversation. Are you sure?")
                .setPositiveButton("Clear") { _, _ ->
                    try { roomManager.clearAllHistory() } catch (e: Exception) { e.printStackTrace() }
                    GideonClient.clearMemory {}
                    closeDetail()
                    refreshUniverse(emptyState)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun refreshUniverse(emptyState: TextView) {
        val rooms = roomManager.loadRooms()
        if (rooms.isEmpty()) {
            emptyState.visibility = View.VISIBLE
            universeView.setRooms(emptyList())
            return
        }
        emptyState.visibility = View.GONE

        val dayFormatter = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
        val nodes = rooms.mapNotNull { room ->
            val count = roomManager.loadRoomMessages(room.id).length()
            if (count == 0) return@mapNotNull null
            val dayBucket = dayFormatter.format(java.util.Date(room.lastUpdated)).toLongOrNull() ?: 0L
            MemoryNode(room = room, messageCount = count, dayBucket = dayBucket)
        }
        universeView.setRooms(nodes)
    }

    // ── DETAIL PANEL open/close ─────────────────────────────────
    private fun openRoomDetail(room: ChatRoom) {
        detailTitle.text = room.name
        detailContent.removeAllViews()

        val messages = roomManager.loadRoomMessages(room.id)
        for (idx in 0 until messages.length()) {
            try {
                val msg = messages.getJSONObject(idx)
                val userMsg = msg.optString("user", "")
                val gideonMsg = msg.optString("gideon", "")
                val ts = msg.optLong("timestamp", 0L)
                val timeStr = if (ts > 0L)
                    java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ts))
                else ""
                if (userMsg.isNotBlank()) addHistoryBubble(detailContent, userMsg, true, timeStr)
                if (gideonMsg.isNotBlank()) addHistoryBubble(detailContent, gideonMsg, false, timeStr)
            } catch (e: Exception) { e.printStackTrace() }
        }

        detailPanel.animate().cancel()
        detailPanel.animate()
            .translationY(0f)
            .setDuration(280)
            .setInterpolator(DecelerateInterpolator())
            .start()
        panelOpen = true

        detailScroll.post { detailScroll.fullScroll(View.FOCUS_DOWN) }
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

    // ── message bubble rendering (unchanged from the previous flat-
    // list version, just now scoped to a single tapped room) ──────
    private fun addHistoryBubble(container: LinearLayout, message: String, isUser: Boolean, timeStr: String) {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(if (isUser) 48.dp else 8.dp, 4.dp, if (isUser) 8.dp else 48.dp, 4.dp)
            }
        }

        val bubble = TextView(this).apply {
            text = message
            textSize = 14f
            setTextColor(if (isUser) Color.WHITE else Color.parseColor("#C8D6E8"))
            setPadding(14.dp, 10.dp, 14.dp, 10.dp)
            setLineSpacing(3f, 1f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                if (isUser) {
                    colors = intArrayOf(Color.parseColor("#2563EB"), Color.parseColor("#1D4ED8"))
                    orientation = GradientDrawable.Orientation.TL_BR
                    cornerRadii = floatArrayOf(18f.dp, 18f.dp, 4f.dp, 4f.dp, 18f.dp, 18f.dp, 18f.dp, 18f.dp)
                } else {
                    setColor(Color.parseColor("#0C1A2E"))
                    setStroke(1, Color.parseColor("#162847"))
                    cornerRadii = floatArrayOf(4f.dp, 4f.dp, 18f.dp, 18f.dp, 18f.dp, 18f.dp, 18f.dp, 18f.dp)
                }
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { gravity = if (isUser) Gravity.END else Gravity.START }
        }

        val timeTv = TextView(this).apply {
            text = timeStr
            textSize = 10f
            setTextColor(Color.parseColor("#6B8CB0"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { gravity = if (isUser) Gravity.END else Gravity.START; topMargin = 2.dp }
        }

        wrapper.addView(bubble)
        wrapper.addView(timeTv)
        container.addView(wrapper)
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density + 0.5f).toInt()

    private val Float.dp: Float
        get() = this * resources.displayMetrics.density
}
