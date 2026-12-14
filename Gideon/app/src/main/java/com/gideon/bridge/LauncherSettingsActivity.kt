package com.gideon.bridge

import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// ================================================================
// Launcher settings — reorder/rename/hide capability groups, manage
// hidden apps, toggle grouped-vs-flat and list-vs-grid. Every control
// here reads from and writes to LauncherPrefs (real SharedPreferences
// persistence), so changes survive relaunch — no setting here is
// cosmetic-only or forgotten on next launch.
// ================================================================
class LauncherSettingsActivity : AppCompatActivity() {

    private lateinit var groupsContainer: LinearLayout
    private var groups: MutableList<LauncherPrefs.GroupConfig> = mutableListOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this)
        val livingBg = GideonLivingBackground(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
            state = CoreState.DORMANT
        }
        root.addView(livingBg)

        val scroll = ScrollView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.dp, 48.dp, 20.dp, 40.dp)
        }
        scroll.addView(column)
        root.addView(scroll)
        setContentView(root)

        column.addView(sectionHeader("Launcher Settings", isTitle = true))

        // ── VIEW MODE ────────────────────────────────────────────
        column.addView(sectionHeader("Layout"))
        val viewModeRow = buildToggleRow(
            "Group by capability",
            "Off shows a flat alphabetical list instead",
            LauncherPrefs.getViewMode(this) == LauncherPrefs.VIEW_GROUPED
        ) { checked ->
            LauncherPrefs.setViewMode(this, if (checked) LauncherPrefs.VIEW_GROUPED else LauncherPrefs.VIEW_FLAT)
        }
        column.addView(viewModeRow)

        val layoutModeRow = buildToggleRow(
            "Grid view",
            "Off shows the list-row style instead",
            LauncherPrefs.getLayoutMode(this) == LauncherPrefs.LAYOUT_GRID
        ) { checked ->
            LauncherPrefs.setLayoutMode(this, if (checked) LauncherPrefs.LAYOUT_GRID else LauncherPrefs.LAYOUT_LIST)
        }
        column.addView(layoutModeRow)

        // ── CAPABILITY GROUPS ────────────────────────────────────
        column.addView(sectionHeader("Capability Groups"))
        column.addView(TextView(this).apply {
            text = "Reorder, rename, or hide entire groups. Renaming only changes the label — apps still land in the right group based on their real category."
            textSize = 12f
            setTextColor(Color.parseColor("#8CA6C4"))
            setPadding(4.dp, 0, 4.dp, 12.dp)
        })

        groups = LauncherPrefs.getGroupConfig(this).toMutableList()
        groupsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(groupsContainer)
        renderGroupRows()

        // ── HIDDEN APPS ──────────────────────────────────────────
        column.addView(sectionHeader("Hidden Apps"))
        column.addView(TextView(this).apply {
            text = "Uncheck to unhide. Apps hidden from the home screen still work — they're just not listed."
            textSize = 12f
            setTextColor(Color.parseColor("#8CA6C4"))
            setPadding(4.dp, 0, 4.dp, 12.dp)
        })
        val hiddenAppsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(hiddenAppsContainer)
        renderHiddenApps(hiddenAppsContainer)
    }

    // ── GROUP ROWS (reorder / rename / visibility) ──────────────
    private fun renderGroupRows() {
        groupsContainer.removeAllViews()
        groups.forEachIndexed { index, group ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(12.dp, 10.dp, 8.dp, 10.dp)
                background = GradientDrawable().apply {
                    cornerRadius = 12f.dpf
                    setColor(Color.parseColor("#0C1A2E"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 6.dp }
            }

            val label = TextView(this).apply {
                text = group.label + if (!group.visible) " (hidden)" else ""
                setTextColor(if (group.visible) Color.WHITE else Color.parseColor("#5A7089"))
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(label)

            row.addView(iconButton(android.R.drawable.ic_menu_edit) { promptRename(index) })
            row.addView(iconButton(
                if (group.visible) android.R.drawable.ic_menu_view else android.R.drawable.ic_menu_close_clear_cancel
            ) { toggleGroupVisibility(index) })
            if (index > 0) {
                row.addView(iconButton(android.R.drawable.arrow_up_float) { moveGroup(index, index - 1) })
            }
            if (index < groups.size - 1) {
                row.addView(iconButton(android.R.drawable.arrow_down_float) { moveGroup(index, index + 1) })
            }

            groupsContainer.addView(row)
        }
    }

    private fun iconButton(iconRes: Int, onClick: () -> Unit): ImageButton = ImageButton(this).apply {
        setImageResource(iconRes)
        setColorFilter(Color.parseColor("#8CA6C4"))
        background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        layoutParams = LinearLayout.LayoutParams(36.dp, 36.dp).apply { marginStart = 4.dp }
        setOnClickListener { onClick() }
    }

    private fun promptRename(index: Int) {
        val input = EditText(this).apply {
            setText(groups[index].label)
            setTextColor(Color.WHITE)
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle("Rename group")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val newLabel = input.text.toString().trim()
                if (newLabel.isNotEmpty()) {
                    groups[index] = groups[index].copy(label = newLabel)
                    LauncherPrefs.setGroupConfig(this, groups)
                    renderGroupRows()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toggleGroupVisibility(index: Int) {
        groups[index] = groups[index].copy(visible = !groups[index].visible)
        LauncherPrefs.setGroupConfig(this, groups)
        renderGroupRows()
    }

    private fun moveGroup(from: Int, to: Int) {
        val item = groups.removeAt(from)
        groups.add(to, item)
        LauncherPrefs.setGroupConfig(this, groups)
        renderGroupRows()
    }

    // ── HIDDEN APPS MANAGEMENT ───────────────────────────────────
    private fun renderHiddenApps(container: LinearLayout) {
        container.removeAllViews()
        val pm = packageManager
        val hidden = LauncherPrefs.getHiddenApps(this)

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val allApps: List<ResolveInfo> = try {
            pm.queryIntentActivities(launcherIntent, 0)
                .filter { it.activityInfo.packageName != packageName }
                .distinctBy { it.activityInfo.packageName }
                .sortedBy { it.loadLabel(pm).toString().lowercase() }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }

        if (hidden.isEmpty()) {
            container.addView(TextView(this).apply {
                text = "No apps are currently hidden. Long-press any app on the home screen to hide it."
                setTextColor(Color.parseColor("#5A7089"))
                textSize = 13f
                setPadding(4.dp, 8.dp, 4.dp, 8.dp)
            })
            return
        }

        for (resolveInfo in allApps) {
            val pkg = resolveInfo.activityInfo.packageName
            if (pkg !in hidden) continue

            val label = try { resolveInfo.loadLabel(pm).toString() } catch (e: Exception) { pkg }
            val icon: Drawable? = try { resolveInfo.loadIcon(pm) } catch (e: Exception) { null }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(12.dp, 8.dp, 12.dp, 8.dp)
                background = GradientDrawable().apply {
                    cornerRadius = 12f.dpf
                    setColor(Color.parseColor("#0C1A2E"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 6.dp }
            }

            val iconView = ImageView(this).apply {
                if (icon != null) setImageDrawable(icon)
                layoutParams = LinearLayout.LayoutParams(28.dp, 28.dp).apply { marginEnd = 12.dp }
            }
            val labelView = TextView(this).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val checkbox = CheckBox(this).apply {
                isChecked = true // checked = currently hidden; unchecking unhides
                setOnCheckedChangeListener { _, isChecked ->
                    if (!isChecked) {
                        LauncherPrefs.setHidden(this@LauncherSettingsActivity, pkg, false)
                        renderHiddenApps(container)
                    }
                }
            }

            row.addView(iconView)
            row.addView(labelView)
            row.addView(checkbox)
            container.addView(row)
        }
    }

    // ── SHARED UI HELPERS ────────────────────────────────────────
    private fun sectionHeader(text: String, isTitle: Boolean = false): TextView = TextView(this).apply {
        this.text = text
        setTextColor(if (isTitle) Color.WHITE else Color.parseColor("#2563EB"))
        textSize = if (isTitle) 20f else 13f
        setTypeface(null, Typeface.BOLD)
        letterSpacing = if (isTitle) 0f else 0.08f
        setPadding(4.dp, if (isTitle) 0 else 20.dp, 4.dp, 10.dp)
    }

    private fun buildToggleRow(
        title: String, subtitle: String, initialChecked: Boolean, onChange: (Boolean) -> Unit
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(12.dp, 12.dp, 12.dp, 12.dp)
        background = GradientDrawable().apply {
            cornerRadius = 12f.dpf
            setColor(Color.parseColor("#0C1A2E"))
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 8.dp }

        val textColumn = LinearLayout(this@LauncherSettingsActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textColumn.addView(TextView(this@LauncherSettingsActivity).apply {
            text = title; setTextColor(Color.WHITE); textSize = 14f
        })
        textColumn.addView(TextView(this@LauncherSettingsActivity).apply {
            text = subtitle; setTextColor(Color.parseColor("#5A7089")); textSize = 11f
        })
        addView(textColumn)

        addView(android.widget.Switch(this@LauncherSettingsActivity).apply {
            isChecked = initialChecked
            setOnCheckedChangeListener { _, checked -> onChange(checked) }
        })
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density + 0.5f).toInt()

    private val Float.dpf: Float
        get() = this * resources.displayMetrics.density
}
