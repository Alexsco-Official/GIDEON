package com.gideon.bridge

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class PermissionActivity : AppCompatActivity() {

    private data class PermItem(val title: String, val desc: String)

    companion object {
        val REQUIRED_PERMISSIONS: Array<String>
            get() {
                val list = mutableListOf(
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.CAMERA,
                    Manifest.permission.CALL_PHONE,
                    Manifest.permission.READ_CONTACTS,
                    Manifest.permission.VIBRATE,
                    Manifest.permission.SEND_SMS,
                    Manifest.permission.READ_CALENDAR,
                    Manifest.permission.WRITE_CALENDAR,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.WRITE_CONTACTS
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    list.add(Manifest.permission.READ_MEDIA_IMAGES)
                    list.add(Manifest.permission.READ_MEDIA_VIDEO)
                    list.add(Manifest.permission.READ_MEDIA_AUDIO)
                } else {
                    list.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    list.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                return list.toTypedArray()
            }

        fun allGranted(context: Context): Boolean {
            val basicGranted = REQUIRED_PERMISSIONS.all { perm ->
                ContextCompat.checkSelfPermission(context, perm) ==
                    PackageManager.PERMISSION_GRANTED
            }
            // Special permissions (write settings, all-files-access,
            // battery optimization, overlay) are intentionally NOT
            // part of this gate, matching how they already behaved
            // before the overlay permission was added back — they're
            // requested once during requestAllPermissions() but don't
            // block onboarding completion if skipped, since the app
            // is still usable without them, just with reduced features.
            return basicGranted
        }
    }
    // ─── companion object ends here ───────────────────────────────

    // ─── COLORS ───────────────────────────────────────────────────
    private val darkBg = Color.parseColor("#060D18")
    private val darkHeader = Color.parseColor("#0D1B2E")
    private val darkDivider = Color.parseColor("#1E3A5F")
    private val accentBlue = Color.parseColor("#2563EB")
    private val textPrimary = Color.WHITE
    private val textSecondary = Color.parseColor("#94A3B8")

    // ─── LIFECYCLE ────────────────────────────────────────────────
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUI()
    }

    override fun onResume() {
        super.onResume()
        if (allGranted(this)) {
            proceedToNext()
        }
    }

    // ─── UI ───────────────────────────────────────────────────────
    private fun buildUI() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(darkBg)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        root.addView(buildHeader())
        root.addView(buildPermissionList())
        root.addView(buildGrantButton())

        setContentView(root)
        window.statusBarColor = darkHeader
    }

    private fun buildHeader(): LinearLayout {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(darkHeader)
            setPadding(32.dp, 48.dp, 32.dp, 32.dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val iconParams = LinearLayout.LayoutParams(80.dp, 80.dp)
        iconParams.gravity = Gravity.CENTER_HORIZONTAL
        iconParams.bottomMargin = 20.dp

        val icon = android.widget.ImageView(this).apply {
            setImageResource(R.drawable.gideon_icon)
            layoutParams = iconParams
        }

        val titleParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        titleParams.bottomMargin = 8.dp

        val title = TextView(this).apply {
            text = "Gideon needs a few permissions"
            textSize = 20f
            setTextColor(textPrimary)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = titleParams
        }

        val subtitle = TextView(this).apply {
            text = "These are required for Gideon to work as your assistant"
            textSize = 13f
            setTextColor(textSecondary)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        header.addView(icon)
        header.addView(title)
        header.addView(subtitle)
        return header
    }

    private fun buildPermissionList(): ScrollView {
        val scrollParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0, 1f
        )

        val scroll = ScrollView(this).apply {
            layoutParams = scrollParams
            isVerticalScrollBarEnabled = false
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.dp, 24.dp, 20.dp, 24.dp)
        }

        val items = listOf(
            PermItem(
                "Microphone",
                "Required for voice commands and wake word detection"
            ),
            PermItem(
                "Usage Access",
                "Required for screen time tracking and strict mode"
            ),
            PermItem(
                "Camera",
                "Required to control the flashlight"
            ),
            PermItem(
                "Phone and Contacts",
                "Required to make calls and dial contacts by name"
            ),
            PermItem(
                "SMS",
                "Required to send text messages on your behalf"
            ),
            PermItem(
                "Calendar",
                "Required to create and read events on your calendar"
            ),
            PermItem(
                "Location",
                "Required to answer where-am-I and navigation requests"
            ),
            PermItem(
                "Contacts (write)",
                "Required to save new contacts you ask Gideon to add"
            ),
            PermItem(
                "Files and media",
                "Required to search your photos, videos, and audio files"
            ),
            PermItem(
                "All files access",
                "Optional — needed only if you want Gideon to find documents like a CV or PDF, granted on a separate settings screen after you tap below"
            ),
            PermItem(
                "Notifications",
                "Required for assistant notifications and alerts"
            ),
            PermItem(
                "Battery optimization",
                "Required for wake word to work in background"
            ),
            PermItem(
                "Floating bubble",
                "Required so Gideon can show its listening/thinking/speaking state as a small floating orb when you're outside the app — granted on a separate settings screen after you tap below"
            ),
            PermItem(
                "Write settings",
                "Required to control brightness by voice"
            )
        )

        items.forEachIndexed { index, item ->
            container.addView(buildPermRow(item))
            if (index < items.size - 1) {
                container.addView(buildDivider())
            }
        }

        scroll.addView(container)
        return scroll
    }

    private fun buildPermRow(item: PermItem): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.topMargin = 12.dp
            params.bottomMargin = 12.dp
            layoutParams = params
        }

        val dotParams = LinearLayout.LayoutParams(10.dp, 10.dp)
        dotParams.setMargins(0, 0, 16.dp, 0)
        dotParams.gravity = Gravity.CENTER_VERTICAL

        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentBlue)
            }
            layoutParams = dotParams
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }

        val titleView = TextView(this).apply {
            text = item.title
            textSize = 14f
            setTextColor(textPrimary)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val descParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        descParams.topMargin = 3.dp

        val descView = TextView(this).apply {
            text = item.desc
            textSize = 12f
            setTextColor(textSecondary)
            layoutParams = descParams
        }

        textCol.addView(titleView)
        textCol.addView(descView)
        row.addView(dot)
        row.addView(textCol)
        return row
    }

    private fun buildDivider(): View {
        return View(this).apply {
            setBackgroundColor(darkDivider)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1
            )
        }
    }

    private fun buildGrantButton(): TextView {
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.setMargins(24.dp, 16.dp, 24.dp, 48.dp)

        return TextView(this).apply {
            text = "Grant Permissions"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 18.dp, 0, 18.dp)
            setTypeface(null, Typeface.BOLD)
            layoutParams = params
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(accentBlue)
                cornerRadius = 14f.dp
            }
            setOnClickListener {
                requestAllPermissions()
            }
        }
    }

    // ─── PERMISSION REQUEST FLOW ──────────────────────────────────
    private fun requestAllPermissions() {
        val notGranted = REQUIRED_PERMISSIONS.filter { perm ->
            ContextCompat.checkSelfPermission(this, perm) !=
                PackageManager.PERMISSION_GRANTED
        }

        if (notGranted.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this, notGranted.toTypedArray(), 100
            )
            return
        }
        
        // usage stats for screen time
if (!UsageMonitor.hasPermission(this)) {
    Toast.makeText(
        this,
        "Please grant usage access for screen time tracking",
        Toast.LENGTH_LONG
    ).show()
    try {
        startActivity(
            Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

        // write settings for brightness
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!android.provider.Settings.System.canWrite(this)) {
                Toast.makeText(
                    this,
                    "Please allow Gideon to modify system settings",
                    Toast.LENGTH_LONG
                ).show()
                try {
                    startActivity(
                        Intent(
                            android.provider.Settings
                                .ACTION_MANAGE_WRITE_SETTINGS,
                            android.net.Uri.parse("package:$packageName")
                        )
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        // all files access — needed for filesearch to see documents
        // (PDF, DOCX, etc), not just photos/video/audio. Same category
        // of special permission as write-settings above: can't go
        // through the normal requestPermissions() array, Android only
        // grants it via this dedicated per-app settings screen.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!android.os.Environment.isExternalStorageManager()) {
                Toast.makeText(
                    this,
                    "Please allow Gideon full file access so it can find documents like your CV",
                    Toast.LENGTH_LONG
                ).show()
                try {
                    startActivity(
                        Intent(
                            android.provider.Settings
                                .ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            android.net.Uri.parse("package:$packageName")
                        )
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        // battery optimization
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = getSystemService(android.os.PowerManager::class.java)
                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                    startActivity(
                        Intent(
                            android.provider.Settings
                                .ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            android.net.Uri.parse("package:$packageName")
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // floating bubble overlay — re-added. Was previously stripped
        // out ("overlay permission check removed since we removed
        // overlay service") when GideonOverlayService was dormant with
        // no real orb and nothing ever calling .start() on it. Now
        // that it's a real floating orb driven by WakeWordService's
        // voice state, this needs to actually be requested, same as
        // write-settings/all-files-access above — SYSTEM_ALERT_WINDOW
        // is a special permission, not part of the requestPermissions()
        // array, only grantable through this dedicated settings screen.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!android.provider.Settings.canDrawOverlays(this)) {
                Toast.makeText(
                    this,
                    "Please allow Gideon to display over other apps for the floating orb",
                    Toast.LENGTH_LONG
                ).show()
                try {
                    startActivity(
                        Intent(
                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:$packageName")
                        )
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        proceedToNext()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100) {
            val denied = grantResults.filter {
                it != PackageManager.PERMISSION_GRANTED
            }
            if (denied.isEmpty()) {
                requestAllPermissions()
            } else {
                Toast.makeText(
                    this,
                    "Some permissions were denied. Gideon may not work fully.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ─── NAVIGATION ───────────────────────────────────────────────
    private fun proceedToNext() {
        try {
            val next = when {
                !PrivacyActivity.hasAccepted(this) ->
                    Intent(this, PrivacyActivity::class.java)
                !PersonalityManager(this).isOnboardingDone() ->
                    Intent(this, OnboardingActivity::class.java)
                else ->
                    Intent(this, MainActivity::class.java)
            }
            next.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TASK
            )
            startActivity(next)
            finish()
        } catch (e: Exception) {
            e.printStackTrace()
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK
                    )
                }
            )
            finish()
        }
    }

    // ─── HELPERS ──────────────────────────────────────────────────
    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density).toInt()

    private val Float.dp: Float
        get() = (this * resources.displayMetrics.density)
}