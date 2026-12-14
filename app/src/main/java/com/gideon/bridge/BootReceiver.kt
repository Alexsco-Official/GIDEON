package com.gideon.bridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val prefs = context.getSharedPreferences(
                "gideon_settings", Context.MODE_PRIVATE
            )
            val wakeEnabled = prefs.getBoolean("wake_word_enabled", true)
            if (wakeEnabled) WakeWordService.start(context)

            QuickCommandService.start(context)
            WakeWordJobService.schedule(context)

            // Bug fix: this periodic restart worker was fully
            // implemented (see WakeWordRestartWorker.kt) but was never
            // actually scheduled anywhere in the project — the function
            // that would schedule it was defined here but never called.
            // Likely meant as a health-check to recover the wake-word
            // service if Android kills it in the background, which
            // matters a lot for "wake word stops working after a
            // while" style issues.
            scheduleWakeWordRestart(context)
        }
    }

    private fun scheduleWakeWordRestart(context: Context) {
        val request = androidx.work.PeriodicWorkRequestBuilder<WakeWordRestartWorker>(
            15, java.util.concurrent.TimeUnit.MINUTES
        ).build()

        androidx.work.WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "wake_word_restart",
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}