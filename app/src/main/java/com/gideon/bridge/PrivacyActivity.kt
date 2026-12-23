package com.gideon.bridge

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/** Presents the app's current, source-supported privacy and permission disclosures. */
class PrivacyActivity : AppCompatActivity() {

    private val darkBackground = Color.parseColor("#060D18")
    private val darkHeader = Color.parseColor("#0D1B2E")
    private val panelBackground = Color.parseColor("#0F172A")
    private val dividerColor = Color.parseColor("#1E3A5F")
    private val accentBlue = Color.parseColor("#2563EB")
    private val primaryText = Color.WHITE
    private val secondaryText = Color.parseColor("#CBD5E1")
    private val mutedText = Color.parseColor("#94A3B8")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = darkHeader
        window.navigationBarColor = darkBackground
        if (hasAccepted(this)) {
            continueAfterConsent()
            return
        }
        showDisclosure()
    }

    private fun showDisclosure() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(darkBackground)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(darkHeader)
            setPadding(24.dp, 24.dp, 24.dp, 20.dp)
        }
        header.addView(textView("GIDEON", 13f, accentBlue, bold = true).apply {
            letterSpacing = 0.16f
            gravity = Gravity.CENTER
        })
        header.addView(textView("Privacy and permissions", 23f, primaryText, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, 8.dp, 0, 0)
        })
        header.addView(textView(
            "Please review how this app uses information and device access before continuing.",
            14f,
            mutedText
        ).apply {
            gravity = Gravity.CENTER
            setPadding(0, 8.dp, 0, 0)
        })
        root.addView(header)

        val scrollView = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(20.dp, 16.dp, 20.dp, 16.dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            contentDescription = "Privacy and permission disclosures"
        }

        val disclosureContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 16.dp, 16.dp, 16.dp)
            background = roundedBackground(panelBackground, dividerColor, 16.dp, 1.dp)
        }

        disclosureContent.addView(section(
            "Voice and microphone",
            "Gideon uses microphone audio for voice commands and wake-word features. The project includes Vosk local speech-recognition code, but the required model assets are missing from this checkout, so local recognition may not currently work. When the cloud transcription route is used, captured audio is sent to Gideon's backend for transcription."
        ))
        disclosureContent.addView(section(
            "Messages and account-related data",
            "The app sends user messages, a device identifier, and user-name fields, including nickname, to the backend for assistant features. The backend implementation is not included in this project, so its retention, deletion, encryption-at-rest and further processing practices cannot be established here."
        ))
        disclosureContent.addView(section(
            "Data stored on this device",
            "Gideon stores conversation memory and chat-room data in app-private files. Some message content is also sent to the backend as described above."
        ))
        disclosureContent.addView(section(
            "Device permissions and access",
            "Some access is requested through Android permission prompts. Other access must be enabled separately in Android Settings, including Usage Access, all-files access, Notification Access, overlay access, write-settings access, and battery-optimization access.\n\n" +
                "Depending on the feature you use and the access you grant:\n" +
                "• Microphone: voice commands and wake-word features.\n" +
                "• Contacts: Gideon can save contacts you ask it to add. Its current call command opens the system dialer rather than looking up contacts in-app.\n" +
                "• Phone calls: the current call command opens the system dialer for you to complete the call.\n" +
                "• SMS: send messages requested by the user.\n" +
                "• Calendar: create events and identify a writable calendar. The current implementation does not establish that calendar events are read.\n" +
                "• Media and files: Gideon requests media permissions and separately offers all-files access for file search. The current file-search implementation may return incomplete document results.\n" +
                "• Camera: used by the flashlight command.\n" +
                "• Usage Access: requested through Android Settings, but the current source does not establish a working usage-monitoring implementation.\n" +
                "• Notifications: on Android 13 and later, notification permission allows Gideon to post its own notifications. Separately, if you enable Notification Access in Android Settings, Gideon's notification listener can read notifications.\n" +
                "• Overlay: allows the floating assistant orb to appear outside the app.\n" +
                "• Write-settings access: requested for brightness commands, but the current source does not establish a working brightness-setting implementation.\n" +
                "• Battery-optimization access: requested to support background wake-word operation.\n" +
                "• Package visibility: allows the app to find installed apps for launcher and app commands."
        ))
        disclosureContent.addView(section(
            "Integrations not registered in the current app manifest",
            "The Accessibility service, Device Admin receiver, and default-assistant voice-interaction integration are not registered in the current app manifest. They are not active integrations in this app configuration."
        ))
        disclosureContent.addView(section(
            "What is not specified here",
            "The Android project does not include the backend implementation. It therefore cannot establish how long backend data is kept, how deletion requests are handled, whether backend data is encrypted at rest, or whether another provider processes it.",
            last = true
        ))
        scrollView.addView(disclosureContent)
        root.addView(scrollView)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.dp, 12.dp, 20.dp, 20.dp)
            setBackgroundColor(darkBackground)
        }
        val acceptButton = actionButton("Accept", accentBlue, primaryText, bold = true)
        acceptButton.setOnClickListener {
            it.isEnabled = false
            acceptAndContinue(acceptButton)
        }
        actions.addView(acceptButton)

        val declineButton = actionButton("Decline", panelBackground, secondaryText)
        declineButton.background = roundedBackground(panelBackground, dividerColor, 12.dp, 1.dp)
        declineButton.setOnClickListener { showDeclinedState() }
        val declineParams = declineButton.layoutParams as LinearLayout.LayoutParams
        declineParams.topMargin = 10.dp
        declineButton.layoutParams = declineParams
        actions.addView(declineButton)
        root.addView(actions)

        setContentView(root)
    }

    private fun showDeclinedState() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(darkBackground)
            setPadding(24.dp, 24.dp, 24.dp, 24.dp)
        }
        val message = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(22.dp, 24.dp, 22.dp, 24.dp)
            background = roundedBackground(panelBackground, dividerColor, 16.dp, 1.dp)
        }
        message.addView(textView("You declined", 22f, primaryText, bold = true).apply {
            gravity = Gravity.CENTER
        })
        message.addView(textView(
            "Gideon will close its current app task. You can accept the privacy disclosure later to continue into the app.",
            15f,
            secondaryText
        ).apply {
            gravity = Gravity.CENTER
            setPadding(0, 12.dp, 0, 0)
        })
        root.addView(message, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val closeButton = actionButton("Close app", accentBlue, primaryText, bold = true)
        closeButton.setOnClickListener { finishAndRemoveTask() }
        val closeParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            56.dp
        ).apply { topMargin = 20.dp }
        root.addView(closeButton, closeParams)
        setContentView(root)
    }

    private fun acceptAndContinue(acceptButton: Button) {
        val saved = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PRIVACY_ACCEPTED, true)
            .commit()

        if (!saved) {
            acceptButton.isEnabled = true
            Toast.makeText(this, "Could not save your choice. Please try again.", Toast.LENGTH_LONG).show()
            return
        }

        continueAfterConsent()
    }

    private fun continueAfterConsent() {
        val destination = if (PersonalityManager(this).isOnboardingDone()) {
            MainActivity::class.java
        } else {
            OnboardingActivity::class.java
        }
        startActivity(Intent(this, destination).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        })
        finish()
    }

    private fun section(title: String, body: String, last: Boolean = false): View {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, if (last) 0 else 16.dp)
        }
        container.addView(textView(title, 16f, primaryText, bold = true))
        container.addView(textView(body, 14f, secondaryText).apply {
            setPadding(0, 6.dp, 0, 0)
            setLineSpacing(2.dp.toFloat(), 1f)
        })
        if (!last) {
            container.addView(View(this).apply {
                setBackgroundColor(dividerColor)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1.dp
                ).apply { topMargin = 14.dp }
            })
        }
        return container
    }

    private fun textView(
        textValue: String,
        sizeSp: Float,
        color: Int,
        bold: Boolean = false
    ): TextView = TextView(this).apply {
        text = textValue
        textSize = sizeSp
        setTextColor(color)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        includeFontPadding = true
    }

    private fun actionButton(
        label: String,
        fillColor: Int,
        textColor: Int,
        bold: Boolean = false
    ): Button = Button(this).apply {
        text = label
        textSize = 16f
        setTextColor(textColor)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        isAllCaps = false
        minHeight = 56.dp
        minimumHeight = 56.dp
        setPadding(16.dp, 8.dp, 16.dp, 8.dp)
        background = roundedBackground(fillColor, fillColor, 12.dp, 0)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            56.dp
        )
    }

    private fun roundedBackground(
        fillColor: Int,
        strokeColor: Int,
        radius: Int,
        strokeWidth: Int
    ) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(fillColor)
        cornerRadius = radius.toFloat()
        if (strokeWidth > 0) setStroke(strokeWidth, strokeColor)
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density).toInt()

    companion object {
        private const val PREFS_NAME = "gideon_privacy"
        private const val KEY_PRIVACY_ACCEPTED = "privacy_accepted"

        @JvmStatic
        fun hasAccepted(context: Context): Boolean = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PRIVACY_ACCEPTED, false)
    }
}
