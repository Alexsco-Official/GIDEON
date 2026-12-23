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
