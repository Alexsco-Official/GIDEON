package com.gideon.bridge

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout

// ================================================================
// Phase Eight — Spatial Computing, scoped to what's real.
// ----------------------------------------------------------------
// True 3D window management isn't something to fake in a single-
// Activity phone app — not attempting it. What IS real and buildable
// from "notifications travel through the environment": the app's
// three plain Toast.makeText() calls (Copied, mic error, speech
// recognition unavailable) just blink flat black system chrome onto
// the screen with zero connection to anything else in the app. This
// replaces them with a small glowing capsule that arrives from a
// distance — scaled down, faded, offset above the screen — and
// settles into place, then drifts back away instead of vanishing.
// ================================================================

private var currentNotificationView: TextView? = null
private var notificationDismissHandler: Handler? = null

internal fun MainActivity.showGideonNotification(message: String, isError: Boolean = false) {
    // Replace whatever's currently showing rather than stacking.
    // Queuing multiple live notifications is a real gap this doesn't
    // solve — fine for now since none of the three call sites can
    // realistically fire in rapid overlapping succession.
    notificationDismissHandler?.removeCallbacksAndMessages(null)
    currentNotificationView?.let { old -> binding.mainContent.removeView(old) }

    // Phase Nine ("failure changes posture"): CoreState.DANGER has had
    // a real color defined in GideonCoreView since Phase One and was
    // never once actually triggered anywhere in the app — errors fired
    // a flat notification with zero connection to Gideon's own visual
    // state. All four real error paths in this app already flow
    // through this function, so this is the one place that closes
    // that gap honestly, without guessing at success/confidence
    // signals this app doesn't expose anywhere I can see yet.
    if (isError) flashCoreDanger()

    val accent = if (isError) Color.parseColor("#EF4444") else Color.parseColor("#2563EB")
    val notif = TextView(this).apply {
        text = message
        textSize = 13f
        setTextColor(Color.WHITE)
        setPadding(20.dp, 12.dp, 20.dp, 12.dp)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 24f.dp
            setColor(Color.parseColor("#0D1B2E"))
            setStroke(1.dp, Color.argb(160, Color.red(accent), Color.green(accent), Color.blue(accent)))
        }
        elevation = 12f.dp
        alpha = 0f
        scaleX = 0.7f
        scaleY = 0.7f
        translationY = -60f.dp
    }

    val lp = ConstraintLayout.LayoutParams(
        ConstraintLayout.LayoutParams.WRAP_CONTENT, ConstraintLayout.LayoutParams.WRAP_CONTENT
    ).apply {
        topToTop = ConstraintLayout.LayoutParams.PARENT_ID
        startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
        topMargin = 72.dp
    }

    binding.mainContent.addView(notif, lp)
    currentNotificationView = notif

    notif.animate()
        .alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
        .setDuration(360)
        .setInterpolator(OvershootInterpolator(1.2f))
        .start()

    val holdMs = (1400 + message.length * 18).coerceIn(1600, 3800).toLong()
    notificationDismissHandler = Handler(Looper.getMainLooper())
    notificationDismissHandler?.postDelayed({
        notif.animate()
            .alpha(0f)
            .translationY(-40f.dp)
            .scaleX(0.85f).scaleY(0.85f)
            .setDuration(300)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                binding.mainContent.removeView(notif)
                if (currentNotificationView == notif) currentNotificationView = null
            }
            .start()
    }, holdMs)
}

internal fun MainActivity.stopGideonNotifications() {
    notificationDismissHandler?.removeCallbacksAndMessages(null)
    notificationDismissHandler = null
    currentNotificationView?.let { old ->
        try { binding.mainContent.removeView(old) } catch (e: Exception) { e.printStackTrace() }
    }
    currentNotificationView = null
}

// Phase Nine: a brief, real reaction to failure. Captures whatever
// state was already correctly set before the error notification fired
// (every real call site already calls startIdleAnimation() or
// equivalent first — checked all three), flashes to DANGER, then
// restores it rather than assuming DORMANT is always right to return
// to.
private var dangerFlashHandler: Handler? = null

internal fun MainActivity.flashCoreDanger() {
    val previousCoreState = binding.gideonCore.state
    val previousBgState = binding.livingBackground.state
    binding.gideonCore.state = CoreState.DANGER
    binding.livingBackground.state = CoreState.DANGER

    dangerFlashHandler?.removeCallbacksAndMessages(null)
    dangerFlashHandler = Handler(Looper.getMainLooper())
    dangerFlashHandler?.postDelayed({
        binding.gideonCore.state = previousCoreState
        binding.livingBackground.state = previousBgState
    }, 900)
}

internal fun MainActivity.stopCoreDangerFlash() {
    dangerFlashHandler?.removeCallbacksAndMessages(null)
    dangerFlashHandler = null
}
