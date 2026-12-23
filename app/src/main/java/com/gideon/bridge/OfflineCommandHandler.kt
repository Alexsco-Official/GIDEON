package com.gideon.bridge

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings

class OfflineCommandHandler(private val context: Context) {

    data class CommandResult(
        val handled: Boolean,
        val response: String = "",
        val speak: Boolean = true
    )

    // ─── MAIN HANDLER ─────────────────────────────────────────────
    fun handle(input: String): CommandResult {
        val msg = input.lowercase().trim()

        // ─── WHATSAPP ─────────────────────────────────────────────
        if (msg.contains("whatsapp")) {
            return launchComponent(
                "com.whatsapp",
                "com.whatsapp.Main",
                "Opening WhatsApp"
            )
        }

        // ─── YOUTUBE ──────────────────────────────────────────────
        if (msg.contains("youtube")) {
            if (msg.contains("search")) {
                val query = msg
                    .replace("youtube", "")
                    .replace("search", "")
                    .trim()
                return youtubeSearch(query)
            }
            return launchComponent(
                "com.google.android.youtube",
                "com.google.android.youtube.HomeActivity",
                "Opening YouTube"
            )
        }

        // ─── CHROME ───────────────────────────────────────────────
        if (msg.contains("chrome")) {
            return launchComponent(
                "com.android.chrome",
                "com.google.android.apps.chrome.Main",
                "Opening Chrome"
            )
        }

        // ─── INSTAGRAM ────────────────────────────────────────────
        if (msg.contains("instagram")) {
            return launchComponent(
                "com.instagram.android",
                "com.instagram.android.activity.MainTabActivity",
                "Opening Instagram"
            )
        }

        // ─── TWITTER / X ──────────────────────────────────────────
        if (msg.contains("twitter") || msg.contains("open x")) {
            return launchComponent(
                "com.twitter.android",
                "com.twitter.android.StartActivity",
                "Opening X"
            )
        }

        // ─── FACEBOOK ─────────────────────────────────────────────
        if (msg.contains("facebook")) {
            return launchComponent(
                "com.facebook.katana",
                "com.facebook.katana.LoginActivity",
                "Opening Facebook"
            )
        }

        // ─── TELEGRAM ─────────────────────────────────────────────
        if (msg.contains("telegram")) {
            return launchComponent(
                "org.telegram.messenger",
                "org.telegram.messenger.DefaultIcon",
                "Opening Telegram"
            )
        }

        // ─── TIKTOK ───────────────────────────────────────────────
        if (msg.contains("tiktok")) {
            return launchComponent(
                "com.zhiliaoapp.musically",
                "com.ss.android.ugc.aweme.splash.SplashActivity",
                "Opening TikTok"
            )
        }

        // ─── SPOTIFY ──────────────────────────────────────────────
        if (msg.contains("spotify")) {
            return launchComponent(
                "com.spotify.music",
                "com.spotify.music.MainActivity",
                "Opening Spotify"
            )
        }

        // ─── SETTINGS ─────────────────────────────────────────────
        if (msg.contains("settings")) {
            return try {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                CommandResult(true, "Opening settings")
            } catch (e: Exception) {
                CommandResult(true, "Could not open settings.")
            }
        }

        // ─── CAMERA ───────────────────────────────────────────────
        if (msg.contains("camera") || msg.contains("take picture") ||
            msg.contains("take photo")
        ) {
            return try {
                val intent = Intent(
                    android.provider.MediaStore.ACTION_IMAGE_CAPTURE
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                CommandResult(true, "Opening camera")
            } catch (e: Exception) {
                CommandResult(true, "Could not open the camera.")
            }
        }

        // ─── GALLERY ──────────────────────────────────────────────
        if (msg.contains("gallery") || msg.contains("photos")) {
            return try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    type = "image/*"
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                CommandResult(true, "Opening gallery")
            } catch (e: Exception) {
                CommandResult(true, "Could not open the gallery.")
            }
        }

        // ─── CONTACTS ─────────────────────────────────────────────
        if (msg.contains("contacts")) {
            return try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    data = ContactsContract.Contacts.CONTENT_URI
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                CommandResult(true, "Opening contacts")
            } catch (e: Exception) {
                CommandResult(true, "Could not open contacts.")
            }
        }

        // ─── MAPS ─────────────────────────────────────────────────
        if (msg.contains("maps") || msg.contains("google maps")) {
            return launchComponent(
                "com.google.android.apps.maps",
                "com.google.android.maps.MapsActivity",
                "Opening Maps"
            )
        }

        // ─── CALCULATOR ───────────────────────────────────────────
        if (msg.contains("calculator")) {
            return launchComponent(
                "com.android.calculator2",
                "com.android.calculator2.Calculator",
                "Opening Calculator"
            )
        }

        // ─── CLOCK ────────────────────────────────────────────────
        if (msg.contains("clock") || msg.contains("alarm")) {
            return launchComponent(
                "com.android.deskclock",
                "com.android.deskclock.DeskClock",
                "Opening Clock"
            )
        }

        // ─── FLASHLIGHT ───────────────────────────────────────────
        if (msg.contains("torch on") || msg.contains("flashlight on") ||
            msg.contains("light on")
        ) {
            return toggleFlashlight(true)
        }
        if (msg.contains("torch off") || msg.contains("flashlight off") ||
            msg.contains("light off")
        ) {
            return toggleFlashlight(false)
        }

        // ─── CALLING ──────────────────────────────────────────────
        if (msg.startsWith("call ")) {
            val name = msg.removePrefix("call ").trim()
            return makeCall(name)
        }

        // ─── WEB SEARCH ───────────────────────────────────────────
        if (msg.startsWith("search ") || msg.startsWith("search for ")) {
            val query = msg
                .removePrefix("search for ")
                .removePrefix("search ")
                .trim()
            return webSearch(query)
        }

        // ─── VOLUME ───────────────────────────────────────────────
        if (msg.contains("volume up")) {
            return adjustVolume(true)
        }
        if (msg.contains("volume down")) {
            return adjustVolume(false)
        }

        // ─── WIFI ─────────────────────────────────────────────────
        if (msg.contains("wifi")) {
            return try {
                val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                CommandResult(true, "Opening WiFi settings")
            } catch (e: Exception) {
                CommandResult(true, "Could not open WiFi settings.")
            }
        }

        // ─── BLUETOOTH ────────────────────────────────────────────
        if (msg.contains("bluetooth")) {
            return try {
                val intent = Intent(
                    Settings.ACTION_BLUETOOTH_SETTINGS
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                CommandResult(true, "Opening Bluetooth settings")
            } catch (e: Exception) {
                CommandResult(true, "Could not open Bluetooth settings.")
            }
        }

        // ─── BATTERY ──────────────────────────────────────────────
        if (msg.contains("battery")) {
            return getBatteryInfo()
        }

        // ─── TIME ─────────────────────────────────────────────────
        if (msg.contains("what time") || msg.contains("current time")) {
            val time = java.text.SimpleDateFormat(
                "hh:mm a",
                java.util.Locale.getDefault()
            ).format(java.util.Date())
            return CommandResult(true, "It is $time")
        }

        // ─── DATE ─────────────────────────────────────────────────
        if (msg.contains("what date") || msg.contains("today") ||
            msg.contains("what day")
        ) {
            val date = java.text.SimpleDateFormat(
                "EEEE, MMMM d yyyy",
                java.util.Locale.getDefault()
            ).format(java.util.Date())
            return CommandResult(true, "Today is $date")
        }

        return CommandResult(false)
    }

    // ─── LAUNCH WITH COMPONENT NAME ───────────────────────────────
    private fun launchComponent(
        packageName: String,
        className: String,
        response: String
    ): CommandResult {
        return try {
            // try explicit component first
            val intent = Intent().apply {
                component = ComponentName(packageName, className)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            CommandResult(true, response)
        } catch (e: Exception) {
            // fall back to package launcher
            try {
                val fallback = context.packageManager
                    .getLaunchIntentForPackage(packageName)
                if (fallback != null) {
                    fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(fallback)
                    CommandResult(true, response)
                } else {
                    CommandResult(
                        true,
                        "I could not find that app on your device."
                    )
                }
            } catch (e2: Exception) {
                CommandResult(true, "Failed to open the app.")
            }
        }
    }

    // ─── MAKE CALL ────────────────────────────────────────────────
    private fun makeCall(name: String): CommandResult {
        return try {
            val intent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:$name")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            CommandResult(true, "Calling $name")
        } catch (e: Exception) {
            CommandResult(true, "Could not make the call.")
        }
    }

    // ─── WEB SEARCH ───────────────────────────────────────────────
    private fun webSearch(query: String): CommandResult {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse(
                    "https://www.google.com/search?q=${Uri.encode(query)}"
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            CommandResult(true, "Searching for $query")
        } catch (e: Exception) {
            CommandResult(true, "Could not open the browser.")
        }
    }

    // ─── YOUTUBE SEARCH ───────────────────────────────────────────
    private fun youtubeSearch(query: String): CommandResult {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse(
                    "https://www.youtube.com/results?search_query=${Uri.encode(query)}"
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            CommandResult(true, "Searching YouTube for $query")
        } catch (e: Exception) {
            CommandResult(true, "Could not open YouTube.")
        }
    }

    // ─── FLASHLIGHT ───────────────────────────────────────────────
    private fun toggleFlashlight(on: Boolean): CommandResult {
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.CAMERA
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            PermissionActivity.requestForFeature(
                context,
                "the flashlight command",
                arrayOf(android.Manifest.permission.CAMERA)
            )
            return CommandResult(false, "Camera access is needed for the flashlight. Grant access and try again.")
        }
        return try {
            val cameraManager = context.getSystemService(
                Context.CAMERA_SERVICE
            ) as android.hardware.camera2.CameraManager

            val cameraId = cameraManager.cameraIdList[0]
            cameraManager.setTorchMode(cameraId, on)

            CommandResult(
                true,
                if (on) "Flashlight on" else "Flashlight off"
            )
        } catch (e: Exception) {
            CommandResult(true, "Could not toggle the flashlight.")
        }
    }

    // ─── VOLUME ───────────────────────────────────────────────────
    private fun adjustVolume(up: Boolean): CommandResult {
        return try {
            val audioManager = context.getSystemService(
                Context.AUDIO_SERVICE
            ) as android.media.AudioManager

            val direction = if (up)
                android.media.AudioManager.ADJUST_RAISE
            else
                android.media.AudioManager.ADJUST_LOWER

            audioManager.adjustStreamVolume(
                android.media.AudioManager.STREAM_MUSIC,
                direction,
                android.media.AudioManager.FLAG_SHOW_UI
            )

            CommandResult(
                true,
                if (up) "Volume increased" else "Volume decreased"
            )
        } catch (e: Exception) {
            CommandResult(true, "Could not adjust volume.")
        }
    }

    // ─── BATTERY ──────────────────────────────────────────────────
    private fun getBatteryInfo(): CommandResult {
        return try {
            val intentFilter = android.content.IntentFilter(
                Intent.ACTION_BATTERY_CHANGED
            )
            val batteryStatus = context.registerReceiver(null, intentFilter)
            val level = batteryStatus?.getIntExtra(
                android.os.BatteryManager.EXTRA_LEVEL, -1
            ) ?: -1
            val scale = batteryStatus?.getIntExtra(
                android.os.BatteryManager.EXTRA_SCALE, -1
            ) ?: -1
            val percent = if (level >= 0 && scale > 0)
                (level * 100 / scale)
            else -1

            val status = batteryStatus?.getIntExtra(
                android.os.BatteryManager.EXTRA_STATUS, -1
            )
            val isCharging =
                status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
                status == android.os.BatteryManager.BATTERY_STATUS_FULL

            val response = if (percent >= 0) {
                "Battery is at $percent percent" +
                if (isCharging) " and charging." else "."
            } else {
                "I could not read the battery level."
            }

            CommandResult(true, response)
        } catch (e: Exception) {
            CommandResult(true, "Could not read battery status.")
        }
    }
}
