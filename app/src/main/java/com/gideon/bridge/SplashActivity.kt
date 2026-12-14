package com.gideon.bridge

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// ================================================================
// SPLASH — hosts GideonSplashView (the "Digital Consciousness" boot
// sequence) and layers the final beats on top once it signals
// SETTLED: a horizontal voice-detection scan, the audio waveform,
// then the "engraved" GIDEON reveal with a metallic shine sweep and
// a small glow-pulse under each letter, and the AI ASSISTANT subtitle.
// ================================================================
class SplashActivity : AppCompatActivity() {

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density + 0.5f).toInt()

    private var splashView: GideonSplashView? = null
    private var waveform: GideonWaveformView? = null
    private var sequence: AnimatorSet? = null
    private var navigated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must be called before super.onCreate() per the library's
        // required integration pattern. This hands control of the
        // system splash screen (the icon animation shown during raw
        // cold-start, before this method even started running) over
        // to this Activity so it dismisses cleanly once we're ready,
        // instead of potentially flickering.
        installSplashScreen()
        super.onCreate(savedInstanceState)

        try {
            window.statusBarColor = Color.BLACK
            window.navigationBarColor = Color.BLACK
        } catch (e: Exception) { e.printStackTrace() }

        try {
            build()
        } catch (e: Exception) {
            e.printStackTrace()
            try { setContentView(View(this).apply { setBackgroundColor(Color.BLACK) }) }
            catch (e2: Exception) { e2.printStackTrace() }
            goToMain()
            return
        }

        // hard safety-net — GideonSplashView's own sequence runs ~11.7s,
        // plus the overlay beats below; this is a generous ceiling that
        // never leaves the user stuck here if something stalls
        Handler(Looper.getMainLooper()).postDelayed({ goToMain() }, 17000)
    }

    private fun goToMain() {
        if (navigated || isFinishing || isDestroyed) return
        navigated = true
        try { sequence?.cancel() } catch (e: Exception) { e.printStackTrace() }
        try { splashView?.stop() } catch (e: Exception) { e.printStackTrace() }
        try { waveform?.stopSpeaking() } catch (e: Exception) { e.printStackTrace() }
        try {
            startActivity(Intent(this, MainActivity::class.java))
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        } catch (e: Exception) { e.printStackTrace() }
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        splashView?.stop()
        waveform?.stopSpeaking()
    }

    private fun build() {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = true
            setOnClickListener { goToMain() }
        }

        val gsv = GideonSplashView(this)
        splashView = gsv
        root.addView(gsv, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        val flash = View(this).apply {
            setBackgroundColor(Color.WHITE)
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(flash)

        // ── LOGO OVERLAY (hidden until SETTLED) ─────────────────
        val logoLayer = FrameLayout(this).apply {
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(logoLayer)

        // voice-detection scan — a thin line sweeping left to right,
        // right before the waveform appears
        val voiceScan = View(this).apply {
            setBackgroundColor(Color.parseColor("#9BC4FF"))
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(2.dp, 60.dp).apply {
                gravity = Gravity.CENTER; topMargin = 118.dp
            }
        }
        logoLayer.addView(voiceScan)

        val waveformView = GideonWaveformView(this).apply {
            scaleX = 1.4f; scaleY = 1.4f
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER; topMargin = 118.dp }
        }
        waveform = waveformView
        logoLayer.addView(waveformView)

        // bold chrome "GIDEON" with a metallic shine sweep
        val titleText = TextView(this).apply {
            text = "GIDEON"
            textSize = 40f
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.08f
            setTextColor(Color.parseColor("#D8DEE8"))
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER; topMargin = 168.dp }
        }
        logoLayer.addView(titleText)

        // small glow-pulse bar under the title — the scoped stand-in for
        // "small electric arcs travel beneath each letter": true per-
        // letter arcs need Canvas-drawn text with known glyph bounds,
        // which would mean giving up the reliability of a real TextView
        // for font rendering. One glow bar under the whole word reads
        // similarly without that tradeoff.
        val glowBar = View(this).apply {
            setBackgroundColor(Color.parseColor("#2563EB"))
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(180.dp, 2.dp).apply {
                gravity = Gravity.CENTER; topMargin = 200.dp
            }
        }
        logoLayer.addView(glowBar)

        // "— AI ASSISTANT —" matching the icon's spaced subtitle style
        val subtitleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER; topMargin = 226.dp }
        }
        fun dash() = View(this).apply {
            setBackgroundColor(Color.parseColor("#64A8FF"))
            layoutParams = LinearLayout.LayoutParams(14.dp, 1.dp).apply {
                gravity = Gravity.CENTER_VERTICAL; marginEnd = 8.dp; marginStart = 8.dp
            }
        }
        subtitleRow.addView(dash())
        subtitleRow.addView(TextView(this).apply {
            text = "AI ASSISTANT"
            textSize = 12f
            letterSpacing = 0.2f
            setTextColor(Color.parseColor("#64A8FF"))
        })
        subtitleRow.addView(dash())
        logoLayer.addView(subtitleRow)

        setContentView(root)

        gsv.onPhaseChanged = { phase ->
            when (phase) {
                GideonSplashView.Phase.IGNITION -> flashOnce(flash)
                GideonSplashView.Phase.SETTLED -> revealLogo(
                    logoLayer, voiceScan, waveformView, titleText, glowBar, subtitleRow
                )
                else -> { /* no-op for other phases */ }
            }
        }

        gsv.post { gsv.start() }
    }

    private fun flashOnce(flash: View) {
        ObjectAnimator.ofFloat(flash, View.ALPHA, 0f, 0.8f, 0f).apply {
            duration = 420
            start()
        }
    }

    /** Metallic shine sweep — a bright diagonal band moving across the text once, via a shader matrix animation. */
    private fun applyShineSweep(textView: TextView, delay: Long) {
        val sweepWidth = 260.dp.toFloat()
        val shineWidth = 70.dp.toFloat()
        val shader = LinearGradient(
            -shineWidth, 0f, 0f, 0f,
            intArrayOf(0x00FFFFFF, 0x99FFFFFF.toInt(), 0x00FFFFFF),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        textView.paint.shader = shader
        val matrix = Matrix()
        ValueAnimator.ofFloat(0f, sweepWidth + shineWidth).apply {
            duration = 900
            startDelay = delay
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                matrix.setTranslate(it.animatedValue as Float, 0f)
                shader.setLocalMatrix(matrix)
                textView.invalidate()
            }
        }.start()
    }

    private fun revealLogo(
        logoLayer: View,
        voiceScan: View,
        waveformView: GideonWaveformView,
        titleText: TextView,
        glowBar: View,
        subtitleRow: View
    ) {
        val animators = mutableListOf<Animator>()

        animators += ObjectAnimator.ofFloat(logoLayer, View.ALPHA, 0f, 1f).apply { duration = 300 }

        // voice-detection scan sweeps left to right first
        voiceScan.translationX = -90.dp.toFloat()
        animators += ObjectAnimator.ofFloat(voiceScan, View.ALPHA, 0f, 1f, 1f, 0f).apply { duration = 500 }
        animators += ObjectAnimator.ofFloat(voiceScan, View.TRANSLATION_X, -90.dp.toFloat(), 90.dp.toFloat()).apply {
            duration = 500; interpolator = DecelerateInterpolator()
        }

        // then the waveform pulses to life
        animators += ObjectAnimator.ofFloat(waveformView, View.ALPHA, 0f, 1f).apply { duration = 300; startDelay = 450 }
        waveformView.postDelayed({
            try { waveformView.startSpeaking() } catch (e: Exception) { e.printStackTrace() }
        }, 450)

        // title fades/rises in — "engraved," not just faded — then gets
        // its metallic shine sweep and glow bar
        animators += ObjectAnimator.ofFloat(titleText, View.ALPHA, 0f, 1f).apply { duration = 450; startDelay = 750 }
        animators += ObjectAnimator.ofFloat(titleText, View.TRANSLATION_Y, 10f, 0f).apply {
            duration = 450; startDelay = 750; interpolator = DecelerateInterpolator()
        }
        titleText.translationY = 10f
        applyShineSweep(titleText, delay = 1100)

        animators += ObjectAnimator.ofFloat(glowBar, View.ALPHA, 0f, 0.9f, 0.3f).apply { duration = 500; startDelay = 900 }
        animators += ObjectAnimator.ofFloat(glowBar, View.SCALE_X, 0f, 1f).apply {
            duration = 500; startDelay = 900; interpolator = DecelerateInterpolator()
        }

        animators += ObjectAnimator.ofFloat(subtitleRow, View.ALPHA, 0f, 1f).apply { duration = 400; startDelay = 1400 }

        sequence = AnimatorSet().apply {
            playTogether(animators)
            start()
        }

        // hold after everything settles, then navigate
        Handler(Looper.getMainLooper()).postDelayed({ goToMain() }, 2900)
    }
}
