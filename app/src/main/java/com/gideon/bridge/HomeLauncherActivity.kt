package com.gideon.bridge

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// ================================================================
// Phase Twelve, real increment one — "apps become capabilities."
// ----------------------------------------------------------------
// This is a genuinely separate project from the rest of GideonBridge:
// a real, installable home-screen launcher (has the actual HOME
// intent-filter — Android will offer it as a Home app choice once
// installed). Deliberately NOT attempting the full "capability
// reframing" from the roadmap yet — this first pass proves the real
// pipeline (become default launcher, list real installed apps, launch
// them) with plain honest app names, styled consistent with the rest
// of Gideon (GideonLivingBackground behind everything, GideonCoreView
// as the way into Gideon itself). Reframing the app list as
// "capabilities" grouped by what they're for is a second pass once
// this foundation is confirmed working on-device.
//
// QUERY_ALL_PACKAGES is already declared in the manifest (used
// elsewhere), so real app enumeration works without a new permission.
// ================================================================
class HomeLauncherActivity : AppCompatActivity() {

    // Queried once at launch, filtered in-memory on search — avoids
    // re-hitting PackageManager on every keystroke.
    private var allApps: List<ResolveInfo> = emptyList()
    private lateinit var appListContainer: LinearLayout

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

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(0, 56.dp, 0, 0)
        }

        // Tap the Core to open Gideon itself — the actual assistant,
        // not just an app icon in the list below it.
        val coreView = GideonCoreView(this).apply {
            state = CoreState.DORMANT
            layoutParams = LinearLayout.LayoutParams(96.dp, 96.dp).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = 8.dp
            }
            setOnClickListener {
                startActivity(Intent(this@HomeLauncherActivity, MainActivity::class.java))
            }
        }
        column.addView(coreView)

        val talkHint = TextView(this).apply {
            text = "Tap to talk to Gideon"
            textSize = 12f
            setTextColor(Color.parseColor("#8CA6C4"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 24.dp }
        }
        column.addView(talkHint)

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = 16.dp; rightMargin = 16.dp; bottomMargin = 12.dp }
        }
        val searchBox = EditText(this).apply {
            hint = "Search apps..."
            setHintTextColor(Color.parseColor("#5A7089"))
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(16.dp, 12.dp, 16.dp, 12.dp)
            background = GradientDrawable().apply {
                cornerRadius = 22f.dpf
                setColor(Color.parseColor("#0C1A2E"))
                setStroke(1, Color.parseColor("#1E3A5F"))
            }
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    filterApps(s?.toString().orEmpty())
                }
            })
        }
        val settingsButton = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_manage)
            setColorFilter(Color.parseColor("#8CA6C4"))
            layoutParams = LinearLayout.LayoutParams(40.dp, 40.dp).apply { marginStart = 8.dp }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                startActivity(Intent(this@HomeLauncherActivity, LauncherSettingsActivity::class.java))
            }
        }
        searchRow.addView(searchBox)
        searchRow.addView(settingsButton)
        column.addView(searchRow)

        val appScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val appList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 0, 16.dp, 24.dp)
        }
        appScroll.addView(appList)
        column.addView(appScroll)
        root.addView(column)
        setContentView(root)

        appListContainer = appList
        refreshAndRender()
    }

    // Settings can change in LauncherSettingsActivity (a separate
    // Activity) — this Activity isn't recreated when you come back via
    // the back button, so state has to be re-read and re-rendered here
    // rather than only once in onCreate.
    override fun onResume() {
        super.onResume()
        if (::appListContainer.isInitialized) refreshAndRender()
    }

    private fun refreshAndRender() {
        allApps = queryRealInstalledApps()
        if (LauncherPrefs.getViewMode(this) == LauncherPrefs.VIEW_GROUPED) {
            renderGroupedAppList(allApps)
        } else {
            renderFlatAppList(allApps)
        }
    }

    // Real installed apps only — queries the actual PackageManager
    // once, nothing fabricated. Sorted alphabetically for basic
    // usability. Called once at launch; search filters this in-memory
    // list rather than re-querying.
    private fun queryRealInstalledApps(): List<ResolveInfo> {
        val pm = packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val hidden = LauncherPrefs.getHiddenApps(this)
        return try {
            pm.queryIntentActivities(launcherIntent, 0)
                .filter { it.activityInfo.packageName != packageName } // don't list this launcher itself
                .filter { it.activityInfo.packageName !in hidden }
                .distinctBy { it.activityInfo.packageName }
                .sortedBy { it.loadLabel(pm).toString().lowercase() }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    // "Apps become capabilities": real per-app category from Android's
    // own ApplicationInfo.category (API 26+, matches this app's own
    // minSdk). Honest limit worth knowing — this is entirely dependent
    // on what each app itself declared. Google's own apps almost
    // always set it; plenty of third-party/sideloaded apps don't,
    // which is exactly why "Other" exists as a real bucket rather than
    // forcing a guess. Not name-matching or inventing categories —
    // just reading what's actually there and being honest when it
    // isn't. Grouping identity (key), order, display label, and
    // visibility all come from LauncherPrefs now — real persisted
    // settings, not hardcoded.
    private fun renderGroupedAppList(apps: List<ResolveInfo>) {
        val container = appListContainer
        container.removeAllViews()
        val pm = packageManager

        if (apps.isEmpty()) {
            renderEmptyState(container, "No apps found — this shouldn't happen. Check QUERY_ALL_PACKAGES is still in the manifest.")
            return
        }

        val groupConfig = LauncherPrefs.getGroupConfig(this)
        val grouped = apps.groupBy { LauncherPrefs.categoryKeyFor(it.activityInfo.applicationInfo.category) }

        for (group in groupConfig) {
            if (!group.visible) continue
            val groupApps = grouped[group.key].orEmpty().sortedBy { it.loadLabel(pm).toString().lowercase() }
            if (groupApps.isEmpty()) continue

            val header = TextView(this).apply {
                text = group.label.uppercase()
                textSize = 11f
                setTextColor(Color.parseColor("#5A7089"))
                letterSpacing = 0.1f
                setTypeface(null, Typeface.BOLD)
                setPadding(4.dp, 18.dp, 4.dp, 6.dp)
            }
            container.addView(header)
            addAppsToContainer(container, groupApps)
        }
    }
    private fun filterApps(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            renderGroupedAppList(allApps)
            return
        }
        val filtered = allApps.filter {
            it.loadLabel(packageManager).toString().contains(trimmed, ignoreCase = true)
        }
        renderFlatAppList(filtered, noMatchMessage = true)
    }

    private fun renderFlatAppList(apps: List<ResolveInfo>, noMatchMessage: Boolean = false) {
        val container = appListContainer
        container.removeAllViews()

        if (apps.isEmpty()) {
            renderEmptyState(
                container,
                if (noMatchMessage) "No apps match that search."
                else "No apps found — this shouldn't happen. Check QUERY_ALL_PACKAGES is still in the manifest."
            )
            return
        }

        addAppsToContainer(container, apps)
    }

    // Respects the real persisted layout mode — list rows or a grid.
    // Grid chunks apps into rows of 4, each cell icon-over-label,
    // reusing the exact same long-press-to-hide behavior as list rows
    // so hiding isn't a list-only feature.
    private fun addAppsToContainer(container: LinearLayout, apps: List<ResolveInfo>) {
        if (LauncherPrefs.getLayoutMode(this) == LauncherPrefs.LAYOUT_GRID) {
            val columns = 4
            apps.chunked(columns).forEach { rowApps ->
                val gridRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 8.dp }
                }
                for (resolveInfo in rowApps) {
                    gridRow.addView(buildAppGridCell(resolveInfo))
                }
                // pad the last row so cells stay left-aligned instead of stretching
                repeat(columns - rowApps.size) {
                    gridRow.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                    })
                }
                container.addView(gridRow)
            }
        } else {
            for (resolveInfo in apps) {
                container.addView(buildAppRow(resolveInfo))
            }
        }
    }

    private fun renderEmptyState(container: LinearLayout, message: String) {
        val empty = TextView(this).apply {
            text = message
            setTextColor(Color.parseColor("#8494A8"))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 32.dp, 0, 0)
        }
        container.addView(empty)
    }

    private fun buildAppRow(resolveInfo: ResolveInfo): LinearLayout {
        val pm = packageManager
        val label = try { resolveInfo.loadLabel(pm).toString() } catch (e: Exception) { resolveInfo.activityInfo.packageName }
        val icon: Drawable? = try { resolveInfo.loadIcon(pm) } catch (e: Exception) { null }
        val pkgName = resolveInfo.activityInfo.packageName

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 56.dp
            ).apply { topMargin = 6.dp }
            background = GradientDrawable().apply {
                cornerRadius = 14f.dpf
                setColor(Color.parseColor("#0C1A2E"))
            }
            setPadding(12.dp, 0, 12.dp, 0)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                try {
                    val launch = pm.getLaunchIntentForPackage(pkgName)
                    if (launch != null) startActivity(launch)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            setOnLongClickListener { confirmHideApp(label, pkgName); true }
        }

        val iconView = ImageView(this).apply {
            if (icon != null) setImageDrawable(icon)
            layoutParams = LinearLayout.LayoutParams(32.dp, 32.dp).apply { marginEnd = 16.dp }
        }
        val labelView = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(null, Typeface.NORMAL)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }

        row.addView(iconView)
        row.addView(labelView)
        return row
    }

    private fun buildAppGridCell(resolveInfo: ResolveInfo): LinearLayout {
        val pm = packageManager
        val label = try { resolveInfo.loadLabel(pm).toString() } catch (e: Exception) { resolveInfo.activityInfo.packageName }
        val icon: Drawable? = try { resolveInfo.loadIcon(pm) } catch (e: Exception) { null }
        val pkgName = resolveInfo.activityInfo.packageName

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(4.dp, 8.dp, 4.dp, 8.dp)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                try {
                    val launch = pm.getLaunchIntentForPackage(pkgName)
                    if (launch != null) startActivity(launch)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            setOnLongClickListener { confirmHideApp(label, pkgName); true }

            addView(ImageView(this@HomeLauncherActivity).apply {
                if (icon != null) setImageDrawable(icon)
                layoutParams = LinearLayout.LayoutParams(48.dp, 48.dp)
            })
            addView(TextView(this@HomeLauncherActivity).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 11f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 4.dp }
            })
        }
    }

    // Same confirm-then-hide flow regardless of list or grid — hiding
    // is a real, persisted LauncherPrefs write, and the list re-renders
    // immediately so the hidden app disappears without needing a
    // manual refresh.
    private fun confirmHideApp(label: String, packageName: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle("Hide $label?")
            .setMessage("You can unhide it later from Launcher Settings.")
            .setPositiveButton("Hide") { _, _ ->
                LauncherPrefs.setHidden(this, packageName, true)
                refreshAndRender()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // Standard launcher behavior: back button shouldn't leave the
    // home screen. Android generally handles this correctly for a
    // real HOME activity on its own, but being explicit here avoids
    // relying on that default silently.
    override fun onBackPressed() {
        // intentionally does nothing
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density + 0.5f).toInt()

    private val Float.dpf: Float
        get() = this * resources.displayMetrics.density
}
