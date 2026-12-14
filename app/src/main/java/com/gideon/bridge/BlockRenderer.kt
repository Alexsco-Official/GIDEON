package com.gideon.bridge

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

// ================================================================
// BLOCK RENDERER — turns a List<Block> into views, in order.
// ----------------------------------------------------------------
// Any workspace using the block system (§7a) calls this instead of
// hand-building layout per field, the way Teaching/Coding had to.
// Returns the action buttons it created so the caller can wire them
// into offline-disable, same pattern as Teaching/Coding.
// ================================================================

data class BlockTheme(
    val textPrimary: Int,
    val textSecondary: Int,
    val surface: Int,
    val accent: Int
)

fun MainActivity.renderBlocks(
    container: LinearLayout,
    blocks: List<Block>,
    theme: BlockTheme,
    onAction: (String) -> Unit
): List<Button> {
    container.removeAllViews()
    val actionButtons = mutableListOf<Button>()

    blocks.forEach { block ->
        when (block) {
            is Block.Text -> {
                container.addView(TextView(this).apply {
                    text = block.content
                    setTextColor(theme.textPrimary)
                    when (block.style) {
                        "heading" -> { textSize = 18f; setPadding(0, 12.dp, 0, 8.dp) }
                        "caption" -> { textSize = 12f; setTextColor(theme.textSecondary); setPadding(0, 2.dp, 0, 8.dp) }
                        else -> { textSize = 15f; setLineSpacing(6f.dp, 1f); setPadding(0, 0, 0, 12.dp) }
                    }
                })
            }

            is Block.SourceList -> {
                block.label?.let {
                    container.addView(TextView(this).apply {
                        text = it; textSize = 13f; setTextColor(theme.textSecondary)
                        setPadding(0, 8.dp, 0, 6.dp)
                    })
                }
                // Real citation-card treatment: favicon-style initial
                // badge, title + domain stacked, status as a colored
                // pill — this is what a reading/research tool's source
                // list actually looks like, not a checklist.
                block.items.forEach { source ->
                    val (statusLabel, statusColor) = when (source.status) {
                        "read" -> "Read" to Color.parseColor("#16A34A")
                        "error" -> "Error" to Color.parseColor("#DC2626")
                        else -> "Pending" to Color.parseColor("#D97706")
                    }
                    val domain = source.url?.let {
                        Regex("https?://(www\\.)?([^/]+)").find(it)?.groupValues?.get(2)
                    } ?: ""

                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(10.dp, 10.dp, 10.dp, 10.dp)
                        background = GradientDrawable().apply { cornerRadius = 12f.dp; setColor(theme.surface) }
                        if (!source.url.isNullOrBlank()) setOnClickListener { onAction("open_source:${source.url}") }
                    }
                    val badge = TextView(this).apply {
                        text = (source.title.firstOrNull() ?: '?').uppercase()
                        textSize = 14f
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(theme.accent) }
                    }
                    val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    textCol.addView(TextView(this).apply {
                        text = source.title; textSize = 14f; setTextColor(theme.textPrimary)
                    })
                    if (domain.isNotEmpty()) {
                        textCol.addView(TextView(this).apply {
                            text = domain; textSize = 11f; setTextColor(theme.textSecondary)
                        })
                    }
                    val pill = TextView(this).apply {
                        text = statusLabel
                        textSize = 10f
                        setTextColor(Color.WHITE)
                        setPadding(8.dp, 3.dp, 8.dp, 3.dp)
                        background = GradientDrawable().apply { cornerRadius = 20f.dp; setColor(statusColor) }
                    }
                    card.addView(badge, LinearLayout.LayoutParams(28.dp, 28.dp).apply { marginEnd = 10.dp })
                    card.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    card.addView(pill)
                    container.addView(card, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = 8.dp })
                }
            }

            is Block.ListBlock -> {
                block.label?.let {
                    container.addView(TextView(this).apply {
                        text = it; textSize = 13f; setTextColor(theme.textSecondary)
                        setPadding(0, 8.dp, 0, 6.dp)
                    })
                }
                block.items.forEach { item ->
                    container.addView(TextView(this).apply {
                        text = "\u2022 $item"
                        setTextColor(theme.textPrimary)
                        textSize = 14f
                        setPadding(4.dp, 3.dp, 0, 3.dp)
                    })
                }
            }

            is Block.Schedule -> {
                block.label?.let {
                    container.addView(TextView(this).apply {
                        text = it; textSize = 13f; setTextColor(theme.textSecondary)
                        setPadding(0, 8.dp, 0, 6.dp)
                    })
                }
                // Day header as a pill, each entry as a card with a
                // colored left accent bar — the visual language an
                // actual calendar/planner app uses, not a bare list.
                block.items.forEach { item ->
                    container.addView(TextView(this).apply {
                        text = item.day.uppercase()
                        textSize = 11f
                        setTextColor(theme.accent)
                        setPadding(2.dp, 12.dp, 0, 6.dp)
                        letterSpacing = 0.08f
                    })
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        background = GradientDrawable().apply { cornerRadius = 10f.dp; setColor(theme.surface) }
                    }
                    val accentBar = View(this).apply {
                        background = GradientDrawable().apply { cornerRadius = 3f.dp; setColor(theme.accent) }
                    }
                    val labelCol = TextView(this).apply {
                        text = item.label
                        textSize = 15f
                        setTextColor(theme.textPrimary)
                        setPadding(12.dp, 12.dp, 8.dp, 12.dp)
                    }
                    row.addView(accentBar, LinearLayout.LayoutParams(4.dp, LinearLayout.LayoutParams.MATCH_PARENT))
                    row.addView(labelCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    if (!item.time.isNullOrBlank()) {
                        row.addView(TextView(this).apply {
                            text = item.time
                            textSize = 13f
                            setTextColor(theme.textSecondary)
                            setPadding(0, 0, 12.dp, 0)
                        })
                    }
                    container.addView(row, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = 6.dp })
                }
            }

            is Block.Progress -> {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(TextView(this).apply {
                    text = block.label ?: "Progress"
                    textSize = 13f
                    setTextColor(theme.textSecondary)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(TextView(this).apply {
                    text = "${block.percent}%"
                    textSize = 13f
                    setTextColor(theme.accent)
                })
                container.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 4.dp; bottomMargin = 4.dp })
                container.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100; progress = block.percent
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 10.dp })
            }

            is Block.Variables -> {
                block.label?.let {
                    container.addView(TextView(this).apply {
                        text = it; textSize = 13f; setTextColor(theme.textSecondary)
                        setPadding(0, 8.dp, 0, 6.dp)
                    })
                }
                // Real key:value rows, monospace values, right-aligned —
                // reads as data/measurements, not prose.
                block.items.forEach { v ->
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, 3.dp, 0, 3.dp)
                    }
                    row.addView(TextView(this).apply {
                        text = v.name; textSize = 14f; setTextColor(theme.textSecondary)
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(TextView(this).apply {
                        text = v.value; textSize = 14f; setTextColor(theme.textPrimary)
                        typeface = Typeface.MONOSPACE
                    })
                    container.addView(row)
                }
            }

            is Block.Graph -> {
                // No real charting library wired up — honest placeholder,
                // not a fake chart image. A real graph implementation is
                // a separate, later decision (which library, what data
                // shape) rather than something to fake here.
                container.addView(TextView(this).apply {
                    text = "\uD83D\uDCC8 " + (block.label ?: "Graph")
                    gravity = Gravity.CENTER
                    setTextColor(theme.textSecondary)
                    textSize = 13f
                    height = 140.dp
                    background = GradientDrawable().apply { cornerRadius = 12f.dp; setColor(theme.surface) }
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 140.dp
                ).apply { bottomMargin = 12.dp })
            }

            is Block.FileList -> {
                block.label?.let {
                    container.addView(TextView(this).apply {
                        text = it; textSize = 13f; setTextColor(theme.textSecondary)
                        setPadding(0, 8.dp, 0, 6.dp)
                    })
                }
                block.items.forEach { fi ->
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(4.dp, 6.dp, 4.dp, 6.dp)
                        setOnClickListener { onAction(if (fi.type == "folder") "open_folder:${fi.name}" else "open_file:${fi.name}") }
                    }
                    row.addView(TextView(this).apply {
                        text = if (fi.type == "folder") "\uD83D\uDCC1" else fileGlyph(fi.name)
                        textSize = 16f
                    }, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = 10.dp })
                    row.addView(TextView(this).apply {
                        text = fi.name; textSize = 14f; setTextColor(theme.textPrimary)
                    })
                    container.addView(row)
                }
            }

            Block.Divider -> {
                container.addView(View(this).apply {
                    setBackgroundColor(theme.surface)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
                    topMargin = 12.dp; bottomMargin = 12.dp
                })
            }

            is Block.ActionRow -> {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                block.actions.chunked(2).forEach { pair ->
                    val subRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; weightSum = 2f }
                    pair.forEach { action ->
                        val resolved = WorkspaceAction.fromWire(action)
                        val btn = Button(this).apply {
                            text = resolved?.labelWithIcon ?: action.replaceFirstChar { it.uppercase() }
                            isAllCaps = false
                            setTextColor(Color.WHITE)
                            background = GradientDrawable().apply { cornerRadius = 14f.dp; setColor(theme.accent) }
                            setOnClickListener {
                                if (resolved?.destructive == true) {
                                    // A single tap should never be enough
                                    // to trigger something irreversible —
                                    // File's Delete is the first real case.
                                    android.app.AlertDialog.Builder(this@renderBlocks)
                                        .setTitle("${resolved.label}?")
                                        .setMessage("This can't be undone.")
                                        .setPositiveButton(resolved.label) { _, _ -> onAction(action) }
                                        .setNegativeButton("Cancel", null)
                                        .show()
                                } else {
                                    onAction(action)
                                }
                            }
                        }
                        actionButtons.add(btn)
                        subRow.addView(btn, LinearLayout.LayoutParams(0, 48.dp, 1f).apply {
                            marginEnd = if (pair.indexOf(action) == 0 && pair.size > 1) 8.dp else 0
                        })
                    }
                    container.addView(subRow, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 8.dp })
                }
            }

            is Block.Unknown -> { /* forward-compat: silently skipped, never crash */ }
        }
    }
    return actionButtons
}
