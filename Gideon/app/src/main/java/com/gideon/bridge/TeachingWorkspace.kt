package com.gideon.bridge

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.setPadding
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

// ================================================================
// PHASE 6 — TEACHING WORKSPACE
// ----------------------------------------------------------------
// Renders WorkspaceState where workspace == Workspace.teaching.
// Built the same way MainActivityNotify.kt builds its capsule:
// plain code-built views added to binding.mainContent, no XML,
// so it matches the one UI-construction style already in this app
// instead of introducing a second one.
//
// This is the WorkspaceRenderer's teaching-specific branch, not the
// renderer itself — MainActivity should implement WorkspaceRenderer
// and call showTeachingWorkspace()/updateTeachingWorkspace() from
// onWorkspaceOpened()/onWorkspaceUpdated() when state.workspace is
// teaching, and hideTeachingWorkspace() from onWorkspaceClosed().
// ================================================================

private var teachingWorkspaceRoot: ConstraintLayout? = null
private var teachingActionCallback: ((String) -> Unit)? = null
private var teachingActionButtons: MutableList<Button> = mutableListOf()
private var teachingOfflineBanner: TextView? = null

internal fun MainActivity.showTeachingWorkspace(
    state: WorkspaceState,
    onAction: (action: String) -> Unit
) {
    hideTeachingWorkspace()
    teachingActionCallback = onAction

    val isDark = isDarkTheme
    val bg = if (isDark) Color.parseColor("#060D18") else Color.parseColor("#EFF6FF")
    val surface = if (isDark) Color.parseColor("#0D1B2E") else Color.parseColor("#FFFFFF")
    val textPrimary = if (isDark) Color.parseColor("#E6EEF8") else Color.parseColor("#0C1A2E")
    val textSecondary = if (isDark) Color.parseColor("#8494A8") else Color.parseColor("#475569")
    val accent = Color.parseColor("#2563EB")

    val root = ConstraintLayout(this).apply {
        setBackgroundColor(bg)
        id = View.generateViewId()
    }

    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        id = View.generateViewId()
        setPadding(20.dp)
    }

    // ── Header: back + breadcrumb + title ──────────────────────────
    val headerRow = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    val backBtn = ImageView(this).apply {
        setImageResource(android.R.drawable.ic_menu_revert)
        setColorFilter(accent)
        setPadding(4.dp)
        setOnClickListener { onAction("workspace.back") }
    }
    val breadcrumb = TextView(this).apply {
        text = state.title
        textSize = 13f
        setTextColor(textSecondary)
        setPadding(8.dp, 0, 0, 0)
    }
    headerRow.addView(backBtn)
    headerRow.addView(breadcrumb)
    column.addView(headerRow)

    val lessonTitle = TextView(this).apply {
        text = state.data.stringOrNull("topic") ?: state.title
        textSize = 22f
        setTextColor(textPrimary)
        setPadding(0, 8.dp, 0, 16.dp)
    }
    column.addView(lessonTitle)

    // ── Diagram slot ─────────────────────────────────────────────
    val diagramUrl = state.data.stringOrNull("diagram_url")
    if (!diagramUrl.isNullOrBlank()) {
        val diagramCard = TextView(this).apply {
            text = "[ Diagram ]"
            gravity = Gravity.CENTER
            setTextColor(textSecondary)
            height = 140.dp
            background = GradientDrawable().apply {
                cornerRadius = 16f.dp
                setColor(surface)
            }
            // Actual image loading (Coil/Glide) intentionally left to
            // whatever image pipeline the rest of the app already uses
            // — didn't want to guess a new dependency into this file.
        }
        column.addView(diagramCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 140.dp
        ).apply { bottomMargin = 16.dp })
    }

    // ── Lesson explanation ──────────────────────────────────────
    val explanation = state.data.stringOrNull("explanation")
    if (!explanation.isNullOrBlank()) {
        val explanationText = TextView(this).apply {
            text = explanation
            textSize = 15f
            setLineSpacing(6f.dp, 1f)
            setTextColor(textPrimary)
        }
        column.addView(explanationText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 16.dp })
    }

    // ── Weak areas (progress.weak_areas) ────────────────────────
    val weakAreas = state.data["progress"]?.let { p ->
        (p as? JsonObject)?.get("weak_areas")?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }
    }
    if (!weakAreas.isNullOrEmpty()) {
        val weakRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        weakAreas.forEach { area ->
            weakRow.addView(TextView(this).apply {
                text = "\u26A0 $area"
                textSize = 11f
                setTextColor(Color.parseColor("#D97706"))
                setPadding(10.dp, 4.dp, 10.dp, 4.dp)
                background = GradientDrawable().apply {
                    cornerRadius = 20f.dp
                    setColor(Color.parseColor("#3D2E0F"))
                }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 8.dp })
        }
        column.addView(weakRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 16.dp })
    }

    // ── Divider ──────────────────────────────────────────────────
    column.addView(View(this).apply {
        setBackgroundColor(if (isDark) Color.parseColor("#1A2A3F") else Color.parseColor("#DBEAFE"))
    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
        topMargin = 4.dp; bottomMargin = 16.dp
    })

    // ── Gideon message bubble ───────────────────────────────────
    val gideonSays = state.data.stringOrNull("message")
    if (!gideonSays.isNullOrBlank()) {
        val label = TextView(this).apply {
            text = "Gideon"
            textSize = 12f
            setTextColor(accent)
        }
        val bubble = TextView(this).apply {
            text = gideonSays
            textSize = 15f
            setTextColor(textPrimary)
            setPadding(16.dp, 12.dp, 16.dp, 12.dp)
            background = GradientDrawable().apply {
                cornerRadius = 16f.dp
                setColor(surface)
            }
        }
        column.addView(label, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 6.dp })
        column.addView(bubble, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 20.dp })
    }

    // ── Action grid: Explain / Practice / Quiz / Ask Gideon ─────
    val actionsAvailable = state.data["actions"]?.jsonArray
        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
        ?: listOf("explain", "practice", "quiz", "ask")

    // Labels now come from the shared WorkspaceAction registry so
    // Teaching and every future workspace agree on the same wire
    // strings instead of each inventing its own.
    teachingActionButtons = mutableListOf()
    val actionGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    actionsAvailable.chunked(2).forEach { rowActions ->
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
        }
        rowActions.forEach { action ->
            val resolved = WorkspaceAction.fromWire(action)
            val btn = Button(this).apply {
                text = resolved?.labelWithIcon ?: action.replaceFirstChar { it.uppercase() }
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = 14f.dp
                    setColor(accent)
                }
                setOnClickListener { onAction(action) }
            }
            teachingActionButtons.add(btn)
            row.addView(btn, LinearLayout.LayoutParams(
                0, 48.dp, 1f
            ).apply { marginEnd = if (rowActions.indexOf(action) == 0) 8.dp else 0; marginStart = if (rowActions.indexOf(action) == 1) 8.dp else 0 })
        }
        actionGrid.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 8.dp })
    }
    column.addView(actionGrid)

    // ── Offline banner slot — hidden by default, toggled by
    // setTeachingWorkspaceOffline() below, not rebuilt on every
    // connectivity flap. ─────────────────────────────────────────
    val banner = TextView(this).apply {
        text = "Offline — showing your last lesson. Actions are paused."
        textSize = 12f
        setTextColor(Color.WHITE)
        setPadding(14.dp, 10.dp, 14.dp, 10.dp)
        background = GradientDrawable().apply {
            cornerRadius = 12f.dp
            setColor(Color.parseColor("#B45309"))
        }
        visibility = View.GONE
    }
    column.addView(banner, 1, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = 12.dp })
    teachingOfflineBanner = banner
    if (workspaceManager.isOffline) setTeachingWorkspaceOffline(true)

    root.addView(column, ConstraintLayout.LayoutParams(
        ConstraintLayout.LayoutParams.MATCH_PARENT, ConstraintLayout.LayoutParams.MATCH_PARENT
    ))

    binding.mainContent.addView(root, ConstraintLayout.LayoutParams(
        ConstraintLayout.LayoutParams.MATCH_PARENT, ConstraintLayout.LayoutParams.MATCH_PARENT
    ))
    teachingWorkspaceRoot = root

    // Enter from below rather than a hard cut — matches the settle-in
    // language already established by the notification capsule.
    root.translationY = 60f.dp
    root.alpha = 0f
    root.animate().translationY(0f).alpha(1f).setDuration(280).start()
}

/** Called from onWorkspaceUpdated() — re-renders in place rather than rebuilding. */
internal fun MainActivity.updateTeachingWorkspace(state: WorkspaceState) {
    val cb = teachingActionCallback ?: return
    showTeachingWorkspace(state, cb)
}

/**
 * Called from MainActivity's WorkspaceRenderer.onConnectivityChanged()
 * whenever the Teaching workspace is the active one. Content stays on
 * screen exactly as it last was — read-only, not blank, not rebuilt.
 */
internal fun MainActivity.setTeachingWorkspaceOffline(offline: Boolean) {
    teachingOfflineBanner?.visibility = if (offline) View.VISIBLE else View.GONE
    teachingActionButtons.forEach { btn ->
        btn.isEnabled = !offline
        btn.alpha = if (offline) 0.4f else 1f
    }
}

internal fun MainActivity.hideTeachingWorkspace() {
    teachingWorkspaceRoot?.let { root ->
        root.animate().alpha(0f).translationY(40f.dp).setDuration(200)
            .withEndAction { binding.mainContent.removeView(root) }
            .start()
    }
    teachingWorkspaceRoot = null
    teachingActionCallback = null
}

private fun JsonObject.stringOrNull(key: String): String? =
    this[key]?.jsonPrimitive?.contentOrNull
