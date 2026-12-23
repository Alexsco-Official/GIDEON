package com.gideon.bridge

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/** Requests only the permission needed by the feature that opened this screen. */
class PermissionActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PERMISSIONS = "permission_names"
        const val EXTRA_FEATURE = "permission_feature"
        private const val REQUEST_CODE = 100
        private const val REQUEST_HISTORY_PREFS = "permission_request_history"

        fun voicePermissions(): Array<String> {
            val permissions = mutableListOf(android.Manifest.permission.RECORD_AUDIO)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                permissions.add(android.Manifest.permission.POST_NOTIFICATIONS)
            }
            return permissions.toTypedArray()
        }

        fun requestForFeature(context: Context, feature: String, permissions: Array<String>) {
            if (permissions.isEmpty()) return
            val intent = Intent(context, PermissionActivity::class.java).apply {
                putExtra(EXTRA_FEATURE, feature)
                putExtra(EXTRA_PERMISSIONS, permissions)
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private val darkBg = Color.parseColor("#060D18")
    private val darkHeader = Color.parseColor("#0D1B2E")
    private val accentBlue = Color.parseColor("#2563EB")
    private val secondaryText = Color.parseColor("#94A3B8")
    private var permissionNames = emptyArray<String>()
    private var featureName = "this feature"
    private var hadRequestedBefore = false
    private var waitingForSettings = false
    private lateinit var statusText: TextView
    private lateinit var actionButton: TextView
    private lateinit var skipButton: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissionNames = intent.getStringArrayExtra(EXTRA_PERMISSIONS) ?: emptyArray()
        featureName = intent.getStringExtra(EXTRA_FEATURE) ?: "this feature"
        buildUi()
        refreshPermissionState()
    }

    override fun onResume() {
        super.onResume()
        if (waitingForSettings) {
            waitingForSettings = false
            if (missingPermissions().isEmpty()) {
                finish()
            } else {
                statusText.text = "Access is still off. You can enable it in Settings or return to Gideon."
                actionButton.text = "Open App Settings"
            }
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(darkBg)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28.dp, 40.dp, 28.dp, 24.dp)
            setBackgroundColor(darkHeader)
        }
        header.addView(TextView(this).apply {
            text = if (permissionNames.isEmpty()) "Optional feature access" else "Allow access for $featureName?"
            textSize = 20f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        })
        header.addView(TextView(this).apply {
            text = if (permissionNames.isEmpty())
                "You can continue without optional permissions. Gideon will ask for access only when a feature needs it."
            else
                "Gideon needs the access below to use $featureName. You can decline and continue using other features."
            textSize = 14f
            setTextColor(secondaryText)
            gravity = Gravity.CENTER
            setPadding(0, 12.dp, 0, 0)
        })
        root.addView(header)

        val content = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            isFillViewport = true
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24.dp, 24.dp, 24.dp, 24.dp)
        }
        body.addView(TextView(this).apply {
            text = if (permissionNames.isEmpty())
                "Microphone, camera, contacts, messages, calendar, location, media and notification access are optional and are requested when their features are used. Special access such as overlays and file access is also optional."
            else
                permissionDescription()
            textSize = 15f
            setTextColor(Color.WHITE)
        })
        statusText = TextView(this).apply {
            textSize = 13f
            setTextColor(secondaryText)
            setPadding(0, 16.dp, 0, 0)
        }
        body.addView(statusText)
        content.addView(body)
        root.addView(content)

        actionButton = button(if (permissionNames.isEmpty()) "Continue to Gideon" else "Allow for this feature") {
            if (permissionNames.isEmpty()) proceedToNext() else onPrimaryAction()
        }
        skipButton = button(if (permissionNames.isEmpty()) "Not now" else "Continue without access") {
            if (permissionNames.isEmpty()) finish() else finish()
        }
        root.addView(actionButton)
        root.addView(skipButton)
        setContentView(root)
        window.statusBarColor = darkHeader
    }

    private fun permissionDescription(): String {
        val names = permissionNames.map { permission ->
            when (permission) {
                android.Manifest.permission.RECORD_AUDIO -> "Microphone (voice commands and wake word)"
                android.Manifest.permission.CAMERA -> "Camera (flashlight command)"
                android.Manifest.permission.WRITE_CONTACTS -> "Contacts (save a contact you ask Gideon to add)"
                android.Manifest.permission.SEND_SMS -> "SMS (send a message you request)"
                android.Manifest.permission.READ_CALENDAR,
                android.Manifest.permission.WRITE_CALENDAR -> "Calendar (find a writable calendar and create an event)"
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION -> "Location (answer a location request)"
                android.Manifest.permission.READ_EXTERNAL_STORAGE,
                android.Manifest.permission.READ_MEDIA_IMAGES,
                android.Manifest.permission.READ_MEDIA_VIDEO,
                android.Manifest.permission.READ_MEDIA_AUDIO -> "Media and files (file search; results may be incomplete)"
                android.Manifest.permission.POST_NOTIFICATIONS -> "Notifications Gideon posts"
                else -> "${permission.substringAfterLast('.')} access"
            }
        }.distinct()
        return names.joinToString("\n\n") + "\n\nAndroid will ask you to grant this access. Gideon does not need it to open the app."
    }

    private fun button(label: String, action: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 15f
        setTextColor(Color.WHITE)
        setTypeface(null, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(16.dp, 16.dp, 16.dp, 16.dp)
        background = GradientDrawable().apply {
            setColor(accentBlue)
            cornerRadius = 14.dp.toFloat()
        }
        val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        params.setMargins(24.dp, 8.dp, 24.dp, 4.dp)
        layoutParams = params
        setOnClickListener { action() }
    }

    private fun missingPermissions(): List<String> = permissionNames.filter {
        ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
    }

    private fun refreshPermissionState() {
        if (permissionNames.isEmpty()) {
            statusText.text = "No optional access is needed to continue."
            return
        }
        if (missingPermissions().isEmpty()) {
            finish()
            return
        }
        val history = getSharedPreferences(REQUEST_HISTORY_PREFS, MODE_PRIVATE)
        hadRequestedBefore = permissionNames.any { history.getBoolean(it, false) }
        statusText.text = "Access has not been granted. You can try again or continue without it."
        actionButton.text = "Allow for this feature"
    }

    private fun onPrimaryAction() {
        if (actionButton.text == "Open App Settings") {
            waitingForSettings = true
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            return
        }
        val missing = missingPermissions()
        if (missing.isEmpty()) {
            finish()
            return
        }
        hadRequestedBefore = missing.any {
            getSharedPreferences(REQUEST_HISTORY_PREFS, MODE_PRIVATE).getBoolean(it, false)
        }
        ActivityCompat.requestPermissions(this, missing.toTypedArray(), REQUEST_CODE)
    }

    @Deprecated("Permission result callback retained for the project's AndroidX-compatible request flow")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CODE) return
        getSharedPreferences(REQUEST_HISTORY_PREFS, MODE_PRIVATE).edit().apply {
            permissions.forEach { putBoolean(it, true) }
        }.apply()
        val missing = missingPermissions()
        if (missing.isEmpty()) {
            finish()
            return
        }
        val permanentlyDenied = hadRequestedBefore && missing.any {
            !ActivityCompat.shouldShowRequestPermissionRationale(this, it)
        }
        statusText.text = if (permanentlyDenied)
            "Android will not show this permission prompt again. Open App Settings to enable access, or continue without it."
        else
            "Access was denied. You can retry for $featureName or continue without it."
        actionButton.text = if (permanentlyDenied) "Open App Settings" else "Try again"
    }

    private fun proceedToNext() {
        try {
            val next = when {
                !PrivacyActivity.hasAccepted(this) -> Intent(this, PrivacyActivity::class.java)
                !PersonalityManager(this).isOnboardingDone() -> Intent(this, OnboardingActivity::class.java)
                else -> Intent(this, MainActivity::class.java)
            }
            next.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            startActivity(next)
            finish()
        } catch (e: Exception) {
            statusText.text = "Gideon could not continue. Please retry. Details: ${e.localizedMessage ?: "unknown error"}"
            actionButton.text = "Retry"
        }
    }

    private val Int.dp: Int get() = (this * resources.displayMetrics.density + 0.5f).toInt()
}
