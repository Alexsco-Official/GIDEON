package com.gideon.bridge

import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.Window

class UIController(
    private val context: Context,
    private val window: Window,
    private val themeManager: ThemeManager
) {

    var isDarkTheme = themeManager.isDark()

    // ─── DARK THEME COLORS ────────────────────────────────────────
    val darkBg = Color.parseColor("#060D18")
    val darkHeader = Color.parseColor("#0D1B2E")
    val darkInput = Color.parseColor("#0F172A")
    val darkDivider = Color.parseColor("#1E3A5F")
    val darkTextPrimary = Color.WHITE
    val darkTextSecondary = Color.parseColor("#94A3B8")
    val darkBubbleBg = Color.parseColor("#0F172A")

    // ─── LIGHT THEME COLORS ───────────────────────────────────────
    val lightBg = Color.parseColor("#F8FAFC")
    val lightHeader = Color.parseColor("#FFFFFF")
    val lightInput = Color.parseColor("#F1F5F9")
    val lightDivider = Color.parseColor("#E2E8F0")
    val lightTextPrimary = Color.parseColor("#1E293B")
    val lightTextSecondary = Color.parseColor("#94A3B8")
    val lightBubbleBg = Color.parseColor("#FFFFFF")

    // ─── SHARED ───────────────────────────────────────────────────
    val accentBlue = Color.parseColor("#2563EB")
    val errorRed = Color.parseColor("#EF4444")

    // ─── GETTERS ──────────────────────────────────────────────────
    fun getBg() = if (isDarkTheme) darkBg else lightBg
    fun getHeader() = if (isDarkTheme) darkHeader else lightHeader
    fun getInput() = if (isDarkTheme) darkInput else lightInput
    fun getDivider() = if (isDarkTheme) darkDivider else lightDivider
    fun getTextPrimary() = if (isDarkTheme) darkTextPrimary else lightTextPrimary
    fun getTextSecondary() = if (isDarkTheme) darkTextSecondary else lightTextSecondary
    fun getBubbleBg() = if (isDarkTheme) darkBubbleBg else lightBubbleBg

    // ─── TOGGLE THEME ─────────────────────────────────────────────
    fun toggleTheme(): Boolean {
        isDarkTheme = !isDarkTheme
        themeManager.setTheme(
            if (isDarkTheme) ThemeManager.THEME_DARK
            else ThemeManager.THEME_LIGHT
        )
        return isDarkTheme
    }

    // ─── ANIMATE THEME TRANSITION ─────────────────────────────────
    fun animateThemeTransition(
        rootView: View,
        onMidpoint: () -> Unit
    ) {
        val fadeOut = ObjectAnimator.ofFloat(rootView, "alpha", 1f, 0f)
        fadeOut.duration = 180
        val fadeIn = ObjectAnimator.ofFloat(rootView, "alpha", 0f, 1f)
        fadeIn.duration = 220

        fadeOut.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                onMidpoint()
                fadeIn.start()
            }
        })
        fadeOut.start()
    }

    // ─── APPLY STATUS BAR ─────────────────────────────────────────
    fun applyStatusBar(color: Int) {
        window.statusBarColor = color
        val decorView = window.decorView
        decorView.systemUiVisibility = if (isDarkTheme) {
            decorView.systemUiVisibility and
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        } else {
            decorView.systemUiVisibility or
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }

    // ─── BUILD INPUT DRAWABLE ─────────────────────────────────────
    fun buildInputDrawable(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(getInput())
            setStroke(2, getDivider())
            cornerRadius = 60f
        }
    }
}