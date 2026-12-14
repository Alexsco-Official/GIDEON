package com.gideon.bridge

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.setPadding
import kotlinx.serialization.json.*

// ================================================================
// PHASE 12 — FILE WORKSPACE
// ----------------------------------------------------------------
// Fifth and final workspace on the block system. Uses the new
// file_list block type plus existing text/action_row — file browsing
// is fundamentally a list with icons and a couple of destructive
// actions (Delete), both already handled generically by
// BlockRenderer's confirmation guard.
// ================================================================

private var fileWorkspaceRoot: ConstraintLayout? = null
private var fileActionCallback: ((String) -> Unit)? = null
private var fileActionButtons: MutableList<Button> = mutableListOf()
private var fileOfflineBanner: TextView? = null
private var fileBlockContainer: LinearLayout? = null

internal fun MainActivity.showFileWorkspace(
    state: WorkspaceState,
    onAction: (action: String) -> Unit
) {
    hideFileWorkspace()
    fileActionCallback = onAction

    val isDark = isDarkTheme
    val bg = if (isDark) Color.parseColor("#060D18") else Color.parseColor("#EFF6FF")
    val surface = if (isDark) Color.parseColor("#0D1B2E") else Color.parseColor("#FFFFFF")
    val textPrimary = if (isDark) Color.parseColor("#E6EEF8") else Color.parseColor("#0C1A2E")
    val textSecondary = if (isDark) Color.parseColor("#8494A8") else Color.parseColor("#475569")
    val accent = Color.parseColor("#2563EB")
    val theme = BlockTheme(textPrimary, textSecondary, surface, accent)

    val root = ConstraintLayout(this).apply { setBackgroundColor(bg) }
    val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20.dp) }

    // ── Header ───────────────────────────────────────────────────
    val headerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    headerRow.addView(ImageView(this).apply {
        setImageResource(android.R.drawable.ic_menu_revert)
        setColorFilter(accent)
        setPadding(4.dp)
        setOnClickListener { onAction(WorkspaceAction.BACK) }
    })
    headerRow.addView(TextView(this).apply {
        text = state.data["title"]?.jsonPrimitive?.contentOrNull ?: state.title
        textSize = 18f
        setTextColor(textPrimary)
        setPadding(8.dp, 0, 0, 0)
    })
    column.addView(headerRow, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = 4.dp })

    state.data["subtitle"]?.jsonPrimitive?.contentOrNull?.let {
        column.addView(TextView(this).apply {
            text = it; textSize = 22f; setTextColor(textPrimary); setPadding(0, 0, 0, 14.dp)
        })
    }

    // ── Offline banner ───────────────────────────────────────────
    val banner = TextView(this).apply {
        text = "Offline — showing your last file listing. Actions are paused."
        textSize = 12f
        setTextColor(Color.WHITE)
        setPadding(14.dp, 10.dp, 14.dp, 10.dp)
        background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = 12f.dp; setColor(Color.parseColor("#B45309"))
        }
        visibility = View.GONE
    }
    column.addView(banner, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = 12.dp })
    fileOfflineBanner = banner

    // ── Blocks (this is the entire body) ────────────────────────
    val blockContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val blocks = parseBlocks(state.data["blocks"])
    fileActionButtons = renderBlocks(blockContainer, blocks, theme, onAction).toMutableList()
    fileBlockContainer = blockContainer

    val scroll = ScrollView(this)
    scroll.addView(blockContainer, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ))
    column.addView(scroll, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
    ))

    if (workspaceManager.isOffline) setFileWorkspaceOffline(true)

    root.addView(column, ConstraintLayout.LayoutParams(
        ConstraintLayout.LayoutParams.MATCH_PARENT, ConstraintLayout.LayoutParams.MATCH_PARENT
    ))
    binding.mainContent.addView(root, ConstraintLayout.LayoutParams(
        ConstraintLayout.LayoutParams.MATCH_PARENT, ConstraintLayout.LayoutParams.MATCH_PARENT
    ))
    fileWorkspaceRoot = root
    root.translationY = 60f.dp
    root.alpha = 0f
    root.animate().translationY(0f).alpha(1f).setDuration(280).start()
}

internal fun MainActivity.updateFileWorkspace(state: WorkspaceState) {
    val cb = fileActionCallback ?: return
    showFileWorkspace(state, cb)
}

internal fun MainActivity.setFileWorkspaceOffline(offline: Boolean) {
    fileOfflineBanner?.visibility = if (offline) View.VISIBLE else View.GONE
    fileActionButtons.forEach { btn ->
        btn.isEnabled = !offline
        btn.alpha = if (offline) 0.4f else 1f
    }
}

internal fun MainActivity.hideFileWorkspace() {
    fileWorkspaceRoot?.let { root ->
        root.animate().alpha(0f).translationY(40f.dp).setDuration(200)
            .withEndAction { binding.mainContent.removeView(root) }
            .start()
    }
    fileWorkspaceRoot = null
    fileActionCallback = null
}
