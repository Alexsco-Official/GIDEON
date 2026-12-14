package com.gideon.bridge

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class OnboardingActivity : AppCompatActivity() {

    private lateinit var personalityManager: PersonalityManager
    private lateinit var speechManager: SpeechManager

    private var step = 0
    private var userName = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        personalityManager = PersonalityManager(this)
        speechManager = SpeechManager(this)

        buildUI()
    }

    private fun buildUI() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#060D18"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(48.dp, 64.dp, 48.dp, 64.dp)
        }

        // GIDEON ICON
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.gideon_icon)
            layoutParams = LinearLayout.LayoutParams(
                96.dp, 96.dp
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = 32.dp
            }
        }

        // TITLE
        val title = TextView(this).apply {
            text = "GIDEON"
            textSize = 32f
            setTextColor(Color.parseColor("#2563EB"))
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            letterSpacing = 0.2f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = 8.dp
            }
        }

        // SUBTITLE
        val subtitle = TextView(this).apply {
            text = "Your personal AI assistant"
            textSize = 14f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = 48.dp
            }
        }

        // MESSAGE BOX
        val messageBox = TextView(this).apply {
            id = View.generateViewId()
            text = ""
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 32.dp
            }
        }

        // NAME INPUT
        val nameInput = EditText(this).apply {
            id = View.generateViewId()
            hint = "Enter your name..."
            setHintTextColor(Color.parseColor("#475569"))
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            background = buildInputDrawable()
            setPadding(24.dp, 16.dp, 24.dp, 16.dp)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 24.dp
            }
        }
        
        // check and request notification access
val nc = NotificationController(this)
if (!nc.hasPermission()) {
    val noteText = TextView(this).apply {
        text = "Tip: To let Gideon read your notifications, enable " +
            "notification access in Settings when prompted."
        textSize = 12f
        // contrast fix: was #64748B (4.09:1 against this screen's bg) — now 5.64:1
        setTextColor(Color.parseColor("#8494A8"))
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(0, 16.dp, 0, 0)
        }
    }
}

        // CONTINUE BUTTON
        val continueBtn = TextView(this).apply {
            id = View.generateViewId()
            text = "Continue"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = buildButtonDrawable()
            setPadding(0, 16.dp, 0, 16.dp)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        root.addView(icon)
        root.addView(title)
        root.addView(subtitle)
        root.addView(messageBox)
        root.addView(nameInput)
        root.addView(continueBtn)

        setContentView(root)

        // start onboarding flow
        Handler(Looper.getMainLooper()).postDelayed({
            showStep(messageBox, nameInput, continueBtn)
        }, 500)
    }

    private fun showStep(
        messageBox: TextView,
        nameInput: EditText,
        continueBtn: TextView
    ) {
        when (step) {
            0 -> {
            
            val msg = "Hello. I'm Gideon, your personal AI assistant " +
    "created by Alexsco.\n\nI can open apps, make calls, " +
    "set alarms, answer questions, and much more.\n\n" +
    "You can see everything I can do by tapping " +
    "Menu then Commands at any time.\n\n" +
    "First, what's your name?"
                

                typeMessage(messageBox, msg) {
                    nameInput.visibility = View.VISIBLE
                    continueBtn.visibility = View.VISIBLE
                    speechManager.speak(
                        "Hello. I'm Gideon, your personal AI assistant. " +
                        "What's your name?"
                    )
                }

                continueBtn.setOnClickListener {
                    val name = nameInput.text.toString().trim()
                    if (name.isEmpty()) {
                        Toast.makeText(
                            this,
                            "Please enter your name",
                            Toast.LENGTH_SHORT
                        ).show()
                        return@setOnClickListener
                    }
                    userName = name
                    nameInput.visibility = View.GONE
                    step = 1
                    showStep(messageBox, nameInput, continueBtn)
                }
            }

            1 -> {
                val msg = "Great to meet you, $userName!\n\n" +
                    "Here is what I can do for you:\n\n" +
                    "• Answer any question you have\n" +
                    "• Open apps and control your phone\n" +
                    "• Teach you a topic step by step\n" +
                    "• Help you write and run code\n" +
                    "• Research a question and show sources\n" +
                    "• Plan your day and track tasks\n" +
                    "• Help you write documents\n" +
                    "• Run science calculations and simulations\n" +
                    "• Find and organize your files\n" +
                    "• Remember our conversations\n" +
                    "• Listen for your voice even when idle\n\n" +
                    "Just say \"Hey Gideon\" or tap the mic to talk to me anytime."

                typeMessage(messageBox, msg) {
                    continueBtn.text = "Got it"
                    speechManager.speak(
                        "Great to meet you $userName. I can teach you things, help you " +
                        "code, research questions, plan your day, write documents, and " +
                        "much more. Just say Hey Gideon anytime to get my attention."
                    )
                }

                continueBtn.setOnClickListener {
                    step = 2
                    showStep(messageBox, nameInput, continueBtn)
                }
            }

            2 -> {
                val msg = "One last thing.\n\nI listen for \"Hey Gideon\" " +
                    "in the background so you can call me hands-free.\n\n" +
                    "You can turn this on or off anytime in:\n" +
                    "Menu → Settings → Wake Word"

                typeMessage(messageBox, msg) {
                    continueBtn.text = "Let's go"
                    speechManager.speak(
                        "You can call me anytime by saying Hey Gideon. " +
                        "You can turn this off in Settings if you prefer."
                    )
                }

                continueBtn.setOnClickListener {
                    finishOnboarding()
                }
            }
        }
    }

    private fun typeMessage(
        textView: TextView,
        message: String,
        onDone: (() -> Unit)? = null
    ) {
        textView.text = ""
        var index = 0
        val handler = Handler(Looper.getMainLooper())

        fun type() {
            if (index < message.length) {
                textView.text = message.substring(0, index + 1)
                index++
                handler.postDelayed({ type() }, 18)
            } else {
                onDone?.invoke()
            }
        }

        type()
    }

    private fun finishOnboarding() {
        personalityManager.setUserName(userName)
        personalityManager.setNickname(userName)
        personalityManager.markLaunched()
        
         // sync name to backend
        GideonClient.sendCommand("update_name", userName) {}


        val intent = Intent(this, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
        finish()
    }

    private fun buildInputDrawable(): android.graphics.drawable.GradientDrawable {
        return android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            setColor(Color.parseColor("#0F172A"))
            setStroke(2, Color.parseColor("#1E3A5F"))
            cornerRadius = 12f.dp
        }
    }

    private fun buildButtonDrawable(): android.graphics.drawable.GradientDrawable {
        return android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            setColor(Color.parseColor("#2563EB"))
            cornerRadius = 12f.dp
        }
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density).toInt()

    private val Float.dp: Float
        get() = (this * resources.displayMetrics.density)

    override fun onDestroy() {
        super.onDestroy()
        speechManager.shutdown()
    }
}