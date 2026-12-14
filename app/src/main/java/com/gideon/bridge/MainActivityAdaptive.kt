package com.gideon.bridge

import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import java.util.Calendar

// ================================================================
// Phase Six — Adaptive Intelligence, scoped to what's actually real.
// ----------------------------------------------------------------
// The roadmap's own examples (calendar, weather, GitHub/backend
// status appearing by time of day) all need structured data.
// GideonClient.kt was checked and only exposes free-text AI replies
// plus an offline command router (opens apps, toggles device
// settings) — nothing returns JSON weather/calendar/GitHub state to
// the app itself; that logic lives server-side. Building adaptive UI
// against that would mean faking data, so this phase is scoped to
// two signals that are 100% real and always available on-device:
// the clock and the battery. Worth expanding once/if the backend
// exposes structured endpoints the app can safely call.
// ================================================================

internal enum class DayPeriod { DAWN, DAY, DUSK, NIGHT }

internal fun MainActivity.currentDayPeriod(): DayPeriod {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..7 -> DayPeriod.DAWN
        in 8..16 -> DayPeriod.DAY
        in 17..19 -> DayPeriod.DUSK
        else -> DayPeriod.NIGHT
    }
}

// Layered on top of setupOrb()'s existing dark/light background as a
// soft color wash matched to real time of day — not a second palette
// to maintain, just a low-alpha tint over what's already there.
internal fun MainActivity.applyTimeOfDayTint() {
    val tint = when (currentDayPeriod()) {
        DayPeriod.DAWN  -> Color.argb(26, 255, 176, 102) // warm amber wash
        DayPeriod.DUSK  -> Color.argb(26, 255, 138, 101) // warm coral wash
        DayPeriod.NIGHT -> Color.argb(30, 8, 16, 32)     // deeper, cooler
        DayPeriod.DAY   -> Color.TRANSPARENT              // no wash at midday
    }
    try { binding.timeTintOverlay.setBackgroundColor(tint) } catch (e: Exception) { e.printStackTrace() }
}

// Battery: real, on-device, always available. Low + not charging
// shifts the status dot from its usual accent blue to amber — a
// small, honest signal rather than hijacking Gideon's actual
// cognitive state, which still belongs entirely to CoreState.
internal fun MainActivity.applyBatteryAwareness() {
    try {
        val batteryStatus: Intent? = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val plugged = (batteryStatus?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1) != 0

        val dotColor = if (pct in 0..15 && !plugged) Color.parseColor("#F59E0B") else Color.parseColor("#2563EB")
        val bg = binding.statusDot.background
        if (bg is GradientDrawable) {
            bg.mutate()
            bg.setColor(dotColor)
        } else {
            binding.statusDot.setBackgroundColor(dotColor)
        }
    } catch (e: Exception) { e.printStackTrace() }
}

// Both signals can drift during a long session (time period changes,
// battery drains) — refresh periodically rather than only once at
// launch. Handler/Runnable tracked and cancelled in onDestroy so this
// doesn't join the same leaked-callback crash class as the old orb
// animators did.
internal var adaptiveContextHandler: Handler? = null
private val adaptiveContextInterval = 5 * 60 * 1000L // 5 minutes

internal fun MainActivity.startAdaptiveContextLoop() {
    applyTimeOfDayTint()
    applyBatteryAwareness()
    adaptiveContextHandler?.removeCallbacksAndMessages(null)
    adaptiveContextHandler = Handler(Looper.getMainLooper())
    val tick = object : Runnable {
        override fun run() {
            applyTimeOfDayTint()
            applyBatteryAwareness()
            adaptiveContextHandler?.postDelayed(this, adaptiveContextInterval)
        }
    }
    adaptiveContextHandler?.postDelayed(tick, adaptiveContextInterval)
}

internal fun MainActivity.stopAdaptiveContextLoop() {
    adaptiveContextHandler?.removeCallbacksAndMessages(null)
    adaptiveContextHandler = null
}
