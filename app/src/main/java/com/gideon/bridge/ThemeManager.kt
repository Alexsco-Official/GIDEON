package com.gideon.bridge

import android.content.Context
import android.content.SharedPreferences

class ThemeManager(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        "gideon_theme",
        Context.MODE_PRIVATE
    )

    companion object {
        const val THEME_DARK = "dark"
        const val THEME_LIGHT = "light"
        const val KEY_THEME = "current_theme"
    }

    fun getCurrentTheme(): String {
        return prefs.getString(KEY_THEME, THEME_DARK) ?: THEME_DARK
    }

    fun setTheme(theme: String) {
        prefs.edit().putString(KEY_THEME, theme).apply()
    }

    fun isDark(): Boolean {
        return getCurrentTheme() == THEME_DARK
    }

    fun toggle(): String {
        val newTheme = if (isDark()) THEME_LIGHT else THEME_DARK
        setTheme(newTheme)
        return newTheme
    }
}