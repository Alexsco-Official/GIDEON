package com.gideon.bridge

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout

// ================================================================
// PERMISSION CARD — per-action consent, GIDEON_EVENT_SCHEMA.md §6
// ----------------------------------------------------------------
// NOT the same thing as PermissionActivity.kt, which is a one-time,
// full-screen flow requesting bulk Android OS permissions at first
// launch. This is different: a compact, non-blocking card that pops
// up mid-conversation whenever the backend wants to do something
// specific — "open WhatsApp", "delete this file" — using the
// permission LEVELS from the schema as risk categories, independent
// of which Android OS permissions are already granted. Having mic
// access granted at the OS level doesn't mean Gideon should be free
// to act without asking each time; this card is that per-action ask.
//
// Rendered as a bottom-anchored card over whatever's currently on
// screen (chat or an open workspace) — never full-screen, since a
// permission ask shouldn't hide the context the person needs to
// make the decision.
// ================================================================

private var permissionCardRoot: LinearLayout? = null

internal fun MainActivity.showPermissionCard(
    payload: PermissionRequiredPayload,
    onDecision: (PermissionDecision) -> Unit
) {
    hidePermissionCard()

    val isDark = isDarkTheme
    val cardBg = if (isDark) Color.parseColor("#0D1B2E") else Color.parseColor("#FFFFFF")
    val textPrimary = if (isDark) Color.parseColor("#E6EEF8") else Color.parseColor("#0C1A2E")
    val textSecondary = if (isDark) Color.parseColor("#8494A8") else Color.parseColor("#475569")

    // Three risk tiers mapped from the schema's eight permission
    // levels — not a 1:1 color per level, since what matters to the
    // person deciding is roughly "routine / elevated / high-risk",
    // not which of eight technical categories it falls into.
    val (accent, icon) = when (payload.level) {
        PermissionLevel.destructive, PermissionLevel.financial, PermissionLevel.account_access ->
            Color.parseColor("#DC2626") to "\u26A0\uFE0F"
        PermissionLevel.execute, PermissionLevel.device_control ->
            Color.parseColor("#D97706") to "\u2699\uFE0F"
        else -> Color.parseColor("#2563EB") to "\uD83D\uDD11"
    }

    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(20.dp, 18.dp, 20.dp, 18.dp)
        background = GradientDrawable().apply {
            cornerRadius = 18f.dp
            setColor(cardBg)
            setStroke(2, accent)
        }
        elevation = 12f.dp
    }

    val headerRow = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    headerRow.addView(TextView(this).apply {
        text = icon; textSize = 20f
    }, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { marginEnd = 10.dp })
    headerRow.addView(TextView(this).apply {
        text = payload.action
        textSize = 16f
        setTextColor(textPrimary)
        setTypeface(null, android.graphics.Typeface.BOLD)
    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    card.addView(headerRow)

    card.addView(TextView(this).apply {
        text = payload.reason
        textSize = 13f
        setTextColor(textSecondary)
        setPadding(0, 6.dp, 0, 16.dp)
    })

    val buttonRow = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
    }

    fun decisionButton(label: String, filled: Boolean, decision: PermissionDecision): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 13f
            setTextColor(if (filled) Color.WHITE else textPrimary)
            background = GradientDrawable().apply {
                cornerRadius = 12f.dp
                if (filled) setColor(accent) else { setColor(Color.TRANSPARENT); setStroke(2, textSecondary) }
            }
            setOnClickListener {
                onDecision(decision)
                hidePermissionCard()
            }
        }

    // Deny is visually the safe/default-looking option, never the
    // filled/accented one — a permission ask should never nudge
    // toward granting through button styling alone.
    buttonRow.addView(decisionButton("Deny", false, PermissionDecision.deny),
        LinearLayout.LayoutParams(0, 44.dp, 1f).apply { marginEnd = 6.dp })
    buttonRow.addView(decisionButton("Allow Once", true, PermissionDecision.allow_once),
        LinearLayout.LayoutParams(0, 44.dp, 1f).apply { marginStart = 3.dp; marginEnd = 3.dp })
    buttonRow.addView(decisionButton("Always Allow", true, PermissionDecision.always_allow),
        LinearLayout.LayoutParams(0, 44.dp, 1f).apply { marginStart = 6.dp })
    card.addView(buttonRow)

    binding.mainContent.addView(card, ConstraintLayout.LayoutParams(
        ConstraintLayout.LayoutParams.MATCH_PARENT, ConstraintLayout.LayoutParams.WRAP_CONTENT
    ).apply {
        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
        startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
        setMargins(16.dp, 0, 16.dp, 24.dp)
    })
    permissionCardRoot = card

    card.translationY = 60f.dp
    card.alpha = 0f
    card.animate().translationY(0f).alpha(1f).setDuration(220).start()
}

internal fun MainActivity.hidePermissionCard() {
    permissionCardRoot?.let { card ->
        card.animate().alpha(0f).translationY(40f.dp).setDuration(150)
            .withEndAction { binding.mainContent.removeView(card) }
            .start()
    }
    permissionCardRoot = null
}
