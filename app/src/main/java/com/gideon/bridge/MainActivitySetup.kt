package com.gideon.bridge

import android.os.Handler
import android.os.Looper
import android.view.View

internal fun MainActivity.setupObservers() {

    viewModel.replyLiveData.observe(this) { reply ->
        if (reply.isNotBlank()) {
            activeBotText = reply

            // remove typing indicator
            hideTypingIndicator()

            if (isVoiceMode) {
                showResponse(reply)
                startSpeakingAnimation()
                setStatus("Speaking...")
            } else {
                // word-by-word streaming reveal in chat mode
                addMessageStreaming(reply, false)
                setStatus("Online")
            }

            // light haptic when reply arrives
            hapticLight()

            // Phase Nine ("success changes brightness"): a real signal
            // — a reply actually completed successfully — briefly
            // brightens the Core's rim glow and heart. Not fabricated;
            // this observer only fires when core.onReplyReceived
            // genuinely posts a completed reply.
            binding.gideonCore.confidenceFlash = 1f

            // Bug fix: this used to unconditionally call viewModel.speak(reply)
            // here. GideonCore now triggers speech internally for every path
            // that populates replyLiveData — offline commands and agent-task
            // completions already did, and streaming (Phase 1) now does too,
            // speaking sentence-by-sentence via TTSQueue as they arrive. This
            // external call was redundant for all of them, and for streaming
            // specifically it meant every reply got spoken TWICE: once
            // streamed, then again in full right after. It also ignored
            // offline commands' own result.speak flag (some offline replies
            // are meant to be text-only). Removed — GideonCore is now the
            // single owner of "should this reply be spoken."

            currentRoom?.let { room ->
                if (lastSentMessage.isNotBlank()) {
                    try {
                        chatRoomManager.saveRoomMessage(
                            room.id, lastSentMessage, reply
                        )
                        chatRoomManager.updateLastMessage(room.id, reply)
                    } catch (e: Exception) { e.printStackTrace() }
                }
            }
        }
    }

    viewModel.thinkingLiveData.observe(this) { thinking ->
        if (thinking && isVoiceMode) {
            startThinkingAnimation()
            setStatus("Thinking...")
        }
        // chat mode typing indicator shown in handleUserMessage
    }

    viewModel.errorLiveData.observe(this) { error ->
        hideTypingIndicator()
        startIdleAnimation()
        setStatus("Online")
        // Phase Nine ("failure changes posture"): this is the real
        // backend/API error path (core.onError) — likely the most
        // common actual failure case in the app, and until now it had
        // zero connection to the Core's visual state at all, just a
        // text bubble. flashCoreDanger() captures startIdleAnimation()'s
        // state above as the correct thing to restore afterward.
        if (error.isNotBlank()) {
            flashCoreDanger()
            if (isVoiceMode) showResponse(error)
            else addMessage(error, false, isError = true)
        }
    }

    viewModel.statusLiveData.observe(this) { status ->
        setStatus(status)
    }
}

// ─── SPEECH CALLBACKS ─────────────────────────────────────────────
internal fun MainActivity.setupSpeechCallbacks() {

    viewModel.core.speechManager.onWordSpoken = { word ->
        runOnUiThread { activeBotText += "$word " }
    }

    viewModel.core.speechManager.onInterrupted = { phrase ->
        runOnUiThread {
            if (phrase.isNotBlank()) showResponse(phrase)
        }
    }

    viewModel.core.speechManager.onSpeechDone = {
        runOnUiThread {
            setStatus("Online")
            startIdleAnimation()

            // gentle haptic when Gideon finishes speaking
            hapticLight()

            if (!isAssistantActive) {
                restartWakeWord()
                Handler(Looper.getMainLooper()).postDelayed({
                    hideResponse()
                }, 5000)
            }

            // DEAD CODE as of the WakeWordService full-duplex rework —
            // isContinuousMode is never set true anymore (the mic
            // button now routes through WakeWordService.requestManualSession()
            // instead). This branch is inert, not crash-prone, since it
            // never actually executes — left in place rather than
            // removed here since it sits inside a handler that also
            // does unrelated typed-chat cleanup. Safe to delete in a
            // dedicated cleanup pass once confirmed nothing else still
            // sets isContinuousMode.
            if (isContinuousMode) {
                Handler(Looper.getMainLooper()).postDelayed({
                    if (isContinuousMode && !isAssistantActive) {
                        isAssistantActive = true
                        startListeningAnimation()
                        setStatus("Listening...")
                        try {
                            speechRecognizer.startListening(speechIntent)
                        } catch (e: Exception) {
                            isAssistantActive = false
                            isContinuousMode  = false
                            startIdleAnimation()
                            setStatus("Online")
                            restartWakeWord()
                        }
                    }
                }, 600)
            }
        }
    }
}

// ─── BUTTONS ──────────────────────────────────────────────────────
internal fun MainActivity.setupButtons() {
    binding.micButton.setOnClickListener {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            PermissionActivity.requestForFeature(
                this,
                "voice commands",
                PermissionActivity.voicePermissions()
            )
            return@setOnClickListener
        }
        // medium haptic to confirm mic activated
        hapticMedium()

        // Option B (per project decision): route through WakeWordService's
        // existing session machinery instead of running a second,
        // separate SpeechRecognizer here. This used to call
        // WakeWordService.stop(this) before starting its own recognizer —
        // that's backwards now. There's only one capture pipeline, and
        // it needs to be RUNNING, not stopped, for this to work.
        //
        // Bypasses the wake_word_enabled setting check that
        // restartWakeWord() applies — tapping the mic is an explicit
        // request to talk, independent of whether passive "Hey Gideon"
        // detection is turned on.
        WakeWordService.start(this)
        startListeningAnimation()
        setStatus("Listening...")

        if (!WakeWordService.requestManualSession()) {
            // Service was just started this instant and its instance
            // reference isn't set yet on this exact frame — one short
            // retry rather than failing silently.
            Handler(Looper.getMainLooper()).postDelayed({
                if (!WakeWordService.requestManualSession()) {
                    startIdleAnimation()
                    setStatus("Online")
                    showGideonNotification("Gideon is starting up, try again in a moment", isError = true)
                }
            }, 400)
        }
    }
}

// ─── HAPTIC FEEDBACK ──────────────────────────────────────────────
internal fun MainActivity.hapticLight() {
    try {
        val v = getSystemService(android.content.Context.VIBRATOR_SERVICE)
                as android.os.Vibrator
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            v.vibrate(
                android.os.VibrationEffect.createOneShot(
                    30L, android.os.VibrationEffect.DEFAULT_AMPLITUDE
                )
            )
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(30L)
        }
    } catch (e: Exception) { e.printStackTrace() }
}

internal fun MainActivity.hapticMedium() {
    try {
        val v = getSystemService(android.content.Context.VIBRATOR_SERVICE)
                as android.os.Vibrator
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            v.vibrate(
                android.os.VibrationEffect.createOneShot(
                    65L, android.os.VibrationEffect.DEFAULT_AMPLITUDE
                )
            )
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(65L)
        }
    } catch (e: Exception) { e.printStackTrace() }
}

// ─── STREAMING WORD-BY-WORD REPLY ─────────────────────────────────
// Adds the bubble immediately with empty text, then reveals word by word.
// Once all words are revealed it does the final formatted render.
internal fun MainActivity.addMessageStreaming(
    message: String,
    isUser: Boolean,
    timestamp: Long = 0L,
    isError: Boolean = false
): android.widget.TextView {

    // add empty bubble first so user sees it instantly
    val tv = addMessage("", isUser, timestamp, isError)

    // same unescape as renderFormattedText — without it, \* (the
    // model's escaped multiplication sign) would flash literally
    // during the word-reveal before the formatted render replaces it.
    // Stray ##/### also stripped here for the same reason.
    val cleanMessage = message.replace("\\*", "×").replace(Regex("#{2,3}\\s*"), "")
    val words   = cleanMessage.split(" ")
    val handler = Handler(Looper.getMainLooper())
    val sb      = StringBuilder()
    // fixed 28ms/word meant long replies (a few hundred words) sat in
    // raw, unformatted text — literal ##, **, visible — for 8+ seconds
    // before renderFormattedText() ever ran. Capping total reveal time
    // keeps the nice per-word pacing for short/medium replies but
    // speeds up long ones so the formatted version arrives quickly.
    val maxTotalMs = 1400L
    val delay = (maxTotalMs / words.size.coerceAtLeast(1)).coerceIn(4L, 28L)

    words.forEachIndexed { index, word ->
        handler.postDelayed({
            sb.append(if (index == 0) word else " $word")
            try {
                if (tv.visibility == View.VISIBLE) {
                    // plain text bubble (user/error/task)
                    tv.text = sb.toString()
                } else {
                    // formatted Gideon card - show plain text until fully loaded
                    val card = tv.tag as? android.widget.LinearLayout
                    if (card != null) {
                        if (card.childCount == 0) {
                            val placeholder = android.widget.TextView(this).apply {
                                text     = sb.toString()
                                textSize = 14f
                                setTextColor(
                                    android.graphics.Color.parseColor(
                                        if (isDarkTheme) "#C8D6E8" else "#334155"
                                    )
                                )
                                setLineSpacing(4f, 1f)
                            }
                            card.addView(placeholder)
                        } else {
                            (card.getChildAt(0) as? android.widget.TextView)
                                ?.text = sb.toString()
                        }
                    }
                }
                binding.chatScroll.post {
                    binding.chatScroll.fullScroll(View.FOCUS_DOWN)
                }
            } catch (e: Exception) { e.printStackTrace() }
        }, index * delay)
    }

    // after all words shown do the proper formatted render
    handler.postDelayed({
        try {
            val card = tv.tag as? android.widget.LinearLayout
            if (card != null) {
                card.removeAllViews()
                renderFormattedText(message, card)
                binding.chatScroll.post {
                    binding.chatScroll.fullScroll(View.FOCUS_DOWN)
                }
            }
        } catch (e: Exception) { e.printStackTrace() }
    }, words.size * delay + 120L)

    return tv
}
