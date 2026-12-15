package com.gideon.bridge

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.transition.ChangeBounds
import android.transition.TransitionManager
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintSet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ─── STATE ────────────────────────────────────────────────────────
// idleAnimator/orbPulseAnimator removed — GideonCoreView (Phase One)
// drives its own animation loop internally via its own ValueAnimator
// clock, so the orb no longer needs external ValueAnimators scaling
// separate ring/glow/core Views in lockstep.
internal var isVoiceMode = true
internal var statusDotAnimator: ValueAnimator? = null
internal var orbTypingModeActive = false

private const val VOICE_ORB_MIN_SIZE_DP = 160

private fun MainActivity.installVoiceOrbSizeListener() {
    val root = binding.mainContent
    val listenerTagKey = R.id.mainContent
    if (root.getTag(listenerTagKey) is View.OnLayoutChangeListener) return

    val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (isVoiceMode) applyResponsiveVoiceOrbSize()
    }
    root.setTag(listenerTagKey, listener)
    root.addOnLayoutChangeListener(listener)
}

private fun MainActivity.calculateResponsiveVoiceOrbSize(): Int? {
    val root = binding.mainContent
    val status = binding.statusDot
    val controls = binding.voiceControls
    if (root.height <= 0 || status.height <= 0 || controls.height <= 0) return null

    val density = resources.displayMetrics.density
    val availablePx = controls.top - status.bottom
    if (availablePx <= 0) return 1

    fun occupiedHeight(view: View): Int {
        val margins = view.layoutParams as? android.view.ViewGroup.MarginLayoutParams
        return view.height + (margins?.topMargin ?: 0) + (margins?.bottomMargin ?: 0)
    }

    val responseMinimumPx = (72 * density + 0.5f).toInt()
    val responseHeightWithMargins = maxOf(
        occupiedHeight(binding.responseCard),
        responseMinimumPx +
            ((binding.responseCard.layoutParams as? android.view.ViewGroup.MarginLayoutParams)
                ?.let { it.topMargin + it.bottomMargin } ?: 0)
    )
    val reservedPx = occupiedHeight(binding.orbSubtitle) +
        occupiedHeight(binding.orbStatusHint) +
        occupiedHeight(binding.orbTitleText) +
        responseHeightWithMargins

    val availableOrbPx = availablePx - reservedPx
    val preferredMinimumPx = (VOICE_ORB_MIN_SIZE_DP * density + 0.5f).toInt()
    val desiredSizePx = when {
        availableOrbPx >= 280.dp -> 280.dp
        availableOrbPx >= preferredMinimumPx -> availableOrbPx
        else -> availableOrbPx.coerceAtLeast(1)
    }

    return desiredSizePx
}

private fun MainActivity.applyResponsiveVoiceOrbSize() {
    val size = calculateResponsiveVoiceOrbSize() ?: return
    val root = binding.mainContent
    if (binding.orbContainer.layoutParams.width == size &&
        binding.orbContainer.layoutParams.height == size) return
    val orbShape = ConstraintSet().apply { clone(root) }
    orbShape.constrainWidth(R.id.orbContainer, size)
    orbShape.constrainHeight(R.id.orbContainer, size)
    orbShape.applyTo(binding.mainContent)
}


// ─── ORB SETUP ────────────────────────────────────────────────────
internal fun MainActivity.setupOrb() {
    val isDark = isDarkTheme
    val p = GideonTheme.palette(isDark)

    // ── HEADER REMOVED ────────────────────────────────────────────
    // The topBar/headerDivider glass treatment from an earlier pass
    // no longer applies — there's no bar container anymore. statusDot
    // /roomTitle/statusText are now small floating elements directly
    // on the living background (see activity_main.xml), styled
    // individually below rather than as a bar.

    // status dot: was static — a fixed dot claiming "online" without
    // ever moving reads as decoration, not presence. A slow breathing
    // pulse (Principle One: "if something does not move, there must
    // be a reason") makes it read as alive/listening for work instead
    // of a painted-on indicator.
    statusDotAnimator?.cancel()
    statusDotAnimator = ValueAnimator.ofFloat(0.45f, 1f, 0.45f).apply {
        duration = 1800
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener { anim -> binding.statusDot.alpha = anim.animatedValue as Float }
        start()
    }

    val bgColors     = if (isDark) intArrayOf(
        Color.parseColor("#060D18"), Color.parseColor("#081525"), Color.parseColor("#050B14")
    ) else intArrayOf(
        Color.parseColor("#EFF6FF"), Color.parseColor("#DBEAFE"), Color.parseColor("#EFF6FF")
    )

    // Phase One: ring1-3/orbGlow/orbCore GradientDrawable wiring is
    // gone — GideonCoreView (binding.gideonCore) draws all six Core
    // layers itself and owns its own emotional-state color language,
    // independent of light/dark theme. Just make sure it starts
    // dormant.
    binding.gideonCore.state = CoreState.DORMANT
    // Phase Two: GideonLivingBackground draws fog/stars/streams *on
    // top of* this gradient (View.background paints first, onDraw
    // paints after) — the static gradient is still the base fill,
    // the living layers are the atmosphere on top of it. (3D starfield
    // attempt reverted — see GideonLivingBackground.kt for why.)
    binding.livingBackground.state = CoreState.DORMANT
    binding.livingBackground.background = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM, bgColors
    )
    binding.micGlow.background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        colors = intArrayOf(p.bubbleUserStart, p.bubbleUserEnd)
        gradientType = GradientDrawable.RADIAL_GRADIENT; gradientRadius = 100f
    }

    // ── GLASSMORPHISM response card ───────────────────────────────
    binding.responseCard.background = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        colors = if (isDark) intArrayOf(
            Color.parseColor("#CC0C1A2E"),
            Color.parseColor("#BB0A1628")
        ) else intArrayOf(
            Color.parseColor("#EEFFFFFF"),
            Color.parseColor("#CCF0F6FF")
        )
        orientation = GradientDrawable.Orientation.TOP_BOTTOM
        setStroke(1,
            if (isDark) Color.parseColor("#552563EB") else Color.parseColor("#662563EB")
        )
        cornerRadius = GideonTheme.Radius.xxl.dp
    }
    binding.responseCard.elevation = GideonTheme.Elevation.card

    binding.responseText.setTextColor(p.textSecondary)
    binding.inputBar.background = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(p.surface)
        setStroke(1, if (isDark) p.surfaceBorder else Color.parseColor("#93C5FD"))
        cornerRadius = GideonTheme.Radius.xxl.dp + 4.dp
    }
    binding.inputBar.elevation = GideonTheme.Elevation.bubble
    binding.inputText.setTextColor(p.textPrimary)
    binding.inputText.setHintTextColor(
        if (isDark) Color.parseColor("#2A4A6A") else Color.parseColor("#93C5FD")
    )
    try {
        binding.chatInputText.setTextColor(p.textPrimary)
        binding.chatInputText.setHintTextColor(p.textTertiary)
    } catch (e: Exception) { e.printStackTrace() }

    binding.roomTitle.setTextColor(p.accent)
    binding.statusText.setTextColor(
        // contrast fix: was #64748B/#0C1A2E (3.67:1) and #60A5FA/#EFF6FF
        // (2.34:1) — both failed WCAG AA (4.5:1) for normal text.
        if (isDark) Color.parseColor("#8494A8") else Color.parseColor("#1D4ED8")
    )
    try {
        binding.orbTitleText.setTextColor(p.accent)
        binding.orbStatusHint.setTextColor(
            // contrast fix: was #2A4A6A/#0C1A2E (1.9:1) and #60A5FA/#EFF6FF
            // (2.34:1) — this text ("Listening...", "Speaking...") was
            // nearly invisible against its background in both themes.
            if (isDark) Color.parseColor("#7FA8D9") else Color.parseColor("#1D4ED8")
        )
    } catch (e: Exception) { e.printStackTrace() }

    // Drawer and topBar theming removed along with those views
    // themselves — no drawer, no bar anymore. The floating icons that
    // replaced them get themed here instead.
    try {
        binding.settingsButton.setColorFilter(p.accent)
        binding.moreButton.setColorFilter(p.textTertiary)
        binding.roomTitle.setTextColor(p.accent)
        binding.statusText.setTextColor(p.textTertiary)
    } catch (e: Exception) { e.printStackTrace() }

    startIdleAnimation()
}

// ─── ANIMATIONS ───────────────────────────────────────────────────
// Phase One: these four functions are kept as the stable call sites
// every other file already uses (MainActivity.kt, MainActivityVoice
// .kt, MainActivityChat.kt) — but the bodies now just tell
// GideonCoreView which emotional state to be. All the actual motion
// (breathing, pulse, rotation, ripple, fragmentation) lives inside
// GideonCoreView's own draw loop, so nothing here manually drives
// ValueAnimators or touches individual ring/glow views anymore.
internal fun MainActivity.startIdleAnimation() {
    binding.gideonCore.state = CoreState.DORMANT
    binding.livingBackground.state = CoreState.DORMANT
}

internal fun MainActivity.startListeningAnimation() {
    binding.gideonCore.state = CoreState.LISTENING
    binding.livingBackground.state = CoreState.LISTENING
}

internal fun MainActivity.startThinkingAnimation() {
    binding.gideonCore.state = CoreState.THINKING
    binding.livingBackground.state = CoreState.THINKING
}

internal fun MainActivity.startSpeakingAnimation() {
    binding.gideonCore.state = CoreState.EXECUTING
    binding.livingBackground.state = CoreState.EXECUTING
}

// ─── STATUS ───────────────────────────────────────────────────────
internal fun MainActivity.setStatus(statusStr: String) {
    try {
        binding.statusText.text = statusStr
        val isDark = isDarkTheme
        binding.statusText.setTextColor(when {
            // contrast fix: these 4 colors were fixed regardless of theme,
            // so each failed WCAG AA (4.5:1) in whichever theme it wasn't
            // tuned for (Listening/Thinking failed in dark, Speaking/
            // Offline failed in light). Now theme-aware, all >=4.5:1.
            statusStr.contains("Listen") -> Color.parseColor(if (isDark) "#5B8FF9" else "#2563EB")
            statusStr.contains("Think")  -> Color.parseColor(if (isDark) "#A78BFA" else "#7C3AED")
            statusStr.contains("Speak")  -> Color.parseColor(if (isDark) "#059669" else "#047857")
            statusStr.contains("Offline") -> Color.parseColor(if (isDark) "#EF4444" else "#B91C1C")
            else -> Color.parseColor(if (isDark) "#8494A8" else "#1D4ED8")
        })
    } catch (e: Exception) { e.printStackTrace() }
    try {
        binding.orbStatusHint.text = when {
            statusStr.contains("Listen")    -> "Listening..."
            statusStr.contains("Think")     -> "Processing..."
            statusStr.contains("Speak")     -> "Speaking..."
            statusStr.contains("Offline")   -> "No internet connection"
            statusStr.contains("Reconnect") -> "Reconnecting..."
            else -> "Tap the mic to speak"
        }
    } catch (e: Exception) { e.printStackTrace() }
}

// ─── RESPONSE CARD ────────────────────────────────────────────────
// Types itself out word-by-word, then holds and auto-fades — the
// ephemeral typewriter effect belongs here now, not chat mode (per
// explicit correction: chat mode stays fully persistent, only voice
// mode's single reused response card behaves this way). Reuses the
// exact same word-reveal technique already proven in
// addMessageStreaming (escape \*/## before reveal, capped total
// reveal time so long replies don't sit unformatted for 8+ seconds)
// rather than reinventing it with different bugs.
private var responseFadeHandler: Handler? = null

internal fun MainActivity.showResponse(message: String) {
    try {
        responseFadeHandler?.removeCallbacksAndMessages(null)
        binding.responseContainer.removeAllViews()
        binding.responseCard.visibility = View.VISIBLE
        binding.responseCard.alpha = 0f; binding.responseCard.translationY = 60f
        binding.responseCard.animate()
            .alpha(1f).translationY(0f).setDuration(250)
            .setInterpolator(DecelerateInterpolator()).start()

        if (message.isBlank()) return

        val placeholder = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor(if (isDarkTheme) "#C8D6E8" else "#334155"))
            setLineSpacing(4f, 1f)
        }
        binding.responseContainer.addView(placeholder)

        val cleanMessage = message.replace("\\*", "×").replace(Regex("#{2,3}\\s*"), "")
        val words = cleanMessage.split(" ")
        val handler = Handler(Looper.getMainLooper())
        responseFadeHandler = handler
        val sb = StringBuilder()
        val maxTotalMs = 1400L
        val delay = (maxTotalMs / words.size.coerceAtLeast(1)).coerceIn(4L, 28L)

        words.forEachIndexed { index, word ->
            handler.postDelayed({
                sb.append(if (index == 0) word else " $word")
                try { placeholder.text = sb.toString() } catch (e: Exception) { e.printStackTrace() }
            }, index * delay)
        }

        handler.postDelayed({
            try {
                binding.responseContainer.removeAllViews()
                renderFormattedText(message, binding.responseContainer)
            } catch (e: Exception) { e.printStackTrace() }

            // Code blocks and math need time to load (MathJax is
            // network-fetched, can be slow) and time to actually be
            // read/copied — auto-hiding on a fixed timer regardless
            // could fade the response out before a slow-loading
            // formula ever finishes rendering, making it look like
            // math "never worked" when it just didn't have time.
            // Only plain-text replies auto-hide now; code/math stay
            // until the next response replaces them or the user
            // dismisses manually.
            val hasCodeOrMath = message.contains("```") || containsLatex(message)
            if (!hasCodeOrMath) {
                val holdMs = (2200 + message.length * 25L).coerceIn(3000L, 7000L)
                handler.postDelayed({ hideResponse() }, holdMs)
            }
        }, words.size * delay + 120L)
    } catch (e: Exception) { e.printStackTrace() }
}

internal fun MainActivity.hideResponse() {
    responseFadeHandler?.removeCallbacksAndMessages(null)
    try {
        binding.responseCard.animate()
            .alpha(0f).translationY(40f).setDuration(180)
            .withEndAction { binding.responseCard.visibility = View.INVISIBLE }
            .start()
    } catch (e: Exception) { e.printStackTrace() }
}

// ─── APPLY THEME ──────────────────────────────────────────────────
internal fun MainActivity.applyTheme(animated: Boolean) {
    setupOrb()
    // bug fix: theme toggle never refreshed the voice/chat tab colors,
    // so the inactive tab stayed at its pre-toggle color until the
    // user happened to switch tabs
    updateViewMode(isVoiceMode, animate = false)
    window.statusBarColor = if (isDarkTheme)
        Color.parseColor("#0D1B2E") else Color.parseColor("#EFF6FF")
}

internal fun MainActivity.applyThemeColors(bg: Int, header: Int, divider: Int) {
    applyTheme(false)
}

internal fun MainActivity.setupThemeToggle() { }

// Fixes the drawer opening as one instant flat panel — Principle Two
// ("information should feel born rather than rendered"). The four nav
// rows start invisible/offset and stagger in with a short delay each
// once the drawer is actually open, instead of the whole list just
// being there the moment the panel finishes sliding.
// setupDrawerAnimations() removed — no drawer exists anymore, this
// entire function (staggered row entrance on drawer open) has nothing
// left to animate.

// ─── VIEW SWITCHER ────────────────────────────────────────────────
internal fun MainActivity.setupViewSwitcher() {
    updateViewMode(isVoiceMode, animate = false)

    // Phase Three: the "Voice" / "Chat" text tabs are gone — the Core
    // itself is the toggle now. Tap it (hero or badge, either shape)
    // and it morphs to the other. One control instead of a button
    // dedicated to announcing which mode you're "in."
    binding.orbContainer.setOnClickListener {
        // Reverted: tapping the orb in voice mode was wired to trigger
        // the mic (performClick on micButton), which meant there was
        // no way left to reach chat mode from the hero orb at all —
        // the toggle only ever fired in the badge->hero direction.
        // Back to a plain toggle; merging listening into this same tap
        // is a Phase Four job once everything else consolidates, not
        // something to bolt on here and break navigation in the
        // meantime.
        updateViewMode(!isVoiceMode, animate = true)
    }

    // voice mode keyboard toggle — retired its old behavior (toggling
    // a separate inline mini text-input while staying in voice mode)
    // in favor of a full switch to chat mode, per explicit request.
    // Chat mode is strictly more capable now (router, capability
    // highlights, workspace cards) than that old mini-input ever was,
    // so there's no real loss here. The old inputBar/inputText/btnSend
    // wiring elsewhere in this file is left in place but now dormant —
    // harmless, not worth the risk of chasing down and deleting.
    binding.keyboardToggle.setOnClickListener {
        updateViewMode(false, animate = true)
    }

    // voice mode send button
    binding.btnSend.setOnClickListener {
        val text = binding.inputText.text.toString().trim()
        if (text.isNotEmpty()) {
            viewModel.stopSilently()
            binding.inputText.text.clear()
            handleUserMessage(text)
            binding.inputBar.animate().alpha(0f).setDuration(150)
                .withEndAction { binding.inputBar.visibility = View.GONE }.start()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE)
                    as android.view.inputmethod.InputMethodManager
            imm.hideSoftInputFromWindow(binding.inputText.windowToken, 0)
        }
    }
    binding.inputText.setOnEditorActionListener { _, actionId, _ ->
        if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
            binding.btnSend.performClick(); true
        } else false
    }

    // chat mode send
    try {
        binding.chatBtnSend.setOnClickListener {
            val text = binding.chatInputText.text.toString().trim()
            if (text.isNotEmpty()) {
                viewModel.stopSilently()
                binding.chatInputText.text.clear()
                // Send animation: hold the routed capability highlight
                // briefly rather than clearing it instantly on send —
                // reads as "Gideon picked this up" instead of the
                // highlight just vanishing. thinkingIntensity itself is
                // already set for real from text length inside
                // handleUserMessage() (Phase Five) — not duplicated here.
                Handler(Looper.getMainLooper()).postDelayed({
                    setOrbTypingMode(false)
                }, 900)
                handleUserMessage(text)
            }
        }
        binding.chatInputText.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                binding.chatBtnSend.performClick(); true
            } else false
        }
        binding.chatInputText.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val text = s?.toString().orEmpty()
                setOrbTypingMode(text.isNotEmpty())
                binding.gideonCore.activeCapabilities = routeCapabilities(text)
                morphSendButton(text.isNotEmpty())
            }
        })
        binding.chatInputText.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && binding.chatInputText.text.isNullOrEmpty()) {
                setOrbTypingMode(false)
            }
        }
    } catch (e: Exception) { e.printStackTrace() }

    // chat mode mic
    try {
        binding.chatMicButton.setOnClickListener {
            hapticMedium()
            WakeWordService.stop(this)
            isAssistantActive = true; isContinuousMode = false
            setStatus("Listening..."); startListeningAnimation()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                try {
                    speechRecognizer.startListening(speechIntent)
                } catch (e: Exception) {
                    setStatus("Online"); isAssistantActive = false
                    startIdleAnimation(); restartWakeWord()
                }
            }, 300)
        }
    } catch (e: Exception) { e.printStackTrace() }

    // history button
    binding.chatHistoryButton.setOnClickListener {
        startActivity(android.content.Intent(this, ChatHistoryActivity::class.java))
        overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right)
    }
}

internal fun MainActivity.updateViewMode(voiceMode: Boolean, animate: Boolean) {
    val modeChanged = isVoiceMode != voiceMode
    isVoiceMode = voiceMode
    orbTypingModeActive = false // switching modes always wins over any lingering typing-size state

    // Mode-toggle pair removed (see activity_main.xml/MainActivityChat.kt
    // comments — replaced by repurposing keyboardToggle + a single
    // icon inside chatInputBar, after the floating pair turned out to
    // visually fuse with chatInputBar's identical background).

    // Phase Three: "There is only one interface. The intelligence
    // changes shape." The Core used to be torn down (visibility =
    // GONE) whenever chat mode opened, and rebuilt from scratch in
    // setupVoiceModeContent() when voice mode came back — two
    // screens hard-swapping. It's now one persistent GideonCoreView
    // instance that morphs between a full-size hero (voice mode) and
    // a small living status badge next to the top bar (chat mode),
    // and it keeps reflecting whatever cognitive state Gideon is
    // actually in the entire time — including while chat is open.
    installVoiceOrbSizeListener()

    try {
        if (animate && modeChanged) {
            TransitionManager.beginDelayedTransition(binding.mainContent, ChangeBounds().apply {
                duration = 320
                interpolator = DecelerateInterpolator()
            })
        }
        val orbShape = ConstraintSet().apply { clone(binding.mainContent) }
        if (voiceMode) {
            val responsiveSize = calculateResponsiveVoiceOrbSize() ?: 280.dp
            orbShape.constrainWidth(R.id.orbContainer, responsiveSize)
            orbShape.constrainHeight(R.id.orbContainer, responsiveSize)
            orbShape.clear(R.id.orbContainer, ConstraintSet.END)
            orbShape.connect(R.id.orbContainer, ConstraintSet.TOP, R.id.statusDot, ConstraintSet.BOTTOM)
            orbShape.connect(R.id.orbContainer, ConstraintSet.BOTTOM, R.id.orbSubtitle, ConstraintSet.TOP)
            orbShape.connect(R.id.orbContainer, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
            orbShape.connect(R.id.orbContainer, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
            binding.orbIcon.visibility = View.VISIBLE
        } else {
            orbShape.constrainWidth(R.id.orbContainer, 48.dp)
            orbShape.constrainHeight(R.id.orbContainer, 48.dp)
            orbShape.clear(R.id.orbContainer, ConstraintSet.BOTTOM)
            orbShape.clear(R.id.orbContainer, ConstraintSet.START)
            orbShape.connect(R.id.orbContainer, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP, 44.dp)
            orbShape.connect(R.id.orbContainer, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END, 16.dp)
            // badge is too small to also host the app-icon overlay —
            // the glowing Core alone reads as a living status pill
            binding.orbIcon.visibility = View.GONE
        }
        orbShape.applyTo(binding.mainContent)
    } catch (e: Exception) { e.printStackTrace() }

    binding.orbContainer.visibility = View.VISIBLE // always present now — it resizes, never disappears

    if (voiceMode) {
        binding.chatViewContainer.visibility = View.GONE
        binding.chatInputBar.visibility = View.GONE
        binding.voiceControls.visibility = View.VISIBLE
        binding.inputBar.visibility = View.GONE
        try { binding.orbSubtitle.visibility = View.VISIBLE } catch (e: Exception) {}
        binding.orbBadgeHint.animate().cancel()
        binding.orbBadgeHint.alpha = 0f
        binding.orbBadgeHint.visibility = View.GONE
        setupVoiceModeContent()
        binding.mainContent.post { if (isVoiceMode) applyResponsiveVoiceOrbSize() }
    } else {
        binding.responseCard.visibility = View.INVISIBLE
        binding.voiceControls.visibility = View.GONE
        binding.inputBar.visibility = View.GONE
        binding.chatViewContainer.visibility = View.VISIBLE
        binding.chatInputBar.visibility = View.VISIBLE
        try { binding.orbSubtitle.visibility = View.GONE } catch (e: Exception) {}
        if (modeChanged) showOrbBadgeHint()
        updateFollowUpPlaceholder()
        try {
            binding.chatScroll.post { binding.chatScroll.fullScroll(View.FOCUS_DOWN) }
        } catch (e: Exception) { e.printStackTrace() }
    }
}

// Grows the badge from 48dp to a size big enough for the capability
// map's labels to actually render (that gate is width > 180dp) while
// the person is typing, shrinks back once they stop. Only meaningful
// in chat mode — voice mode's hero is already 280dp, nothing to grow
// toward. Reuses the exact same anchors as the badge (top-right,
// same TOP/END connections) so it grows in place rather than jumping
// to a new position.
internal fun MainActivity.setOrbTypingMode(active: Boolean) {
    if (isVoiceMode || active == orbTypingModeActive) return
    orbTypingModeActive = active
    try {
        TransitionManager.beginDelayedTransition(binding.mainContent, ChangeBounds().apply {
            duration = 260
            interpolator = DecelerateInterpolator()
        })
        val orbShape = ConstraintSet().apply { clone(binding.mainContent) }
        val size = if (active) 190.dp else 48.dp
        orbShape.constrainWidth(R.id.orbContainer, size)
        orbShape.constrainHeight(R.id.orbContainer, size)
        orbShape.applyTo(binding.mainContent)
    } catch (e: Exception) { e.printStackTrace() }
    if (!active) binding.gideonCore.activeCapabilities = emptySet()
}

// "No Send button until text exists" (from the spec) — but rather
// than hiding it outright, it rests as a dim Gideon glyph and morphs
// into the real send icon once there's something to send. Nothing
// snaps instantly; scale+fade, same motion language as everything
// else in this app.
private var sendButtonIsGlyph = true

internal fun MainActivity.morphSendButton(hasText: Boolean) {
    if (hasText == !sendButtonIsGlyph) return // already in the right state
    sendButtonIsGlyph = !hasText
    val btn = binding.chatBtnSend
    btn.animate().cancel()
    btn.animate()
        .scaleX(0.7f).scaleY(0.7f).alpha(0f)
        .setDuration(110)
        .withEndAction {
            try {
                if (hasText) {
                    btn.setImageResource(R.drawable.ic_send)
                    btn.scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
                } else {
                    btn.setImageResource(R.drawable.gideon_icon)
                    btn.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                }
            } catch (e: Exception) { e.printStackTrace() }
            btn.animate()
                .scaleX(1f).scaleY(1f).alpha(if (hasText) 1f else 0.4f)
                .setDuration(160)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.2f))
                .start()
        }
        .start()
}

// Fades "Tap to talk" in next to the badge, holds briefly, fades back
// out on its own — a one-time-per-switch nudge rather than a
// permanent label competing with the badge for attention.
internal fun MainActivity.showOrbBadgeHint() {
    binding.orbBadgeHint.animate().cancel()
    binding.orbBadgeHint.visibility = View.VISIBLE
    binding.orbBadgeHint.alpha = 0f
    binding.orbBadgeHint.animate()
        .alpha(1f)
        .setStartDelay(150) // let the badge finish morphing in first
        .setDuration(250)
        .withEndAction {
            binding.orbBadgeHint.animate()
                .alpha(0f)
                .setStartDelay(2200)
                .setDuration(400)
                .withEndAction { binding.orbBadgeHint.visibility = View.GONE }
                .start()
        }
        .start()
}

// ─── VOICE MODE CONTENT (fills empty space) ───────────────────────
internal fun MainActivity.setupVoiceModeContent() {
    try {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val tips = listOf(
            "Say \"Hey Gideon\" to activate hands-free",
            "Ask me anything. I'm always learning.",
            "Try: \"Open WhatsApp\" or \"Check battery\"",
            "I can read your screen and help navigate",
            "Say \"Focus mode\" to block distractions",
            "Try: \"Set an alarm for 7am\"",
            "Ask me to explain anything step by step",
            "Try: \"What is the weather today?\"",
        )
        binding.orbStatusHint.text = tips[hour % tips.size]
        binding.orbStatusHint.alpha = 0f
        binding.orbStatusHint.animate().alpha(1f).setDuration(600).setStartDelay(500).start()
    } catch (e: Exception) { e.printStackTrace() }
}

// ─── WELCOME CARD (chat mode) ─────────────────────────────────────
internal fun MainActivity.addWelcomeChatCard(name: String, greeting: String) {
    try {
        val p = GideonTheme.palette(isDarkTheme)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(GideonTheme.Spacing.xl.dp, GideonTheme.Spacing.xl.dp, GideonTheme.Spacing.xl.dp, GideonTheme.Spacing.xl.dp)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(p.surfaceElevated)
                setStroke(1, p.surfaceBorder)
                cornerRadius = GideonTheme.Radius.xl.dp
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(GideonTheme.Spacing.md.dp, GideonTheme.Spacing.xxl.dp, GideonTheme.Spacing.md.dp, GideonTheme.Spacing.md.dp) }
            elevation = GideonTheme.Elevation.card
            alpha = 0f
            scaleX = 0.97f
            scaleY = 0.97f
        }

        card.addView(TextView(this).apply {
            text = "GIDEON"; textSize = GideonTheme.Type.label
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.accent)
            letterSpacing = 0.2f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = GideonTheme.Spacing.md.dp - 2.dp }
        })

        card.addView(TextView(this).apply {
            text = "$greeting, $name."; textSize = GideonTheme.Type.title
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.textPrimary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = GideonTheme.Spacing.sm.dp }
        })

        card.addView(TextView(this).apply {
            text = "I'm Gideon, your AI assistant. Ready to help."
            textSize = GideonTheme.Type.body
            setTextColor(p.textSecondary)
            setLineSpacing(4f, 1f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = GideonTheme.Spacing.xl.dp }
        })

        card.addView(View(this).apply {
            setBackgroundColor(p.divider)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1
            ).apply { bottomMargin = GideonTheme.Spacing.lg.dp }
        })

        val chipCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        listOf(
            "💬  Ask me anything",
            "📱  Control your phone with voice",
            "📚  Help you study and learn",
            "🎯  Keep you focused and productive"
        ).forEach { chipText ->
            chipCol.addView(TextView(this).apply {
                text = chipText; textSize = GideonTheme.Type.body
                setTextColor(p.accentMuted)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = GideonTheme.Spacing.sm.dp - 1.dp }
            })
        }
        card.addView(chipCol)

        binding.chatContainer.addView(card)
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(360)
            .setInterpolator(android.view.animation.OvershootInterpolator(0.9f)).start()
    } catch (e: Exception) { e.printStackTrace() }
}

// ─── ADD MESSAGE ──────────────────────────────────────────────────
internal fun MainActivity.addMessage(
    message: String,
    isUser: Boolean,
    timestamp: Long = 0L,
    isError: Boolean = false
): TextView {

    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(
        if (timestamp > 0L) Date(timestamp) else Date()
    )

    val isTaskMessage = !isUser && !isError && (
        message.lowercase().startsWith("task added") ||
        message.lowercase().startsWith("task completed") ||
        (message.lowercase().startsWith("you have") && message.lowercase().contains("task"))
    )

    // voice mode: response card only
    if (isVoiceMode && !isUser && !isError) {
        showResponse(message)
        return TextView(this)
    }

    val screenWidth = resources.displayMetrics.widthPixels
    val p = GideonTheme.palette(isDarkTheme)

    val wrapper = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(
                if (isUser) GideonTheme.Spacing.xxxl.dp else GideonTheme.Spacing.sm.dp,
                GideonTheme.Spacing.xs.dp + 1.dp,
                if (isUser) GideonTheme.Spacing.sm.dp else GideonTheme.Spacing.sm.dp,
                GideonTheme.Spacing.xs.dp + 1.dp
            )
        }
    }

    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity     = if (isUser) Gravity.END else Gravity.START
        setPadding(0, 0, if (isUser) GideonTheme.Spacing.xs.dp else 0, 0)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    // Gideon avatar — shared builder (previously duplicated per-screen;
    // now includes the soft gradient ring matching the orb's identity)
    if (!isUser) {
        row.addView(GideonTheme.buildAvatar(this, isDarkTheme, isError))
    }

    var returnTextView: TextView? = null

    when {
        isUser -> {
            val tv = TextView(this).apply {
                setText(message); textSize = GideonTheme.Type.bodyLarge; setTextColor(Color.WHITE)
                setPadding(GideonTheme.Spacing.lg.dp, GideonTheme.Spacing.md.dp, GideonTheme.Spacing.lg.dp, GideonTheme.Spacing.md.dp)
                setMaxWidth((screenWidth * 0.72f).toInt())
                setLineSpacing(3f, 1f); typeface = Typeface.DEFAULT
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    colors = intArrayOf(p.bubbleUserStart, p.bubbleUserEnd)
                    orientation = GradientDrawable.Orientation.TL_BR
                    // tail on bottom-right (pointing to user)
                    cornerRadii = floatArrayOf(
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp,
                        GideonTheme.Radius.tail.dp, GideonTheme.Radius.tail.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp
                    )
                }
                elevation = GideonTheme.Elevation.bubble
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { gravity = Gravity.END }
                setOnLongClickListener { copyToClipboard(message); true }
            }
            row.addView(tv); returnTextView = tv
        }

        isError -> {
            val tv = TextView(this).apply {
                setText(message); textSize = GideonTheme.Type.body
                setTextColor(p.error)
                setPadding(GideonTheme.Spacing.lg.dp, GideonTheme.Spacing.md.dp, GideonTheme.Spacing.lg.dp, GideonTheme.Spacing.md.dp)
                setMaxWidth((screenWidth * 0.78f).toInt()); setLineSpacing(3f, 1f)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(p.errorBg)
                    setStroke(1, p.errorBorder)
                    cornerRadii = floatArrayOf(
                        GideonTheme.Radius.tail.dp, GideonTheme.Radius.tail.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp
                    )
                }
                elevation = GideonTheme.Elevation.bubble
                setOnLongClickListener { copyToClipboard(message); true }
            }
            row.addView(tv); returnTextView = tv
        }

        isTaskMessage -> {
            val tv = TextView(this).apply {
                setText("📋  $message"); textSize = GideonTheme.Type.body
                setTextColor(p.success)
                setPadding(GideonTheme.Spacing.lg.dp, GideonTheme.Spacing.md.dp + 2.dp, GideonTheme.Spacing.lg.dp, GideonTheme.Spacing.md.dp + 2.dp)
                setMaxWidth((screenWidth * 0.78f).toInt())
                setLineSpacing(4f, 1f); setTypeface(null, Typeface.BOLD)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(p.successBg)
                    setStroke(1, p.successBorder)
                    cornerRadii = floatArrayOf(
                        GideonTheme.Radius.tail.dp, GideonTheme.Radius.tail.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp
                    )
                }
                elevation = GideonTheme.Elevation.bubble
                setOnLongClickListener { copyToClipboard(message); true }
            }
            row.addView(tv); returnTextView = tv
        }

        else -> {
            // Gideon formatted card with tail on top-left
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    (screenWidth * 0.82f).toInt(),
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setPadding(GideonTheme.Spacing.md.dp + 2.dp, GideonTheme.Spacing.md.dp, GideonTheme.Spacing.md.dp + 2.dp, GideonTheme.Spacing.md.dp)
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        Color.argb(235, Color.red(p.bubbleGideonSurface), Color.green(p.bubbleGideonSurface), Color.blue(p.bubbleGideonSurface)),
                        Color.argb(190, Color.red(p.bubbleGideonSurface), Color.green(p.bubbleGideonSurface), Color.blue(p.bubbleGideonSurface))
                    )
                ).apply {
                    shape = GradientDrawable.RECTANGLE
                    setStroke(1, Color.argb(110, Color.red(p.accent), Color.green(p.accent), Color.blue(p.accent)))
                    // tail on top-left (near avatar)
                    cornerRadii = floatArrayOf(
                        GideonTheme.Radius.tail.dp, GideonTheme.Radius.tail.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp,
                        GideonTheme.Radius.lg.dp, GideonTheme.Radius.lg.dp
                    )
                }
                elevation = GideonTheme.Elevation.bubble
                setOnLongClickListener { copyToClipboard(message); true }
            }
            if (message.isNotBlank()) renderFormattedText(message, card)
            row.addView(card)
            val dummy = TextView(this).apply { visibility = View.GONE; tag = card }
            returnTextView = dummy
        }
    }

    wrapper.addView(row)
    wrapper.addView(TextView(this).apply {
        setText(timeStr); textSize = GideonTheme.Type.caption
        setTextColor(p.textTertiary)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = if (isUser) Gravity.END else Gravity.START
            setMargins(
                if (isUser) 0 else 52.dp, GideonTheme.Spacing.xs.dp - 1.dp,
                if (isUser) GideonTheme.Spacing.xs.dp else 0, GideonTheme.Spacing.sm.dp - 2.dp
            )
        }
    })

    // Entrance motion now reflects where each message actually comes
    // from, instead of both senders fading in identically at a fixed
    // spot — the thing that read as "messages just appear at the
    // bottom, doesn't make sense."
    //
    // User messages: you typed at the bottom input bar, so the bubble
    // visibly rises up from there — a bigger, more legible version of
    // the old barely-there 16dp nudge.
    //
    // Gideon's replies: the badge sits top-right in chat mode — that's
    // Gideon's actual on-screen presence. Replies arrive FROM that
    // direction (offset up and to the right) rather than materializing
    // from nowhere, and the badge itself pulses via the real
    // confidenceFlash signal (Phase Nine) at the exact moment the
    // bubble lands — a genuine synced signal, not two unrelated
    // animations that happen to run at the same time.
    wrapper.alpha = 0f
    wrapper.scaleX = 0.94f
    wrapper.scaleY = 0.94f
    wrapper.pivotX = if (isUser) wrapper.width.toFloat() else 0f
    if (isUser) {
        wrapper.translationY = 56f.dp
        wrapper.translationX = 0f
    } else {
        wrapper.translationY = -34f.dp
        wrapper.translationX = 44f.dp
        try { binding.gideonCore.confidenceFlash = 1f } catch (e: Exception) { e.printStackTrace() }
    }
    wrapper.animate()
        .alpha(1f).translationY(0f).translationX(0f).scaleX(1f).scaleY(1f)
        .setDuration(if (isUser) 240 else 320)
        .setInterpolator(android.view.animation.OvershootInterpolator(1.1f))
        .start()

    try {
        binding.chatContainer.addView(wrapper)
        binding.chatScroll.post { binding.chatScroll.fullScroll(View.FOCUS_DOWN) }
    } catch (e: Exception) { e.printStackTrace() }

    return returnTextView ?: TextView(this)
}

// ─── LATEX DETECTION ──────────────────────────────────────────────
// ─── LATEX DETECTION ──────────────────────────────────────────────
// FIXED (via backend dev report): previously matched ANY line
// containing a LaTeX command substring (\pi, \int, \frac, etc.)
// ANYWHERE in the line, with no $ or $$ delimiter required at all.
// The backend always wraps real math in $...$ or $$...$$ — a bare
// backslash command with no delimiter isn't deliberate math, it's a
// LaTeX command that leaked into an ordinary sentence. The old check
// sent that whole sentence, English words included, into the MathJax
// WebView, which ignores whitespace in math mode — rendering the
// entire line as one squished, italicized, unreadable blob.
//
// Now only genuinely delimited math — $$...$$ or $...$ — triggers
// the WebView. A stray bare \pi with no delimiter just falls through
// to the plain paragraph case, showing as literal text — a smaller,
// more tolerable degradation than hijacking a whole sentence.
private fun containsLatex(line: String): Boolean {
    val trimmed = line.trim()
    if (trimmed.startsWith("$$") && trimmed.endsWith("$$") && trimmed.length > 4) return true
    if (trimmed.startsWith("$") && trimmed.endsWith("$") &&
        !trimmed.startsWith("$$") && trimmed.length > 2) return true
    // an inline $...$ span ANYWHERE in the line (not just wrapping the
    // whole line) still counts as real, deliberately-delimited math —
    // e.g. "where $a$ is the coefficient" should still render $a$
    return mathSpanRegex.containsMatchIn(trimmed)
}

private val mathSpanRegex = Regex("\\$\\$[^$]+\\$\\$|\\$[^$]+\\$")

/**
 * Forces a line break before block-level markdown markers (##, ###,
 * ---, bullet dashes, numbered list items) whenever they appear mid-
 * line instead of already starting one. Deliberately conservative —
 * false positives here (splitting text that wasn't actually meant as
 * a list/heading) are far less damaging than the alternative of an
 * entire reply rendering as one unreadable paragraph with literal
 * "##"/"---" characters in it.
 */
private fun insertMissingLineBreaks(text: String): String {
    var result = text
    // headings: break before ## / ### when not already at line start
    result = Regex("(?<!^)(?<!\\n)(#{2,3} )").replace(result) { "\n${it.value}" }
    // horizontal divider
    result = Regex("(?<!^)(?<!\\n)(---)(?=\\s|$)").replace(result) { "\n${it.value}" }
    // bullet dash — requires a space then a letter/digit right after,
    // so "3-5 items" or a minus sign doesn't get mistaken for a bullet
    result = Regex("(?<!^)(?<!\\n)(- )(?=[A-Za-z0-9\\*`])").replace(result) { "\n${it.value}" }
    // numbered list item — requires the number to be followed by a
    // capital letter or bold marker, so decimals like "3.14" and mid-
    // sentence numbers don't get split
    result = Regex("(?<!^)(?<!\\n)(\\d{1,2}\\. )(?=[A-Z\\*])").replace(result) { "\n${it.value}" }
    return result
}

/**
 * Splits a line into its prose and math segments and renders each
 * with the right renderer, in order — instead of the old behavior of
 * shoving the ENTIRE line (prose included) into MathJax as one
 * math block, which typeset English sentences as if they were
 * mathematical notation. A line with no actual $...$ delimiters
 * (i.e. a raw backslash macro with no dollar wrapping at all) falls
 * back to treating the whole line as math, same as before — that
 * case genuinely has no prose to separate out.
 */
internal fun MainActivity.renderLineWithMath(line: String, container: LinearLayout, textBody: Int) {
    val matches = mathSpanRegex.findAll(line).toList()
    if (matches.isEmpty()) {
        container.addView(buildLatexView(line, isDarkTheme))
        return
    }
    var cursor = 0
    matches.forEach { m ->
        if (m.range.first > cursor) {
            val pre = line.substring(cursor, m.range.first).trim()
            if (pre.isNotBlank()) container.addView(buildInlineSpan(pre, textBody).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setLineSpacing(4f, 1f)
            })
        }
        container.addView(buildLatexView(m.value, isDarkTheme))
        cursor = m.range.last + 1
    }
    if (cursor < line.length) {
        val post = line.substring(cursor).trim()
        if (post.isNotBlank()) container.addView(buildInlineSpan(post, textBody).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setLineSpacing(4f, 1f)
        })
    }
}

// ─── LATEX WEBVIEW RENDERER ───────────────────────────────────────
internal fun MainActivity.buildLatexView(latexContent: String, isDark: Boolean): android.webkit.WebView {
    val bgColor     = if (isDark) "#0C1A2E" else "#FFFFFF"
    val textColor   = if (isDark) "#C8D6E8"  else "#334155"
    val borderColor = if (isDark) "#1E3A5F"  else "#BAE6FD"

    val cleaned = latexContent
        .removePrefix("\$\$").removeSuffix("\$\$")
        .removePrefix("\\[").removeSuffix("\\]")
        .removePrefix("\$").removeSuffix("\$").trim()

    val html = buildString {
        append("<!DOCTYPE html><html><head>")
        append("<meta charset=\"UTF-8\">")
        append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\">")
        append("<script>window.MathJax={tex:{inlineMath:[['\\$','\\$'],['\\\\(','\\\\)']],")
        append("displayMath:[['\\$\\$','\\$\\$'],['\\\\[','\\\\]']],packages:{'[+]':['ams']}},")
        append("options:{skipHtmlTags:['script','noscript','style','textarea','pre']},")
        append("startup:{ready(){MathJax.startup.defaultReady();")
        append("MathJax.startup.promise.then(()=>{")
        append("document.body.style.visibility='visible';")
        append("document.title='height:'+document.body.scrollHeight;")
        append("});}}};</script>")
        append("<script src=\"https://cdn.jsdelivr.net/npm/mathjax@3/es5/tex-mml-chtml.js\" async></script>")
        append("<style>")
        append("*{box-sizing:border-box;margin:0;padding:0;}")
        append("body{background:$bgColor;color:$textColor;font-size:14px;")
        append("padding:10px 12px;visibility:hidden;border-radius:8px;")
        append("border:1px solid $borderColor;overflow-x:auto;word-wrap:break-word;}")
        append(".math-block{display:block;text-align:center;padding:8px 0;overflow-x:auto;}")
        append("mjx-container{overflow-x:auto;max-width:100%;}")
        append("</style></head><body>")
        append("<div class=\"math-block\">\$\$")
        append(cleaned)
        append("\$\$</div></body></html>")
    }

    val webView = android.webkit.WebView(this).apply {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true
            loadWithOverviewMode = true; useWideViewPort = true
            setSupportZoom(false); builtInZoomControls = false
            cacheMode = android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            }
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 180.dp)
    }

    webView.webChromeClient = object : android.webkit.WebChromeClient() {
        override fun onReceivedTitle(view: android.webkit.WebView?, title: String?) {
            if (title != null && title.startsWith("height:")) {
                val h = title.removePrefix("height:").toIntOrNull() ?: 180
                val dpH = (h * resources.displayMetrics.density + 0.5f).toInt()
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    webView.layoutParams = (webView.layoutParams as LinearLayout.LayoutParams)
                        .also { it.height = dpH.coerceIn(60.dp, 400.dp) }
                    webView.requestLayout()
                }
            }
        }
    }
    webView.loadDataWithBaseURL("https://cdn.jsdelivr.net", html, "text/html", "UTF-8", null)
    return webView
}

// ─── FORMATTED TEXT RENDERER ──────────────────────────────────────
internal fun MainActivity.renderFormattedText(content: String, container: LinearLayout) {
    val textBody     = if (isDarkTheme) Color.parseColor("#C8D6E8") else Color.parseColor("#334155")
    val headingColor = accentBlue
    val subColor     = Color.parseColor("#38BDF8")
    val codeColor    = Color.parseColor("#06B6D4")
    val codeBg       = if (isDarkTheme) Color.parseColor("#060D18") else Color.parseColor("#F0F9FF")
    val codeBorder   = if (isDarkTheme) Color.parseColor("#1E3A5F") else Color.parseColor("#BAE6FD")
    val divColor     = if (isDarkTheme) Color.parseColor("#1E3A5F") else Color.parseColor("#BFDBFE")

    // model escapes multiplication as \* to avoid it being read as
    // markdown bold syntax, but nothing downstream ever converted it
    // back — it was showing literally as "\*" on screen. Using × here
    // rather than a bare * so it reads correctly and can't accidentally
    // pair up with real ** bold markers below.
    //
    // Defensive layer: the renderer below works strictly line-by-line —
    // it can only recognize "## Heading" as a heading if it's at the
    // START of a line. Real backend replies have sometimes arrived with
    // headings/list items/dividers embedded mid-paragraph with no
    // newline before them at all (a backend generation issue, not
    // something the UI caused) — "...Check: --- Paragraphs – <p>..."
    // all run together as one line. insertMissingLineBreaks() is a
    // heuristic safety net: it forces a line break before these
    // block-level markers wherever they appear, so the per-line parser
    // below has a chance to recognize them even when the source text
    // didn't separate them properly. The correct fix is still on the
    // backend side — this just stops malformed output from rendering
    // as an unreadable wall of text in the meantime.
    val lines = insertMissingLineBreaks(content.replace("\\*", "×")).split("\n")
    var i = 0

    while (i < lines.size) {
        val raw     = lines[i]
        val trimmed = raw.trim()

        when {
            // multi-line math block
            trimmed == "\$\$" || trimmed == "\\[" -> {
                val closing = if (trimmed == "\$\$") "\$\$" else "\\]"
                val mathLines = mutableListOf<String>()
                i++
                while (i < lines.size && lines[i].trim() != closing) { mathLines.add(lines[i]); i++ }
                val mc = mathLines.joinToString("\n")
                if (mc.isNotBlank()) container.addView(buildLatexView(mc, isDarkTheme))
            }

            // inline latex — split prose from math instead of
            // typesetting the whole line as one math block
            containsLatex(trimmed) -> renderLineWithMath(trimmed, container, textBody)

            // blank
            trimmed.isBlank() -> container.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 6.dp)
            })

            // ## heading
            trimmed.startsWith("## ") -> {
                container.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 8.dp)
                })
                container.addView(TextView(this).apply {
                    setText(trimmed.removePrefix("## ").trim()); textSize = 16f
                    setTypeface(null, Typeface.BOLD); setTextColor(headingColor)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = 4.dp }
                })
                container.addView(View(this).apply {
                    setBackgroundColor(divColor)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 1
                    ).apply { bottomMargin = 6.dp }
                })
            }

            // ### subheading
            trimmed.startsWith("### ") -> {
                container.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 6.dp)
                })
                container.addView(TextView(this).apply {
                    setText(trimmed.removePrefix("### ").trim()); textSize = 14f
                    setTypeface(null, Typeface.BOLD); setTextColor(subColor)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = 4.dp }
                })
            }

            // numbered list
            trimmed.matches(Regex("^\\d+\\..*")) -> {
                val dot = trimmed.indexOf('.')
                val num = trimmed.substring(0, dot + 1)
                val itm = trimmed.substring(dot + 1).trim()
                container.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 5.dp }
                    addView(TextView(this@renderFormattedText).apply {
                        setText(num); textSize = 13f; setTypeface(null, Typeface.BOLD)
                        setTextColor(headingColor)
                        layoutParams = LinearLayout.LayoutParams(30.dp, LinearLayout.LayoutParams.WRAP_CONTENT)
                    })
                    addView(buildInlineSpan(itm, textBody).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        setLineSpacing(3f, 1f)
                    })
                })
            }

            // bullet
            trimmed.startsWith("- ") || trimmed.startsWith("• ") -> {
                val bc = trimmed.removePrefix("- ").removePrefix("• ").trim()
                container.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 4.dp }
                    addView(View(this@renderFormattedText).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL; setColor(accentBlue)
                        }
                        layoutParams = LinearLayout.LayoutParams(6.dp, 6.dp).apply {
                            setMargins(4.dp, 8.dp, 10.dp, 0)
                        }
                    })
                    addView(buildInlineSpan(bc, textBody).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        setLineSpacing(3f, 1f)
                    })
                })
            }

            // code block -> workspace card: header (label + copy
            // button, not just a hidden long-press) and collapse/expand
            // for long code rather than dumping the whole thing at
            // once. Real interaction on real content, not decoration —
            // "drag to reposition" from the original spec didn't make
            // sense for a linear scrolling log, so it's not here; this
            // is the part of "floating card" that's actually honest
            // and useful in this layout.
            // fenced code block — collects every line between the
            // opening and closing ``` the same way the $$ math block
            // above does. Before this fix, only single lines were
            // checked (trimmed.startsWith("`")), so a real multi-line
            // block got shredded: the opening ```python line became
            // its own one-line "code card" showing just "python", the
            // body fell through to plain paragraph text with no code
            // styling, an indented line became a separate stray code
            // card, and the closing ``` rendered as a card literally
            // containing the text "```". This collects the whole
            // block first and renders it once, correctly.
            trimmed.startsWith("```") -> {
                val lines2 = lines
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines2.size && !lines2[i].trim().startsWith("```")) {
                    codeLines.add(lines2[i]); i++
                }
                // i now sits on the closing ``` line (or ran off the
                // end if the model never closed the fence) — either
                // way the outer while loop's i++ below moves past it
                val fullText = codeLines.joinToString("\n")
                val codeLineList = fullText.split("\n")
                val isLong = codeLineList.size > 8

                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        setColor(codeBg); setStroke(1, codeBorder); cornerRadius = 8f.dp
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 4.dp; bottomMargin = 4.dp }
                }

                val header = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(10.dp, 6.dp, 6.dp, 6.dp)
                }
                header.addView(TextView(this).apply {
                    // the language tag from the opening fence (e.g.
                    // "python" from ```python), falls back to "CODE"
                    // if the model didn't include one
                    text = trimmed.removePrefix("```").trim()
                        .ifBlank { "CODE" }.uppercase()
                    textSize = 10f
                    setTextColor(Color.parseColor("#5A7089"))
                    letterSpacing = 0.1f
                    setTypeface(null, Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                header.addView(ImageButton(this).apply {
                    setImageResource(android.R.drawable.ic_menu_save)
                    setColorFilter(codeColor)
                    background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
                    layoutParams = LinearLayout.LayoutParams(28.dp, 28.dp)
                    setOnClickListener { copyToClipboard(fullText) }
                })
                card.addView(header)

                val codeText = TextView(this).apply {
                    text = if (isLong) codeLineList.take(8).joinToString("\n") else fullText
                    textSize = 12f; setTextColor(codeColor)
                    typeface = Typeface.MONOSPACE
                    setPadding(12.dp, 0, 12.dp, 8.dp)
                    setLineSpacing(3f, 1f)
                    setOnLongClickListener { copyToClipboard(fullText); true }
                }
                card.addView(codeText)

                if (isLong) {
                    var expanded = false
                    val toggle = TextView(this).apply {
                        text = "Show ${codeLineList.size - 8} more lines"
                        textSize = 11f
                        setTextColor(codeColor)
                        setPadding(12.dp, 0, 12.dp, 10.dp)
                        isClickable = true
                        isFocusable = true
                    }
                    toggle.setOnClickListener {
                        expanded = !expanded
                        codeText.text = if (expanded) fullText else codeLineList.take(8).joinToString("\n")
                        toggle.text = if (expanded) "Show less" else "Show ${codeLineList.size - 8} more lines"
                    }
                    card.addView(toggle)
                }

                container.addView(card)
            }

            // inline single-backtick code (`like this`), not a fenced
            // block — kept from the old single-line check, still
            // correct for this narrower case
            trimmed.startsWith("`") || raw.startsWith("    ") -> {
                val code = trimmed.removePrefix("`").removeSuffix("`").trim()
                val fullText = if (code.isBlank()) trimmed else code
                val lines = fullText.split("\n")
                val isLong = lines.size > 8

                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        setColor(codeBg); setStroke(1, codeBorder); cornerRadius = 8f.dp
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 4.dp; bottomMargin = 4.dp }
                }

                val header = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(10.dp, 6.dp, 6.dp, 6.dp)
                }
                header.addView(TextView(this).apply {
                    text = "CODE"
                    textSize = 10f
                    setTextColor(Color.parseColor("#5A7089"))
                    letterSpacing = 0.1f
                    setTypeface(null, Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                header.addView(ImageButton(this).apply {
                    setImageResource(android.R.drawable.ic_menu_save)
                    setColorFilter(codeColor)
                    background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
                    layoutParams = LinearLayout.LayoutParams(28.dp, 28.dp)
                    setOnClickListener { copyToClipboard(fullText) }
                })
                card.addView(header)

                val codeText = TextView(this).apply {
                    text = if (isLong) lines.take(8).joinToString("\n") else fullText
                    textSize = 12f; setTextColor(codeColor)
                    typeface = Typeface.MONOSPACE
                    setPadding(12.dp, 0, 12.dp, 8.dp)
                    setLineSpacing(3f, 1f)
                    setOnLongClickListener { copyToClipboard(fullText); true }
                }
                card.addView(codeText)

                if (isLong) {
                    var expanded = false
                    val toggle = TextView(this).apply {
                        text = "Show ${lines.size - 8} more lines"
                        textSize = 11f
                        setTextColor(codeColor)
                        setPadding(12.dp, 0, 12.dp, 10.dp)
                        isClickable = true
                        isFocusable = true
                    }
                    toggle.setOnClickListener {
                        expanded = !expanded
                        codeText.text = if (expanded) fullText else lines.take(8).joinToString("\n")
                        toggle.text = if (expanded) "Show less" else "Show ${lines.size - 8} more lines"
                    }
                    card.addView(toggle)
                }

                container.addView(card)
            }

            // paragraph
            else -> container.addView(buildInlineSpan(trimmed, textBody).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 2.dp }
                setLineSpacing(4f, 1f)
            })
        }
        i++
    }
}

// ─── INLINE BOLD + CODE SPAN ──────────────────────────────────────
// Previously only handled **bold** — a single backtick `like this`
// inside a sentence showed literal backtick characters, since
// nothing downstream ever styled it. Now handles both in one pass,
// in whichever order they appear on the line.
internal fun MainActivity.buildInlineSpan(spanText: String, defaultColor: Int): TextView {
    val codeColor = Color.parseColor("#38BDF8")
    val codeBg = if (isDarkTheme) Color.parseColor("#0F2540") else Color.parseColor("#E0F2FE")
    val tv = TextView(this).apply { textSize = 14f; setTextColor(defaultColor) }

    if (!spanText.contains("**") && !spanText.contains("`")) {
        tv.text = spanText; return tv
    }

    val spannable = android.text.SpannableStringBuilder()
    val pattern = Regex("\\*\\*(.+?)\\*\\*|`([^`]+?)`")
    var lastEnd = 0
    pattern.findAll(spanText).forEach { m ->
        if (m.range.first > lastEnd) spannable.append(spanText.substring(lastEnd, m.range.first))
        val boldGroup = m.groups[1]?.value
        val codeGroup = m.groups[2]?.value
        val start = spannable.length
        when {
            boldGroup != null -> {
                spannable.append(boldGroup)
                val end = spannable.length
                spannable.setSpan(android.text.style.StyleSpan(Typeface.BOLD), start, end,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                spannable.setSpan(android.text.style.ForegroundColorSpan(Color.WHITE), start, end,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            codeGroup != null -> {
                spannable.append(codeGroup)
                val end = spannable.length
                spannable.setSpan(android.text.style.TypefaceSpan("monospace"), start, end,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                spannable.setSpan(android.text.style.ForegroundColorSpan(codeColor), start, end,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                spannable.setSpan(android.text.style.BackgroundColorSpan(codeBg), start, end,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        lastEnd = m.range.last + 1
    }
    if (lastEnd < spanText.length) spannable.append(spanText.substring(lastEnd))
    tv.text = spannable
    return tv
}

// ─── CLIPBOARD ────────────────────────────────────────────────────
private fun MainActivity.copyToClipboard(clipText: String) {
    val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cb.setPrimaryClip(ClipData.newPlainText("Gideon", clipText))
    showGideonNotification("Copied")
}

// ─── DP EXTENSIONS ────────────────────────────────────────────────
internal val Int.dp: Int
    get() = (this * android.content.res.Resources.getSystem().displayMetrics.density + 0.5f).toInt()

internal val Float.dp: Float
    get() = this * android.content.res.Resources.getSystem().displayMetrics.density
