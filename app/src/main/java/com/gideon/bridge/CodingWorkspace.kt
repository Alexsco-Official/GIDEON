package com.gideon.bridge

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.setPadding
import kotlinx.serialization.json.*

// ================================================================
// PHASE 7 — CODING WORKSPACE
// ----------------------------------------------------------------
// Matches the mockup: file list, active file content, run output,
// pass/fail test list. Scope decision, stated plainly rather than
// silently skipped: this is a READ view of code Gideon is working
// on, not an editable code editor. Real syntax highlighting + an
// editable text buffer is a much bigger component (needs its own
// tokenizer/highlighter) — building a fake-editable one now would
// just get thrown away. Diff viewer and Git status from the
// doc's feature list aren't built yet either, same reason: no
// diff/git data in the current payload shape to render against.
// ================================================================

private var codingWorkspaceRoot: ConstraintLayout? = null
private var codingActionCallback: ((String) -> Unit)? = null
private var codingActionButtons: MutableList<Button> = mutableListOf()
private var codingOfflineBanner: TextView? = null

internal fun MainActivity.showCodingWorkspace(
    state: WorkspaceState,
    onAction: (action: String) -> Unit
) {
    hideCodingWorkspace()
    codingActionCallback = onAction

    val isDark = isDarkTheme
    val bg = if (isDark) Color.parseColor("#060D18") else Color.parseColor("#EFF6FF")
    val surface = if (isDark) Color.parseColor("#0D1B2E") else Color.parseColor("#FFFFFF")
    val surfaceAlt = if (isDark) Color.parseColor("#12233A") else Color.parseColor("#F1F5F9")
    val textPrimary = if (isDark) Color.parseColor("#E6EEF8") else Color.parseColor("#0C1A2E")
    val textSecondary = if (isDark) Color.parseColor("#8494A8") else Color.parseColor("#475569")
    val accent = Color.parseColor("#2563EB")
    val pass = Color.parseColor("#16A34A")
    val fail = Color.parseColor("#DC2626")

    val root = ConstraintLayout(this).apply {
        setBackgroundColor(bg)
        id = View.generateViewId()
    }
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(20.dp)
    }

    // ── Header ───────────────────────────────────────────────────
    val headerRow = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    headerRow.addView(ImageView(this).apply {
        setImageResource(android.R.drawable.ic_menu_revert)
        setColorFilter(accent)
        setPadding(4.dp)
        setOnClickListener { onAction(WorkspaceAction.BACK) }
    })
    headerRow.addView(TextView(this).apply {
        text = state.title
        textSize = 18f
        setTextColor(textPrimary)
        setPadding(8.dp, 0, 0, 0)
    })
    column.addView(headerRow, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = 14.dp })

    // ── Offline banner (hidden by default) ──────────────────────
    val banner = TextView(this).apply {
        text = "Offline — showing the last synced version. Run/Stop are paused."
        textSize = 12f
        setTextColor(Color.WHITE)
        setPadding(14.dp, 10.dp, 14.dp, 10.dp)
        background = GradientDrawable().apply { cornerRadius = 12f.dp; setColor(Color.parseColor("#B45309")) }
        visibility = View.GONE
    }
    column.addView(banner, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = 12.dp })
    codingOfflineBanner = banner

    // ── Files strip: IDE-style tabs, not chips ──────────────────
    val files = state.data["files"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
    val activeFile = state.data["active_file"]?.jsonPrimitive?.contentOrNull

    if (files.isNotEmpty()) {
        val filesRow = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val filesInner = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        files.forEach { fileName ->
            val isActive = fileName == activeFile
            val tab = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(12.dp, 8.dp, 12.dp, 8.dp)
                background = GradientDrawable().apply {
                    // Square-bottomed, rounded-top tab shape reads as
                    // an editor tab rather than a generic filter chip.
                    cornerRadii = floatArrayOf(10f.dp,10f.dp,10f.dp,10f.dp,0f,0f,0f,0f)
                    setColor(if (isActive) Color.parseColor("#1E1E1E") else surfaceAlt)
                    if (isActive) { setStroke(2, accent) }
                }
                setOnClickListener { onAction("open_file:$fileName") }
            }
            tab.addView(TextView(this).apply {
                text = fileGlyph(fileName) + " " + fileName
                textSize = 13f
                setTextColor(if (isActive) Color.WHITE else textSecondary)
                typeface = Typeface.MONOSPACE
            })
            filesInner.addView(tab, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 4.dp })
        }
        filesRow.addView(filesInner)
        column.addView(filesRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 0.dp })
    }

    val content = state.data["content"]?.jsonPrimitive?.contentOrNull
    if (!content.isNullOrBlank()) {
        val editorScroll = ScrollView(this)
        val editorBg = Color.parseColor("#1E1E1E") // real editor dark, not the app's surface color
        val editorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(0f,0f,12f.dp,12f.dp,12f.dp,12f.dp,12f.dp,12f.dp)
                setColor(editorBg)
            }
        }
        val lines = content.split("\n")
        // Line-number gutter — the single biggest visual tell of
        // "this is code" vs "this is a text card".
        val gutter = TextView(this).apply {
            text = (1..lines.size).joinToString("\n")
            typeface = Typeface.MONOSPACE
            textSize = 13f
            setTextColor(Color.parseColor("#5A5A5A"))
            gravity = Gravity.END
            setPadding(10.dp, 14.dp, 8.dp, 14.dp)
            setLineSpacing(4f.dp, 1f)
        }
        val codeText = TextView(this).apply {
            text = highlightCode(content)
            typeface = Typeface.MONOSPACE
            textSize = 13f
            setPadding(0, 14.dp, 14.dp, 14.dp)
            setLineSpacing(4f.dp, 1f)
        }
        editorRow.addView(gutter, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        editorRow.addView(codeText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        editorScroll.addView(editorRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        column.addView(editorScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 260.dp
        ).apply { bottomMargin = 14.dp })
    }

    // ── Gideon label ─────────────────────────────────────────────
    column.addView(TextView(this).apply {
        text = "Gideon"
        textSize = 12f
        setTextColor(accent)
        setPadding(0, 0, 0, 6.dp)
    })

    // ── Run output (terminal-style) ─────────────────────────────
    val runOutput = state.data["run_output"]?.jsonPrimitive?.contentOrNull
    if (!runOutput.isNullOrBlank()) {
        val terminal = TextView(this).apply {
            text = "$ " + runOutput.replace("\n", "\n") // prompt prefix on first line only, visually
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setTextColor(Color.parseColor("#94F5C4"))
            setPadding(14.dp, 12.dp, 14.dp, 12.dp)
            background = GradientDrawable().apply { cornerRadius = 12f.dp; setColor(Color.parseColor("#0A0F14")) }
            maxLines = 8
        }
        column.addView(terminal, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 12.dp })
    }

    // ── Tests ────────────────────────────────────────────────────
    val tests = state.data["tests"]?.jsonArray
    if (tests != null && tests.isNotEmpty()) {
        val testsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14.dp)
            background = GradientDrawable().apply { cornerRadius = 12f.dp; setColor(surface) }
        }
        tests.forEach { t ->
            val obj = t as? JsonObject ?: return@forEach
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "Test"
            val passed = obj["passed"]?.jsonPrimitive?.booleanOrNull ?: false
            testsCard.addView(TextView(this).apply {
                text = (if (passed) "\u2713 " else "\u2717 ") + name
                setTextColor(if (passed) pass else fail)
                textSize = 14f
                setPadding(0, 4.dp, 0, 4.dp)
            })
        }
        column.addView(testsCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 16.dp })
    }

    // ── Actions: Run / Stop / Ask Gideon ────────────────────────
    codingActionButtons = mutableListOf()
    val actionsAvailable = state.data["actions"]?.jsonArray
        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
        ?: listOf("run", "stop", "ask")
    val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; weightSum = actionsAvailable.size.toFloat() }
    actionsAvailable.forEach { action ->
        val resolved = WorkspaceAction.fromWire(action)
        val btn = Button(this).apply {
            text = resolved?.label ?: action.replaceFirstChar { it.uppercase() }
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = 14f.dp
                setColor(if (action == "stop") fail else accent)
            }
            setOnClickListener { onAction(action) }
        }
        codingActionButtons.add(btn)
        actionRow.addView(btn, LinearLayout.LayoutParams(0, 48.dp, 1f).apply {
            marginEnd = if (actionsAvailable.indexOf(action) != actionsAvailable.lastIndex) 8.dp else 0
        })
    }
    column.addView(actionRow)

    if (workspaceManager.isOffline) setCodingWorkspaceOffline(true)

    root.addView(column, ConstraintLayout.LayoutParams(
        ConstraintLayout.LayoutParams.MATCH_PARENT, ConstraintLayout.LayoutParams.MATCH_PARENT
    ))
    binding.mainContent.addView(root, ConstraintLayout.LayoutParams(
        ConstraintLayout.LayoutParams.MATCH_PARENT, ConstraintLayout.LayoutParams.MATCH_PARENT
    ))
    codingWorkspaceRoot = root
    root.translationY = 60f.dp
    root.alpha = 0f
    root.animate().translationY(0f).alpha(1f).setDuration(280).start()
}

internal fun MainActivity.updateCodingWorkspace(state: WorkspaceState) {
    val cb = codingActionCallback ?: return
    showCodingWorkspace(state, cb)
}

internal fun MainActivity.setCodingWorkspaceOffline(offline: Boolean) {
    codingOfflineBanner?.visibility = if (offline) View.VISIBLE else View.GONE
    codingActionButtons.forEach { btn ->
        btn.isEnabled = !offline
        btn.alpha = if (offline) 0.4f else 1f
    }
}

internal fun MainActivity.hideCodingWorkspace() {
    codingWorkspaceRoot?.let { root ->
        root.animate().alpha(0f).translationY(40f.dp).setDuration(200)
            .withEndAction { binding.mainContent.removeView(root) }
            .start()
    }
    codingWorkspaceRoot = null
    codingActionCallback = null
}
