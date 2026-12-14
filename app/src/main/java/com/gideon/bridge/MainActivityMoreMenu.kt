package com.gideon.bridge

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

// ================================================================
// The "More" menu — replaces the old side drawer's navigation items
// now that there's no drawer. Settings got pulled out into its own
// standalone floating button (per explicit request); these four are
// what's left: New Chat, Commands, About, and Memory (history, which
// used to live as a separate icon in voiceControls, not the drawer —
// folded in here too since it's the same category of "go to a
// different screen" action).
// ================================================================

internal fun MainActivity.showMoreMenu() {
    val items = listOf(
        Triple("New Chat", "Start a fresh conversation") { openNewRoom() },
        Triple("Commands", "See what Gideon can do") {
            startActivity(Intent(this, CommandsActivity::class.java))
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right)
        },
        Triple("Memory", "Browse past conversations") {
            startActivity(Intent(this, ChatHistoryActivity::class.java))
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right)
        },
        Triple("About Gideon", "Version and info") {
            startActivity(Intent(this, AboutActivity::class.java))
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right)
        }
    )

    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(8.dp, 12.dp, 8.dp, 4.dp)
    }

    val dialog = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setView(column)
        .create()
    dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
        cornerRadius = 18f.dp
        setColor(Color.parseColor("#0D1B2E"))
        setStroke(1, Color.parseColor("#1E3A5F"))
    })

    for ((title, subtitle, action) in items) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 12.dp, 16.dp, 12.dp)
            isClickable = true
            isFocusable = true
            val outValue = android.util.TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
            background = try {
                androidx.core.content.ContextCompat.getDrawable(this@showMoreMenu, outValue.resourceId)
            } catch (e: Exception) { null }
            setOnClickListener {
                dialog.dismiss()
                action()
            }
        }
        row.addView(TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 15f
        })
        row.addView(TextView(this).apply {
            text = subtitle
            setTextColor(Color.parseColor("#5A7089"))
            textSize = 12f
        })
        column.addView(row)
    }

    dialog.show()
}
