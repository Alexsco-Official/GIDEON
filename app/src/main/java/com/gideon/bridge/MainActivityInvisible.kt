package com.gideon.bridge

import android.os.Handler
import android.os.Looper

// ================================================================
// Phase Eleven — Invisible Interface, scoped narrowly.
// ----------------------------------------------------------------
// Not deleting anything — we already learned that lesson the hard
// way with the Voice/Chat tabs (had to add a "tap to talk" hint
// afterward because removing them broke discoverability). This is
// the reversible, well-understood version instead: the floating
// utility icons (theme toggle, settings, delete chat, more) fade to
// a low alpha after a few seconds with no touch anywhere in the app,
// and snap back to full visibility the instant anything is touched —
// same pattern video players and camera apps use for their chrome.
// Updated for the header/drawer removal: there's no hamburger menu
// anymore (folded into the More popup), so newChatButton is gone
// from this list and settingsButton/moreButton are in its place.
//
// Deliberately NOT applied to: the orb/Core, the mic button, the
// mode-toggle pair, or the status dot/title/text — those are either
// primary controls or needed for basic orientation and should never
// recede. Icons stay fully clickable at every alpha level; this is a
// visual fade only, never a functional disable.
// ================================================================

private var chromeHideHandler: Handler? = null
private const val CHROME_IDLE_DELAY_MS = 4000L
private const val CHROME_FADED_ALPHA = 0.22f

internal fun MainActivity.revealHeaderChrome() {
    val icons = listOf(
        binding.themeToggleButton, binding.settingsButton,
        binding.deleteChatButton, binding.moreButton
    )
    icons.forEach {
        it.animate().cancel()
        it.animate().alpha(1f).setDuration(200).start()
    }

    chromeHideHandler?.removeCallbacksAndMessages(null)
    chromeHideHandler = Handler(Looper.getMainLooper())
    chromeHideHandler?.postDelayed({
        icons.forEach { it.animate().alpha(CHROME_FADED_ALPHA).setDuration(500).start() }
    }, CHROME_IDLE_DELAY_MS)
}

internal fun MainActivity.stopHeaderChromeTimer() {
    chromeHideHandler?.removeCallbacksAndMessages(null)
    chromeHideHandler = null
}
