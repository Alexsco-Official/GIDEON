package com.gideon.bridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log

/**
 * Listens for the device's screen turning on or off. These two
 * actions can't be declared in the manifest, Android has required
 * runtime registration for them since API 26, so this is designed to
 * be registered and unregistered by whatever service is already
 * running (GideonOverlayService, since that's the one with something
 * visible to react).
 *
 * Currently only reacts to SCREEN_ON with a bubble pulse. SCREEN_OFF
 * is wired up but currently does nothing, that's a natural place to
 * later log "user went idle" for a proactive check-in feature, but
 * that's a different piece of work than ambient reaction.
 */
class ScreenStateReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ScreenStateReceiver"

        fun intentFilter(): IntentFilter {
            return IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
        }
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SCREEN_ON -> {
                Log.d(TAG, "Screen on")
                GideonOverlayService.pulse()
            }
            Intent.ACTION_SCREEN_OFF -> {
                Log.d(TAG, "Screen off")
                // no reaction yet, screen is off so nothing would be
                // visible anyway. Reserved for a future idle-tracking
                // feature.
            }
        }
    }
}
