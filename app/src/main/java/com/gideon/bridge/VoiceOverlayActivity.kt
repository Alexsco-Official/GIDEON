package com.gideon.bridge

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class VoiceOverlayActivity : AppCompatActivity() {

    companion object {
        const val MODE_LISTENING = "listening"
        const val MODE_SPEAKING  = "speaking"
        const val MODE_THINKING  = "thinking"
        const val MODE_IDLE      = "idle"
        const val MODE_WAVE      = "wave"

        fun startListening(context: Context) {
            try {
                val intent = Intent(
                    context,
                    VoiceOverlayActivity::class.java
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // ─── VIEWS ────────────────────────────────────────────────────
    // Phase One: the Lottie robot is replaced by GideonCoreView — a
    // single Canvas-drawn organism (particle field, energy halo,
    // orbit rings, neural layer, plasma layer, quantum heart) whose
    // color and motion directly reflect `currentMode` instead of
    // playing a canned animation loop.
    private lateinit var coreView:       GideonCoreView
    private lateinit var statusText:     TextView
    private lateinit var transcriptText: TextView
    private lateinit var card:           LinearLayout

    private val handler     = Handler(Looper.getMainLooper())
    private var currentMode = MODE_IDLE

    // ─── VOICE PIPELINE ───────────────────────────────────────────
    // Own core/SpeechRecognizer removed — this was a genuine latent
    // hazard, not just dead weight. WakeWordService now fully owns
    // every voice session end to end (capture, transcription, reply,
    // speech), and this Activity is driven entirely as a visual skin
    // via VoiceOverlayBridge instead. Had this Activity ever actually
    // been launched with its old self-contained pipeline still
    // intact, it would have run a SECOND, independent session in
    // parallel with WakeWordService's — competing for the mic and
    // potentially double-processing/double-replying to the same
    // command. This class was found to be currently unreachable
    // (nothing calls startListening()), which is what made it safe
    // to fix rather than something already causing visible bugs.
    // (no isListening flag needed anymore — this Activity doesn't
    // own a recognizer to track listening state for)

    // ─── LIFECYCLE ────────────────────────────────────────────────
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        VoiceOverlayBridge.register(this)

        // show on lock screen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.8f)

        buildUI()
        setMode(MODE_WAVE)
        // WakeWordService drives everything from here via
        // VoiceOverlayBridge — this Activity no longer starts its own
        // listening session.
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        VoiceOverlayBridge.unregister()
        super.onDestroy()
    }

    // ─── CORE CALLBACKS / SPEECH RECOGNIZER — REMOVED ─────────────
    // setupCoreCallbacks()/setupSpeechRecognizer()/startListeningForCommand()
    // are gone — see the VOICE PIPELINE comment above. WakeWordService's
    // updateOverlayForState() (see WakeWordService.kt) is what now
    // drives this Activity's mode via VoiceOverlayBridge.updateMode().
    // ─── UI BUILDER ───────────────────────────────────────────────
    private fun buildUI() {
        val root = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { dismissOverlay() }
        }

        card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity     = Gravity.CENTER_HORIZONTAL
            background  = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#0A1628"))
                setStroke(1, Color.parseColor("#1E3A5F"))
                cornerRadius = 32f.dp
            }
            setPadding(24.dp, 32.dp, 24.dp, 40.dp)
            val params = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            params.gravity = Gravity.BOTTOM
            params.setMargins(20.dp, 0, 20.dp, 48.dp)
            layoutParams = params
            setOnClickListener {}
        }

        card.addView(buildHeader())
        card.addView(buildCoreView())
        card.addView(buildStatusText())
        card.addView(buildTranscriptText())

        root.addView(card)
        setContentView(root)

        card.translationY = 400f
        card.alpha = 0f
        card.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(350)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun buildHeader(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity     = Gravity.CENTER_VERTICAL
            val params  = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.bottomMargin = 8.dp
            layoutParams = params
        }

        val nameLabel = TextView(this).apply {
            text      = "GIDEON"
            textSize  = 14f
            setTextColor(Color.parseColor("#2563EB"))
            typeface  = android.graphics.Typeface.DEFAULT_BOLD
            letterSpacing = 0.2f
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }

        val closeBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.parseColor("#475569"))
            background   = null
            layoutParams = LinearLayout.LayoutParams(32.dp, 32.dp)
            setOnClickListener { dismissOverlay() }
        }

        row.addView(nameLabel)
        row.addView(closeBtn)
        return row
    }

    private fun buildCoreView(): GideonCoreView {
        coreView = GideonCoreView(this).apply {
            val params = LinearLayout.LayoutParams(240.dp, 240.dp)
            params.gravity      = Gravity.CENTER_HORIZONTAL
            params.bottomMargin = 8.dp
            layoutParams        = params
            state = CoreState.DORMANT
        }
        return coreView
    }

    private fun buildStatusText(): TextView {
        statusText = TextView(this).apply {
            text     = "Listening..."
            textSize = 13f
            // contrast fix: was #64748B (3.81:1 against this card's bg) — now 5.64:1
            setTextColor(Color.parseColor("#8494A8"))
            gravity  = Gravity.CENTER
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.topMargin    = 8.dp
            params.bottomMargin = 8.dp
            layoutParams = params
        }
        return statusText
    }

    private fun buildTranscriptText(): TextView {
        transcriptText = TextView(this).apply {
            text     = ""
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity  = Gravity.CENTER
            setLineSpacing(4f, 1f)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.topMargin = 4.dp
            layoutParams = params
        }
        return transcriptText
    }

    // ─── PUBLIC API (called by VoiceOverlayBridge) ────────────────
    fun setMode(mode: String) {
        currentMode = mode
        when (mode) {
            MODE_WAVE -> {
                statusText.text = "Hey!"
                statusText.setTextColor(Color.parseColor("#2563EB"))
                coreView.state = CoreState.LISTENING
            }
            MODE_LISTENING -> {
                statusText.text = "Listening..."
                statusText.setTextColor(Color.parseColor("#2563EB"))
                coreView.state = CoreState.LISTENING
            }
            MODE_THINKING -> {
                statusText.text = "Thinking..."
                statusText.setTextColor(Color.parseColor("#7C3AED"))
                coreView.state = CoreState.THINKING
            }
            MODE_SPEAKING -> {
                statusText.text = "Speaking..."
                statusText.setTextColor(Color.parseColor("#10B981"))
                coreView.state = CoreState.EXECUTING
            }
            MODE_IDLE -> {
                statusText.text = "Done"
                // contrast fix: was #64748B (3.81:1) — now 5.64:1
                statusText.setTextColor(Color.parseColor("#8494A8"))
                coreView.state = CoreState.DORMANT
            }
        }
    }

    fun setTranscript(text: String) {
        transcriptText.text = text
        transcriptText.setTextColor(Color.parseColor("#94A3B8"))
    }

    fun setResponse(text: String) {
        transcriptText.text = text
        transcriptText.setTextColor(Color.WHITE)
    }

    fun onAudioLevel(rmsDb: Float) {
        // Feeds the Core's Quantum Heart / Energy Halo layers directly —
        // pulse = communication, driven by real amplitude instead of a
        // canned playback-speed hack.
        val normalized = (rmsDb / 12f).coerceIn(0f, 1f)
        coreView.audioLevel = normalized
    }

    fun dismissOverlay() {
        card.animate()
            .translationY(500f)
            .alpha(0f)
            .setDuration(280)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction { finish() }
            .start()
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density).toInt()

    private val Float.dp: Float
        get() = (this * resources.displayMetrics.density)
}
