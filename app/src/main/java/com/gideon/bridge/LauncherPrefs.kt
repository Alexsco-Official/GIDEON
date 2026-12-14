package com.gideon.bridge

import android.content.Context
import android.content.pm.ApplicationInfo
import org.json.JSONArray
import org.json.JSONObject

// ================================================================
// Launcher customization settings — persisted via SharedPreferences,
// the same pattern already used for real persistence elsewhere in
// this codebase (ChatRoomManager uses org.json for structured data
// too, so this stays consistent rather than introducing a new
// approach).
// ================================================================
object LauncherPrefs {
    private const val PREFS_NAME = "gideon_launcher_prefs"
    private const val KEY_HIDDEN_APPS = "hidden_apps"
    private const val KEY_VIEW_MODE = "view_mode"       // "grouped" | "flat"
    private const val KEY_LAYOUT_MODE = "layout_mode"   // "list" | "grid"
    private const val KEY_GROUP_CONFIG = "group_config"  // JSON array, order matters

    const val VIEW_GROUPED = "grouped"
    const val VIEW_FLAT = "flat"
    const val LAYOUT_LIST = "list"
    const val LAYOUT_GRID = "grid"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ── HIDDEN APPS ──────────────────────────────────────────────
    fun getHiddenApps(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_HIDDEN_APPS, emptySet()) ?: emptySet()

    fun setHidden(context: Context, packageName: String, hidden: Boolean) {
        val current = getHiddenApps(context).toMutableSet()
        if (hidden) current.add(packageName) else current.remove(packageName)
        prefs(context).edit().putStringSet(KEY_HIDDEN_APPS, current).apply()
    }

    // ── VIEW / LAYOUT MODE ───────────────────────────────────────
    fun getViewMode(context: Context): String =
        prefs(context).getString(KEY_VIEW_MODE, VIEW_GROUPED) ?: VIEW_GROUPED

    fun setViewMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_VIEW_MODE, mode).apply()
    }

    fun getLayoutMode(context: Context): String =
        prefs(context).getString(KEY_LAYOUT_MODE, LAYOUT_LIST) ?: LAYOUT_LIST

    fun setLayoutMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_LAYOUT_MODE, mode).apply()
    }

    // ── CAPABILITY GROUPS ────────────────────────────────────────
    // `key` is a stable internal identifier tied to the real
    // ApplicationInfo.category constant it maps from — never shown to
    // the user and never renamed. `label` is what actually displays
    // and can be freely renamed. Keeping these separate means renaming
    // "Productivity" to "Work Stuff" doesn't break which apps land in
    // that group.
    data class GroupConfig(val key: String, val label: String, val visible: Boolean = true)

    val defaultGroups = listOf(
        GroupConfig("PRODUCTIVITY", "Productivity"),
        GroupConfig("SOCIAL", "Social"),
        GroupConfig("NEWS", "News"),
        GroupConfig("MAPS", "Maps & Navigation"),
        GroupConfig("AUDIO", "Audio"),
        GroupConfig("VIDEO", "Video"),
        GroupConfig("IMAGE", "Photos"),
        GroupConfig("GAME", "Games"),
        GroupConfig("OTHER", "Other")
    )

    fun getGroupConfig(context: Context): List<GroupConfig> {
        val json = prefs(context).getString(KEY_GROUP_CONFIG, null) ?: return defaultGroups
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                GroupConfig(o.getString("key"), o.getString("label"), o.optBoolean("visible", true))
            }
        } catch (e: Exception) {
            e.printStackTrace()
            defaultGroups
        }
    }

    fun setGroupConfig(context: Context, groups: List<GroupConfig>) {
        val arr = JSONArray()
        for (g in groups) {
            val o = JSONObject()
            o.put("key", g.key)
            o.put("label", g.label)
            o.put("visible", g.visible)
            arr.put(o)
        }
        prefs(context).edit().putString(KEY_GROUP_CONFIG, arr.toString()).apply()
    }

    // Real Android category constant -> our stable internal key. Same
    // mapping HomeLauncherActivity used before this file existed,
    // just centralized here now that group identity needs to survive
    // renames independently of the display label.
    fun categoryKeyFor(category: Int): String = when (category) {
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "PRODUCTIVITY"
        ApplicationInfo.CATEGORY_SOCIAL -> "SOCIAL"
        ApplicationInfo.CATEGORY_NEWS -> "NEWS"
        ApplicationInfo.CATEGORY_MAPS -> "MAPS"
        ApplicationInfo.CATEGORY_AUDIO -> "AUDIO"
        ApplicationInfo.CATEGORY_VIDEO -> "VIDEO"
        ApplicationInfo.CATEGORY_IMAGE -> "IMAGE"
        ApplicationInfo.CATEGORY_GAME -> "GAME"
        else -> "OTHER"
    }
}
