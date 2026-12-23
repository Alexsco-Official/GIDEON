package com.gideon.bridge

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.TextUtils

class NotificationController(private val context: Context) {

    // ─── CALLBACKS ────────────────────────────────────────────────
    var onNotificationReceived: ((AppNotification) -> Unit)? = null

    // ─── DATA CLASS ───────────────────────────────────────────────
    data class AppNotification(
        val appName: String,
        val title: String,
        val text: String,
        val packageName: String,
        val timestamp: Long
    ) {
        /** Announce the source and headline; avoid speaking message/body text by default. */
        fun toSpeech(): String {
            val source = appName.trim()
            val headline = title.trim()
            return when {
                source.isNotEmpty() && headline.isNotEmpty() -> "$source: $headline"
                headline.isNotEmpty() -> headline
                source.isNotEmpty() -> "Notification from $source"
                else -> ""
            }
        }
    }

    // ─── IGNORED PACKAGES ─────────────────────────────────────────
    private val ignoredPackages = setOf(
        "android",
        "com.android.systemui",
        "com.android.phone"
    )

    // ─── CHECK PERMISSION ─────────────────────────────────────────
    fun hasPermission(): Boolean {
        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        )
        if (!TextUtils.isEmpty(flat)) {
            val names = flat.split(":")
            for (name in names) {
                val componentName = ComponentName.unflattenFromString(name)
                if (componentName != null &&
                    componentName.packageName == context.packageName
                ) {
                    return true
                }
            }
        }
        return false
    }

    // ─── REQUEST PERMISSION ───────────────────────────────────────
    fun requestPermission() {
        val intent = android.content.Intent(
            Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
        )
        intent.flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(intent)
    }

    // ─── FILTER NOTIFICATION ──────────────────────────────────────
    fun shouldProcess(sbn: StatusBarNotification): Boolean {
        return !ignoredPackages.contains(sbn.packageName) &&
               !sbn.isOngoing &&
               sbn.notification.extras.getCharSequence(
                   android.app.Notification.EXTRA_TEXT
               ) != null
    }

    // ─── PARSE NOTIFICATION ───────────────────────────────────────
    fun parse(sbn: StatusBarNotification): AppNotification {
        val extras = sbn.notification.extras
        val pm = context.packageManager

        val appName = try {
            pm.getApplicationLabel(
                pm.getApplicationInfo(sbn.packageName, 0)
            ).toString()
        } catch (e: Exception) {
            sbn.packageName
        }

        val title = extras.getCharSequence(
            android.app.Notification.EXTRA_TITLE
        )?.toString() ?: ""

        val text = extras.getCharSequence(
            android.app.Notification.EXTRA_TEXT
        )?.toString() ?: ""

        return AppNotification(
            appName = appName,
            title = title,
            text = text,
            packageName = sbn.packageName,
            timestamp = sbn.postTime
        )
    }
}
