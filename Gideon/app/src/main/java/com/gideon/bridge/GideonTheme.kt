package com.gideon.bridge

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.view.View

// ================================================================
// GIDEON THEME — Phase 3 design tokens
// ----------------------------------------------------------------
// Before this file, every screen picked its own colors, spacing,
// radii, and type sizes ad hoc (raw hex literals like "#2563EB"
// repeated 6+ times, font sizes like 10f/11f/13f/14f/15f/16f/20f
// chosen per-view with no shared scale). That's why polish felt
// inconsistent screen to screen. Everything here is the single
// source of truth going forward — screens should reference these
// tokens instead of hardcoding new values.
//
// This does NOT change any binding/layout IDs — it's additive and
// safe to introduce incrementally, function by function.
// ================================================================
object GideonTheme {

    // ── COLOR PALETTE ───────────────────────────────────────────
    data class Palette(
        val surface: Int,
        val surfaceElevated: Int,
        val surfaceBorder: Int,
        val bubbleUserStart: Int,
        val bubbleUserEnd: Int,
        val bubbleGideonSurface: Int,
        val bubbleGideonBorder: Int,
        val avatarRingStart: Int,
        val avatarRingEnd: Int,
        val avatarBg: Int,
        val accent: Int,
        val accentMuted: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val textTertiary: Int,
        val success: Int,
        val successBg: Int,
        val successBorder: Int,
        val error: Int,
        val errorBg: Int,
        val errorBorder: Int,
        val divider: Int
    )

    fun palette(isDark: Boolean): Palette = if (isDark) {
        Palette(
            surface             = Color.parseColor("#0C1A2E"),
            surfaceElevated     = Color.parseColor("#0A1628"),
            surfaceBorder       = Color.parseColor("#162847"),
            bubbleUserStart     = Color.parseColor("#2563EB"),
            bubbleUserEnd       = Color.parseColor("#1D4ED8"),
            bubbleGideonSurface = Color.parseColor("#0C1A2E"),
            bubbleGideonBorder  = Color.parseColor("#162847"),
            avatarRingStart     = Color.parseColor("#2563EB"),
            avatarRingEnd       = Color.parseColor("#0D2A6A"),
            avatarBg            = Color.parseColor("#0D2A4A"),
            accent              = Color.parseColor("#2563EB"),
            accentMuted         = Color.parseColor("#64A8FF"),
            textPrimary         = Color.WHITE,
            textSecondary       = Color.parseColor("#94A3B8"),
            textTertiary        = Color.parseColor("#6B8CB0"), // contrast fix: was #1E3A5F (1.52:1, illegible) — now 4.99:1
            success             = Color.parseColor("#6EE7B7"),
            successBg           = Color.parseColor("#041E12"),
            successBorder       = Color.parseColor("#065F46"),
            error               = Color.parseColor("#FCA5A5"),
            errorBg             = Color.parseColor("#1F0808"),
            errorBorder         = Color.parseColor("#EF4444"),
            divider             = Color.parseColor("#1E3A5F")
        )
    } else {
        Palette(
            surface             = Color.WHITE,
            surfaceElevated     = Color.parseColor("#F0F6FF"),
            surfaceBorder       = Color.parseColor("#E2E8F0"),
            bubbleUserStart     = Color.parseColor("#2563EB"),
            bubbleUserEnd       = Color.parseColor("#1D4ED8"),
            bubbleGideonSurface = Color.WHITE,
            bubbleGideonBorder  = Color.parseColor("#E2E8F0"),
            avatarRingStart     = Color.parseColor("#60A5FA"),
            avatarRingEnd       = Color.parseColor("#2563EB"),
            avatarBg            = Color.parseColor("#DBEAFE"),
            accent              = Color.parseColor("#1D4ED8"),
            accentMuted         = Color.parseColor("#2563EB"),
            textPrimary         = Color.parseColor("#0F172A"),
            textSecondary       = Color.parseColor("#475569"),
            textTertiary        = Color.parseColor("#64748B"), // contrast fix: was #CBD5E1 (1.48:1, illegible) — now 4.76:1
            success             = Color.parseColor("#047857"),
            successBg           = Color.parseColor("#ECFDF5"),
            successBorder       = Color.parseColor("#6EE7B7"),
            error               = Color.parseColor("#B91C1C"),
            errorBg             = Color.parseColor("#FEF2F2"),
            errorBorder         = Color.parseColor("#FCA5A5"),
            divider             = Color.parseColor("#DBEAFE")
        )
    }

    // ── SPACING SCALE (dp) ──────────────────────────────────────
    object Spacing {
        const val xs   = 4
        const val sm   = 8
        const val md   = 12
        const val lg   = 16
        const val xl   = 20
        const val xxl  = 24
        const val xxxl = 32
    }

    // ── RADIUS SCALE (dp) ────────────────────────────────────────
    object Radius {
        const val tail = 4f   // the "pointing" corner of a chat bubble
        const val sm    = 8f
        const val md    = 12f
        const val lg    = 18f  // standard bubble corner
        const val xl    = 20f
        const val xxl   = 24f  // cards (response card, welcome card)
    }

    // ── TYPE SCALE (sp) ──────────────────────────────────────────
    object Type {
        const val caption   = 10f
        const val label     = 11f
        const val body      = 14f
        const val bodyLarge = 15f
        const val title     = 20f
    }

    // ── ELEVATION (dp) ───────────────────────────────────────────
    // Real Android View.elevation — gives an actual soft native
    // shadow instead of a flat, flush-to-background card. Cheap to
    // apply, disproportionately large visual upgrade.
    object Elevation {
        const val bubble  = 2f
        const val card    = 10f
        const val avatar  = 3f
    }

    // ── SHARED AVATAR BUILDER ─────────────────────────────────────
    // Previously this exact avatar-building code was duplicated
    // three times (MainActivityUI.kt's addMessage, MainActivityChat
    // .kt's showTypingIndicator, and welcome-card logic) with no
    // visual distinction from a generic placeholder. This version
    // adds a soft gradient ring behind the circle — echoing the
    // orb's own identity — instead of a flat colored disc, and is
    // the single place to tune the avatar's look going forward.
    fun buildAvatar(
        context: Context,
        isDark: Boolean,
        isError: Boolean = false,
        sizeDp: Int = 44
    ): FrameLayout {
        val p = palette(isDark)
        val size = (sizeDp * context.resources.displayMetrics.density).toInt()
        val ringSize = size
        val discSize = (size * 0.82f).toInt()
        val iconSize = (size * 0.64f).toInt()

        val frame = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                setMargins(0, 0, (Spacing.sm * context.resources.displayMetrics.density).toInt(), 0)
                gravity = Gravity.BOTTOM
            }
        }

        // soft gradient ring behind the disc — gives the avatar the
        // same visual identity as the orb instead of looking flat
        frame.addView(View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                colors = if (isError) intArrayOf(p.errorBorder, Color.TRANSPARENT)
                         else intArrayOf(p.avatarRingStart, p.avatarRingEnd)
                gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = ringSize / 2f
            }
            layoutParams = FrameLayout.LayoutParams(ringSize, ringSize).apply {
                gravity = Gravity.CENTER
            }
            alpha = 0.55f
        })

        frame.addView(View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (isError) p.errorBg else p.avatarBg)
            }
            layoutParams = FrameLayout.LayoutParams(discSize, discSize).apply {
                gravity = Gravity.CENTER
            }
            elevation = Elevation.avatar
        })

        frame.addView(ImageView(context).apply {
            setImageResource(R.drawable.gideon_icon)
            layoutParams = FrameLayout.LayoutParams(iconSize, iconSize).apply {
                gravity = Gravity.CENTER
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
        })

        return frame
    }
}
