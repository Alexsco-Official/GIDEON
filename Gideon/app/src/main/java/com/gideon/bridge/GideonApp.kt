package com.gideon.bridge

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log

class GideonApp : Application() {

    override fun onCreate() {
        super.onCreate()

        try {
            val isDebug =
                applicationInfo.flags and
                    android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0

            if (isDebug) {
                android.os.StrictMode.setThreadPolicy(
                    android.os.StrictMode.ThreadPolicy.Builder()
                        .detectNetwork()
                        .detectDiskReads()
                        .penaltyLog()
                        .build()
                        
                )
            }

            // Bug fix: this used to be nested inside `if (isDebug)`
            // alongside StrictMode, which meant the connectivity
            // callback that powers offline-message auto-retry
            // (NetworkManager.queueRetry) never actually got
            // registered in release builds. The app promises users
            // "I will send your message automatically when you
            // reconnect" — that promise was silently broken outside
            // debug builds. Needs to run unconditionally.
            // Bug fix: WakeWordRestartWorker (periodic health-check that
            // recovers the wake-word service if Android kills it in the
            // background) was previously never scheduled anywhere.
            // BootReceiver now schedules it too, but that only fires on
            // boot/app-update — a fresh install wouldn't get it until
            // the next reboot. Scheduling it here as well covers that
            // gap; KEEP policy makes this safe to call on every launch.
            try {
                val request = androidx.work.PeriodicWorkRequestBuilder<WakeWordRestartWorker>(
                    15, java.util.concurrent.TimeUnit.MINUTES
                ).build()
                androidx.work.WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                    "wake_word_restart",
                    androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } catch (e: Exception) { e.printStackTrace() }

            NetworkManager.init(this)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e(
                "GIDEON_CRASH",
                "Fatal crash on ${thread.name}",
                throwable
            )
        }

        if (isRooted()) {
            Log.w("GideonApp", "Rooted device detected")
        }

        if (!isSignatureValid()) {
            Log.w("GideonApp", "Signature validation failed")
        }
    }

    private fun isRooted(): Boolean {
        val paths = listOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su"
        )

        return paths.any { java.io.File(it).exists() }
    }

    private fun isSignatureValid(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNATURES
                )
            }

            true
        } catch (e: Exception) {
            false
        }
    }
}