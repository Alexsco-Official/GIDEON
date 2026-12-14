package com.gideon.bridge

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

class WakeWordService : Service() {

    companion object {
        const val CHANNEL_ID                = "gideon_wake_word"
        const val NOTIFICATION_ID           = 1001
        const val ACTION_WAKE_WORD_DETECTED = "com.gideon.bridge.WAKE_WORD_DETECTED"

        private const val TAG               = "GideonWake"
        private const val MIC_HANDOVER_MS   = 350L

        // Reference to the running instance, same pattern as
        // GideonOverlayService.instance, so external callers (here,
        // GideonViewModel's SPEAK_REPLY receiver) can check session
        // state without needing a bound service connection.
        private var instance: WakeWordService? = null

        // GideonViewModel checks this before speaking a reply that
        // arrived outside a live voice session (location/filesearch
        // results), so a reply doesn't get spoken twice, once by
        // WakeWordService's own core if a session IS active, and again
        // by the ViewModel's separate core.
        val isSessionActive: Boolean
            get() = instance?.sessionActive ?: false

        /**
         * Called from MainActivityVoice.kt's mic-tap handler — routes
         * through the exact same session machinery as saying "Hey
         * Gideon" (see startManualSession()/beginSession() above),
         * instead of MainActivity running a second, separate
         * SpeechRecognizer pipeline. Returns false if the service
         * isn't running yet, so the caller can fall back to a "Gideon
         * isn't ready yet" message rather than silently doing nothing.
         */
        fun requestManualSession(): Boolean {
            val svc = instance ?: return false
            svc.startManualSession()
            return true
        }

        /**
         * Speaks a confirmation message ONLY if no voice session is
         * currently active — used for action.execute's `message`,
         * which can arrive at any time (per the backend dev: "could
         * be seconds later, could be after they've sent other
         * messages"). Never barges into a live conversation; if a
         * session is active, the caller should fall back to a silent
         * delivery (chat history) instead.
         */
        fun announceIfIdle(message: String): Boolean {
            val svc = instance ?: return false
            if (svc.sessionActive) return false
            val sm = svc.core?.speechManager ?: return false
            sm.speak(message)
            return true
        }

        // Phase 1: how long to wait after starting the session-start
        // acknowledgment ("I'm here.", "Go ahead.", etc.) before opening
        // the mic for the actual command — instead of waiting for the
        // whole phrase to finish playing via onSpeechDone. These ack
        // phrases are short (1-3 words), so most of the value they add
        // ("I heard you") lands within the first few hundred ms; making
        // the user wait for full TTS completion (which can also involve
        // the network Edge-TTS handoff) before Gideon starts listening
        // was a fixed latency tax on every session start. This value is
        // empirical — tune it after testing on-device; if users start
        // getting cut off mid-way through hearing the ack, raise it.
        private const val ACK_MIC_OPEN_DELAY_MS = 450L
        private const val CAPTURE_WATCHDOG_MS = 15_000L

        // ── SESSION CONTROL PHRASES ────────────────────────────────
        // Moved to VoiceInputFilter.sessionStopPhrases — shared with
        // MainActivityVoice.kt so both voice paths use the identical
        // exit-phrase list instead of two copies drifting apart.

        // ── ACKNOWLEDGEMENT PHRASES ────────────────────────────────
        // Spoken when session starts so user knows Gideon is ready.
        private val SESSION_START_PHRASES = listOf(
            "I'm here.", "Yeah?", "Go ahead.", "I'm listening.",
            "What's up?", "Speak to me.", "I'm with you.", "Yes?"
        )

        // ── SESSION END PHRASES ────────────────────────────────────
        private val SESSION_END_PHRASES = listOf(
            "Okay, talk later.", "Got it, going quiet.",
            "Alright, I'll be here when you need me.",
            "Understood. Call me when you need me.",
            "Okay, bye."
        )

        // ── BACKGROUND VOICE REJECTION ─────────────────────────────
        // Minimum confidence to process a result. Partial results from
        // background voices tend to score low — this filters most of them.
        private const val MIN_CONFIDENCE = 0.0f // SpeechRecognizer doesn't
        // expose confidence on partial results, but we use length and
        // coherence heuristics below instead.

        // Minimum meaningful input length — single-word noise like
        // "the" or "a" from background voices gets ignored.
        private const val MIN_COMMAND_WORDS = 2

        fun start(context: Context) {
            // Real crash fixed here, not a hypothetical: on Android 14+,
            // this service's manifest-declared microphone foreground-
            // service type is enforced by the OS regardless of what's
            // passed at the startForeground() call site — if
            // RECORD_AUDIO isn't already granted the moment
            // startForeground() runs, BOTH the typed call AND the
            // untyped "fallback" in startForegroundSafely() fail the
            // same way, since the manifest type governs enforcement,
            // not the runtime parameter. That leaves
            // context.startForegroundService() called with no
            // successful Service.startForeground() ever following it
            // — which Android's watchdog eventually kills the entire
            // app for (ForegroundServiceDidNotStartInTimeException),
            // not a catchable exception inside this service at all.
            // The only real fix is refusing to start in the first
            // place if the permission isn't already there — most
            // likely trigger in practice: Android's unused-permission
            // auto-reset silently revoking RECORD_AUDIO after months
            // of disuse, while the wake_word_enabled setting stays on.
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
                Log.w(TAG, "start() aborted — RECORD_AUDIO not granted, would crash on Android 14+")
                return
            }
            try {
                val intent = Intent(context, WakeWordService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) { e.printStackTrace() }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, WakeWordService::class.java))
            } catch (e: Exception) { e.printStackTrace() }
        }
    }

    // ── VOSK (wake word detection only) ───────────────────────────
    private var voskModel:     Model?         = null
    private var speechService: SpeechService? = null

    // ── VOSK COMMAND TRANSCRIPTION (full vocabulary, in-session) ───
    // Replaces Android's SpeechRecognizer entirely for command capture.
    // Fed directly from AudioCaptureEngine's already-open mic via
    // onLiveAudioFrame — no separate AudioRecord, no pause/resume
    // handoff, no system "recognition started" beep, because
    // SpeechRecognizer is never invoked during a session anymore.
    // Created once the model loads (see initVosk()), reused across
    // the whole session the same way commandRecognizer used to be.
    private var voskTranscriber: VoskStreamingTranscriber? = null

    // Cloud STT — races against voskTranscriber's already-computed
    // result with a bounded timeout. See SttClient.kt for why the
    // bound matters.
    private var sttClient: SttClient? = null

    // ── PHASE 3: FORMAL STATE MACHINE ────────────────────────────
    // Single source of truth for voice session state.
    // Replaces three scattered booleans (isListening, sessionActive,
    // isCapturingCommand) that could get out of sync and cause stuck
    // states. Every transition goes through transitionTo().
    @Volatile private var state = VoiceState.IDLE

    private fun transitionTo(next: VoiceState) {
        val prev = state
        VoiceStateValidator.validate(prev, next, TAG)
        state = next
        Log.d(TAG, "State: $prev → $next")
        updateNotificationForState(next)
        updateOverlayForState(next)

        // Bug found via real-device log: THINKING → SESSION_IDLE was
        // observed — the mid-session reminder firing WHILE Gideon was
        // still processing a request. The reminder was only ever
        // cancelled on speech-start and rescheduled in
        // startSessionCapture(), with no cancellation specifically for
        // entering THINKING/SPEAKING — so a slow backend reply could
        // let it fire mid-processing. Cancelling here instead, at the
        // one central point every transition already flows through,
        // rather than duplicating a cancel call at every THINKING/
        // SPEAKING entry site.
        if (next == VoiceState.THINKING || next == VoiceState.SPEAKING) {
            handler.removeCallbacks(midSessionReminderRunnable)
        }
    }

    // Drives the floating bubble (GideonOverlayService) — replaces the
    // old VoiceOverlayBridge/VoiceOverlayActivity approach, which was
    // discovered to be driving an Activity that's never actually
    // launched anywhere (dead code, confirmed via search — nothing
    // calls VoiceOverlayActivity.startListening()). GideonOverlayService
    // itself checks MainActivity.isInForeground before expanding, so
    // this call is always safe to make regardless of whether the app
    // is open — no redundant full-size orb shown over the in-app one.
    // INTERRUPTED maps to "listening" immediately, not after any
    // delay, so the bubble reacts the same instant barge-in audio
    // stops, not later.
    private fun updateOverlayForState(s: VoiceState) {
        when (s) {
            VoiceState.IDLE -> GideonOverlayService.hideVoiceState()
            VoiceState.SESSION_START,
            VoiceState.LISTENING,
            VoiceState.CAPTURING,
            VoiceState.INTERRUPTED,
            VoiceState.SESSION_IDLE -> GideonOverlayService.showVoiceState(CoreState.LISTENING)
            VoiceState.THINKING -> GideonOverlayService.showVoiceState(CoreState.THINKING)
            VoiceState.SPEAKING -> GideonOverlayService.showVoiceState(CoreState.EXECUTING)
        }
    }

    private fun updateNotificationForState(s: VoiceState) {
        val text = when (s) {
            VoiceState.IDLE          -> "Waiting for Hey Gideon..."
            VoiceState.SESSION_START -> "Hey! One moment..."
            VoiceState.LISTENING     -> "Session active — I'm listening..."
            VoiceState.CAPTURING     -> "Listening..."
            VoiceState.THINKING      -> "Thinking..."
            VoiceState.SPEAKING      -> "Speaking..."
            VoiceState.INTERRUPTED   -> "Listening..."
            VoiceState.SESSION_IDLE  -> "Still here if you need me..."
        }
        updateNotification(text)
    }

    // convenience helpers that replace the old boolean checks
    private val isListening:        Boolean get() = state == VoiceState.LISTENING ||
                                                     state == VoiceState.CAPTURING
    private val sessionActive:      Boolean get() = state != VoiceState.IDLE
    private val isCapturingCommand: Boolean get() = state == VoiceState.CAPTURING ||
                                                     state == VoiceState.LISTENING
    private var commandRetryCount  = 0
    private val SESSION_TIMEOUT_MS = 30_000L   // 30s silence ends session

    // ── CORE ──────────────────────────────────────────────────────
    private var core:            GideonCore?          = null
    private var streamingClient: StreamingLLMClient?  = null
    private var ttsQueue:        TTSQueue?            = null
    private var predictive:      PredictiveProcessor? = null
    private var audioCaptureEngine: AudioCaptureEngine? = null  // Phase 5

    // ── LIFECYCLE ─────────────────────────────────────────────────
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    // ── FALSE-TRIGGER DEBOUNCE ────────────────────────────────────
    private var lastPartialMatch: String? = null

    // ── SESSION TIMEOUT ───────────────────────────────────────────
    // If user goes quiet for SESSION_TIMEOUT_MS during a session,
    // Gideon ends the session gracefully instead of listening forever.
    private val sessionTimeoutRunnable = Runnable {
        if (sessionActive) {
            Log.d(TAG, "Session timeout — returning to wake word mode")
            endSession(silent = true)
        }
    }

    // Replaces the old "two consecutive SpeechRecognizer timeouts"
    // gentle nudge — there's no per-attempt recognizer timeout in the
    // new continuous-VAD model, so this fires once at the halfway
    // point of the full session timeout if the user's gone quiet.
    private val midSessionReminderRunnable = Runnable {
        if (sessionActive && !isCapturingCommand) {
            val sm = core?.speechManager
            if (sm != null) {
                sm.onSpeechDone = {
                    setupCoreCallbacks()
                    handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
                }
                transitionTo(VoiceState.SESSION_IDLE)
                sm.speak("Still here if you need me.")
            }
        }
    }

    // ── CAPTURE WATCHDOG ──────────────────────────────────────────
    private val captureWatchdog = Runnable {
        if (isCapturingCommand) {
            Log.w(TAG, "Watchdog: capture stuck, force-resetting")
            commandRetryCount  = 0
            voskTranscriber?.reset()
            if (state != VoiceState.IDLE) {
                // stay in session — try listening again
                transitionTo(VoiceState.LISTENING)
                handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
            } else {
                if (voskModel != null) startListening()
            }
        }
    }

    // ── WAKE LOCK RENEWER ─────────────────────────────────────────
    private val wakeLockRenewer = object : Runnable {
        override fun run() {
            renewWakeLock()
            handler.postDelayed(this, 9 * 60 * 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        startForegroundSafely("Waiting for Hey Gideon...")
        acquireWakeLock()
        handler.post(wakeLockRenewer)
        core            = GideonCore(applicationContext)
        streamingClient = StreamingLLMClient(applicationContext)
        predictive      = PredictiveProcessor(applicationContext, streamingClient!!)
        sttClient       = SttClient(applicationContext)

        // Real backend connection lives here rather than in
        // MainActivity — this Service is the always-alive anchor, so
        // voice-triggered backend events have somewhere to go even
        // when the app itself isn't open. MainActivity separately
        // registers/unregisters as the UI-dispatch target for
        // whichever events need to reach an on-screen Activity.
        GideonSocket.connect(applicationContext)
        setupCoreCallbacks()
        initVosk()
        initAudioCapture()
    }

    // ── PHASE 5: AUDIO CAPTURE ENGINE INIT ───────────────────────
    private fun initAudioCapture() {
        audioCaptureEngine = AudioCaptureEngine(
            context     = applicationContext,
            onSpeechStart = {
                // VAD detected the user starting to speak. Previously
                // this paused AudioRecord and handed the mic to
                // SpeechRecognizer — that handoff no longer exists.
                // The transcriber is already being fed live via
                // onLiveAudioFrame below (wired from the very first
                // speech chunk onward), so nothing needs to "start" —
                // this just reflects the state change and keeps the
                // watchdog alive.
                if (state != VoiceState.IDLE && !isCapturingCommand) {
                    Log.d(TAG, "VAD speech start — capturing")
                    transitionTo(VoiceState.CAPTURING)
                    handler.removeCallbacks(sessionTimeoutRunnable)
                    handler.removeCallbacks(midSessionReminderRunnable)
                    handler.removeCallbacks(captureWatchdog)
                    handler.postDelayed(captureWatchdog, CAPTURE_WATCHDOG_MS)
                }
            },
            onSpeechEnd = { pcmBytes ->
                // Vosk's transcript is already sitting ready — instant,
                // zero network dependency. Race it against a bounded
                // cloud transcription of the same audio; whichever wins
                // (or Vosk, if cloud hasn't answered within the timeout)
                // is what actually gets processed. This can never add
                // more than SttClient's fixed timeout to a turn, even
                // when online — the full-duplex feel doesn't regress.
                handler.removeCallbacks(captureWatchdog)
                val localText = voskTranscriber?.finalizeResult()?.trim() ?: ""
                transitionTo(VoiceState.CAPTURING)

                if (localText.isBlank()) {
                    Log.d(TAG, "Empty transcript — listening again")
                    if (sessionActive) {
                        transitionTo(VoiceState.LISTENING)
                        handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
                    }
                } else {
                    sttClient?.transcribeOrFallback(
                        pcmBytes = pcmBytes,
                        sampleRate = 16000,
                        localFallback = localText
                    ) { text, source ->
                        Log.d(TAG, "Transcript source: $source — '$text'")
                        processFinalTranscript(text)
                    } ?: processFinalTranscript(localText)
                }
            },
            onBargeIn = {
                // User spoke while Gideon was talking — flush everything
                // immediately. No pause()/resume() needed anymore — the
                // mic was never paused in the first place, so there's
                // nothing to hand back. Normal VAD just resumes on the
                // same continuous stream the instant isSpeaking flips
                // back to false.
                if (state == VoiceState.SPEAKING) {
                    Log.d(TAG, "Barge-in detected — interrupting Gideon")
                    streamingClient?.cancel()
                    ttsQueue?.flush()
                    predictive?.reset()
                    voskTranscriber?.reset()
                    // Tell the backend too, not just the local client —
                    // per the schema, this is what lets a server-side
                    // in-flight generation actually stop, not just the
                    // client stop listening to it.
                    GideonSocket.sendVoiceInterrupt()
                    transitionTo(VoiceState.INTERRUPTED)
                    transitionTo(VoiceState.LISTENING)
                }
            },
            onRmsLevel = { rms ->
                // Was forwarding to VoiceOverlayBridge — dead since
                // VoiceOverlayActivity is never actually launched (see
                // earlier cleanup). Now feeds the real floating bubble
                // instead, making it audio-reactive while listening,
                // not just state-colored.
                GideonOverlayService.updateAudioLevel(rms / 3000f)
            }
        )

        // Live transcription — fed directly from the capture loop,
        // one chunk at a time, for the entire duration of speech.
        // This is what PredictiveProcessor.onPartial() now runs on
        // instead of SpeechRecognizer's onPartialResults. Runs on the
        // audio thread (see AudioCaptureEngine.onLiveAudioFrame), so
        // hop to the main handler before touching predictive/session
        // state, same threading discipline as every other callback
        // in this file.
        audioCaptureEngine?.onLiveAudioFrame = { buffer, read ->
            val partial = voskTranscriber?.feed(buffer, read)
            if (!partial.isNullOrBlank()) {
                handler.post {
                    // speech still arriving — keep the watchdog alive,
                    // same role onPartialResults used to play
                    handler.removeCallbacks(captureWatchdog)
                    handler.postDelayed(captureWatchdog, CAPTURE_WATCHDOG_MS)
                    predictive?.onPartial(partial)
                }
            }
        }
    }

    // ── CORE CALLBACKS ────────────────────────────────────────────
    private fun setupCoreCallbacks() {
        core?.onReplyReceived = { reply ->
            transitionTo(VoiceState.SPEAKING)
            handler.removeCallbacks(sessionTimeoutRunnable)
            // tell AudioCaptureEngine Gideon is speaking — activates barge-in
            audioCaptureEngine?.onGideonStartedSpeaking()
            core?.speak(reply)
            // broadcast for chat UI
            sendLocalBroadcast("com.gideon.bridge.GIDEON_REPLY", "reply", reply)
        }

        core?.onThinking = {
            updateNotification("Thinking...")
            handler.removeCallbacks(sessionTimeoutRunnable)
        }

        core?.onError = { _ ->
            if (sessionActive) {
                transitionTo(VoiceState.LISTENING)
                handler.postDelayed({ startSessionCapture() }, 800)
            } else {
                updateNotification("Waiting for Hey Gideon...")
                handler.postDelayed({ resumeWakeWordListening() }, 1000)
            }
        }

        core?.speechManager?.onSpeechDone = {
            if (sessionActive) {
                Log.d(TAG, "Reply done, looping back to listen in session")
                audioCaptureEngine?.onGideonStoppedSpeaking()
                transitionTo(VoiceState.LISTENING)
                handler.removeCallbacks(sessionTimeoutRunnable)
                handler.postDelayed(sessionTimeoutRunnable, SESSION_TIMEOUT_MS)
                // mic was never paused — nothing to resume, just start
                // waiting for the next utterance
                handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
            } else {
                updateNotification("Waiting for Hey Gideon...")
                handler.postDelayed({ resumeWakeWordListening() }, 500)
            }
        }
    }

    // ── VOSK INIT ─────────────────────────────────────────────────
    private fun initVosk() {
        try {
            StorageService.unpack(
                this, "model", "model",
                { model ->
                    voskModel = model
                    // Full-vocabulary transcriber shares the same
                    // bundled model as wake-word detection, just
                    // without the grammar restriction — see
                    // VoskStreamingTranscriber.kt.
                    voskTranscriber = VoskStreamingTranscriber(model)
                    startListening()
                },
                { exception ->
                    exception?.printStackTrace()
                    updateNotification("Wake word unavailable — retrying")
                    handler.postDelayed({ initVosk() }, 30_000L)
                }
            )
        } catch (e: Exception) {
            e.printStackTrace()
            handler.postDelayed({ initVosk() }, 30_000L)
        }
    }

    // ── VOSK WAKE WORD LISTENING ──────────────────────────────────
    fun startListening() {
        if (isListening || isCapturingCommand || sessionActive) return
        val model = voskModel ?: return
        try {
            val recognizer = Recognizer(model, 16000.0f)
            recognizer.setGrammar(
                "[\"gideon\", \"hey gideon\", \"hi gideon\", \"[unk]\"]"
            )
            speechService?.stop()
            speechService = SpeechService(recognizer, 16000.0f)
            speechService?.startListening(voskListener)
            // state stays IDLE — Vosk is listening for wake word in IDLE state
            updateNotification("Waiting for Hey Gideon...")
            Log.d(TAG, "Vosk wake word listening started")
        } catch (e: Exception) {
            e.printStackTrace()
            // state unchanged — error recovery will retry
            handler.postDelayed({ startListening() }, 3000)
        }
    }

    fun stopListening() {
        try { speechService?.stop() } catch (e: Exception) { e.printStackTrace() }
        // isListening is now derived from state — no explicit assignment needed
    }

    private val voskListener = object : org.vosk.android.RecognitionListener {
        override fun onPartialResult(hypothesis: String?) {
            hypothesis ?: return
            if (sessionActive) return  // Vosk not used during sessions
            try {
                val json = org.json.JSONObject(hypothesis)
                val text = json.optString("partial", "").lowercase().trim()
                val triggered =
                    text == "gideon"      ||
                    text == "hey gideon"  ||
                    text == "hi gideon"   ||
                    text == "okay gideon" ||
                    text == "ok gideon"

                if (triggered) {
                    if (lastPartialMatch == text) {
                        lastPartialMatch = null
                        onWakeWordDetected()
                    } else {
                        lastPartialMatch = text
                    }
                } else {
                    lastPartialMatch = null
                }
            } catch (e: Exception) { e.printStackTrace() }
        }

        override fun onResult(hypothesis: String?)      {}
        override fun onFinalResult(hypothesis: String?) {}
        override fun onError(e: Exception?) {
            e?.printStackTrace()
            handler.postDelayed({
                if (state == VoiceState.IDLE) startListening()
            }, 3000)
        }
        override fun onTimeout() {
            handler.postDelayed({
                if (state == VoiceState.IDLE) startListening()
            }, 1000)
        }
    }

    // ── SESSION START ─────────────────────────────────────────────
    private fun onWakeWordDetected() = beginSession(speakAck = true)

    /**
     * Public entry point for MainActivityVoice.kt's mic-tap button —
     * reuses this exact session machinery (zero-handoff continuous
     * capture, Vosk+cloud transcription race, barge-in) instead of
     * MainActivity running its own separate SpeechRecognizer pipeline.
     * Tapping the mic is now functionally identical to saying "Hey
     * Gideon", minus the spoken greeting, which would be redundant —
     * a person who just tapped a button already knows Gideon is
     * listening, unlike wake-word detection where the audible ack is
     * the actual confirmation the phrase was heard correctly.
     */
    fun startManualSession() = beginSession(speakAck = false)

    private fun beginSession(speakAck: Boolean) {
        if (sessionActive || isCapturingCommand) return
        stopListening()
        transitionTo(VoiceState.SESSION_START)
        commandRetryCount  = 0

        Log.d(TAG, "Session started (manual=${!speakAck})")
        sendLocalBroadcast(ACTION_WAKE_WORD_DETECTED)
        updateNotification("Session active — I'm listening...")
        // start continuous mic capture for VAD and barge-in detection
        audioCaptureEngine?.start()

        // start session timeout
        handler.removeCallbacks(sessionTimeoutRunnable)
        handler.postDelayed(sessionTimeoutRunnable, SESSION_TIMEOUT_MS)

        if (!speakAck) {
            // manual trigger — skip the greeting, open the mic right away
            transitionTo(VoiceState.LISTENING)
            handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
            return
        }

        // greet the user
        val ack = SESSION_START_PHRASES.random()
        val sm  = core?.speechManager
        if (sm != null) {
            // Same barge-in handling already used while Gideon speaks a
            // real reply — lets AudioCaptureEngine correctly treat this
            // as "Gideon is talking" rather than a false wake/echo.
            audioCaptureEngine?.onGideonStartedSpeaking()

            sm.onSpeechDone = {
                setupCoreCallbacks()
                audioCaptureEngine?.onGideonStoppedSpeaking()
            }
            sm.speak(ack)

            // Don't wait for the ack to finish playing before opening
            // the mic — start listening after a short fixed delay so
            // the session-start latency isn't gated on full TTS
            // completion (previously: speak ack -> wait for
            // onSpeechDone -> +350ms -> THEN start listening).
            handler.postDelayed({ startSessionCapture() }, ACK_MIC_OPEN_DELAY_MS)
        } else {
            handler.postDelayed({
                transitionTo(VoiceState.LISTENING)
                startSessionCapture()
            }, MIC_HANDOVER_MS)
        }
    }

    // ── SESSION COMMAND CAPTURE ───────────────────────────────────
    // This is called after each reply automatically — the continuous loop.
    private fun startSessionCapture() {
        if (state == VoiceState.IDLE) return
        transitionTo(VoiceState.LISTENING)
        commandRetryCount = 0
        voskTranscriber?.reset()

        handler.removeCallbacks(captureWatchdog)
        handler.postDelayed(captureWatchdog, CAPTURE_WATCHDOG_MS)

        // Also start the mid-session reminder — replaces the old
        // "two consecutive SpeechRecognizer timeouts" gentle nudge.
        // There's no per-attempt recognizer timeout anymore (VAD just
        // waits indefinitely for speech to start), so this is now a
        // simple half-session-length check instead.
        handler.removeCallbacks(midSessionReminderRunnable)
        handler.postDelayed(midSessionReminderRunnable, SESSION_TIMEOUT_MS / 2)

        updateNotification("Session active — listening...")
        Log.d(TAG, "Session capture started")
    }

    // Extracted from what used to be sessionListener.onResults —
    // same filter/offline-command/streaming logic, now triggered by
    // AudioCaptureEngine's onSpeechEnd → voskTranscriber.finalizeResult()
    // instead of SpeechRecognizer's onResults. Nothing in this body
    // changed except its entry point.
    private fun processFinalTranscript(text: String) {
        Log.d(TAG, "Session captured: '$text'")

            // ── BACKGROUND VOICE REJECTION ─────────────────────────
            // Filter 1: too short to be a real command
            val words = text.trim().split("\\s+".toRegex())
            if (words.size < MIN_COMMAND_WORDS &&
                !VoiceInputFilter.isSessionStopPhrase(text)) {
                Log.d(TAG, "Rejected (too short): '$text'")
                handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
                return
            }

            // Filter 2: stop session phrases
            val isStopCommand = VoiceInputFilter.isSessionStopPhrase(text)
            if (isStopCommand) {
                Log.d(TAG, "Stop command detected: '$text'")
                endSession(silent = false)
                return
            }

            // Filter 3: sounds like background noise / not directed at Gideon
            // If the text is pure punctuation or very low confidence phrasing,
            // skip it. Heuristic: real commands have at least one verb or
            // question word. We check for common "stray sentence" patterns.
            if (VoiceInputFilter.isFillerWord(text)) {
                Log.d(TAG, "Rejected (filler word): '$text'")
                handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
                return
            }

            // ── OPTION C: AMBIGUITY RE-CONFIRMATION ───────────────
            // If the recognized text doesn't look like it was directed
            // at Gideon — no question word, no verb, no real structure —
            // ask once before acting, rather than processing background
            // speech or overheard conversation as a command.
            if (VoiceInputFilter.isAmbiguous(text)) {
                val sm = core?.speechManager
                if (sm != null) {
                    sm.onSpeechDone = {
                        setupCoreCallbacks()
                        handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
                    }
                    sm.speak("Sorry, were you talking to me?")
                } else {
                    handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
                }
                return
            }

            // reset session timeout — user is actively speaking
            handler.removeCallbacks(sessionTimeoutRunnable)
            handler.postDelayed(sessionTimeoutRunnable, SESSION_TIMEOUT_MS)

            // ── CHECK OFFLINE COMMANDS FIRST ─────────────────────────
            // This was the bug: voice session was bypassing offline commands
            // entirely and sending everything to the server — including
            // "flashlight on", "open WhatsApp", "lock my phone", etc.
            // Same priority order as GideonCore.sendMessage():
            // offline handler first, streaming server only if not handled.
            val offlineResult = core?.offlineCommandHandler?.handle(text)
            if (offlineResult?.handled == true) {
                Log.d(TAG, "Offline command handled locally: '$text'")
                transitionTo(VoiceState.SPEAKING)
                val prefs = getSharedPreferences("gideon_settings", android.content.Context.MODE_PRIVATE)
                if (offlineResult.speak && prefs.getBoolean("voice_enabled", true)) {
                    val sm2 = core?.speechManager
                    if (sm2 != null) {
                        sm2.onSpeechDone = {
                            setupCoreCallbacks()
                            if (sessionActive) {
                                transitionTo(VoiceState.LISTENING)
                                handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
                            }
                        }
                        sm2.speak(offlineResult.response)
                    }
                } else {
                    // no speech — just loop back to listen
                    transitionTo(VoiceState.LISTENING)
                    handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
                }
                sendLocalBroadcast("com.gideon.bridge.GIDEON_REPLY", "reply", offlineResult.response)
                sendLocalBroadcast("com.gideon.bridge.WAKE_COMMAND", "command", text)
                return
            }

            // Phase 4: check if predictive processor already started
            // a stream for this query — if similarity is high enough,
            // reuse it (huge latency win). Otherwise start fresh below.
            val reusingPrewarm = predictive?.onFinal(text) == true

            // STREAMING PATH: send to /stream endpoint so TTS starts
            // on the first sentence while the rest is still generating.
            // Each sentence chunk arrives via onSentence and is enqueued
            // to TTSQueue for sequential playback.
            transitionTo(VoiceState.THINKING)
            sendLocalBroadcast("com.gideon.bridge.WAKE_COMMAND", "command", text)

            val sm = core?.speechManager ?: run {
                core?.sendMessage(text)   // fallback if speechManager unavailable
                return
            }

            // create a fresh TTSQueue for this response
            ttsQueue?.flush()
            ttsQueue = TTSQueue(sm) {
                // queue empty = all sentences played = reply complete
                // loop back to listen for next command
                if (sessionActive) {
                    Log.d(TAG, "TTSQueue drained — looping to listen")
                    transitionTo(VoiceState.LISTENING)
                    handler.removeCallbacks(sessionTimeoutRunnable)
                    handler.postDelayed(sessionTimeoutRunnable, SESSION_TIMEOUT_MS)
                    handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
                }
            }
            val queue = ttsQueue!!

            // only start a new stream if the pre-warm isn't being reused
            if (!reusingPrewarm) {
                streamingClient?.streamMessage(text)
            } else {
                Log.d(TAG, "Reusing pre-warmed stream — skipping new request")
            }
            streamingClient?.onSentence = { sentence ->
                queue.enqueue(sentence)
                // broadcast each sentence so chat UI updates progressively
                sendLocalBroadcast("com.gideon.bridge.GIDEON_REPLY", "reply", sentence)
            }
            streamingClient?.onActionTrigger = { action ->
                // run action on main thread
                handler.post {
                    try {
                        // was: built a fresh OfflineCommandHandler and
                        // called it directly, which meant every voice
                        // command skipped the JSON tool-call check that
                        // lives in GideonClient.executeActionTrigger().
                        // That's why typed commands could reach the new
                        // tools (sms, calendar, filesearch, etc) but the
                        // same request said by voice silently did
                        // nothing, it fell straight to the old phrase
                        // matcher, which has never heard of JSON.
                        GideonClient.executeActionTrigger(action)
                    } catch (e: Exception) { e.printStackTrace() }
                }
            }
            streamingClient?.onError = { errMsg ->
                updateNotification("Listening...")
                handler.postDelayed({ startSessionCapture() }, MIC_HANDOVER_MS)
                Log.e(TAG, "Stream error: $errMsg")
            }
            streamingClient?.onFullReply = { full ->
                // save to chat history via broadcast
                sendLocalBroadcast("com.gideon.bridge.GIDEON_REPLY_FULL", "reply", full)
            }
        }

    // The old onError(error: Int) SpeechRecognizer handler is gone —
    // there's no separate recognizer to error out anymore.
    // VoskStreamingTranscriber already catches its own exceptions
    // internally and returns an empty string rather than throwing,
    // which collapses cleanly into the same "empty transcript, listen
    // again" branch in onSpeechEnd above. One fewer error path to
    // keep in sync, not a capability that got quietly dropped.

    // ── AMBIGUITY DETECTION ──────────────────────────────────────
    // Returns true if the recognized text is likely NOT a direct
    // command to Gideon — background conversation, overheard speech,
    // or sentence fragments that don't parse as questions or commands.
    // Uses lightweight heuristics, not ML, so it's fast and offline.
    // isAmbiguous() moved to VoiceInputFilter (shared with
    // MainActivityVoice.kt's manual mic-tap path — see that file).

    // ── SESSION END ───────────────────────────────────────────────
    private fun endSession(silent: Boolean) {
        Log.d(TAG, "Session ending (silent=$silent)")
        transitionTo(VoiceState.IDLE)
        commandRetryCount  = 0
        streamingClient?.cancel()
        predictive?.reset()
        ttsQueue?.flush()
        ttsQueue = null
        audioCaptureEngine?.stop()

        handler.removeCallbacks(sessionTimeoutRunnable)
        handler.removeCallbacks(captureWatchdog)
        handler.removeCallbacks(midSessionReminderRunnable)
        voskTranscriber?.reset()

        sendLocalBroadcast("com.gideon.bridge.SESSION_ENDED")
        updateNotification("Waiting for Hey Gideon...")

        if (!silent) {
            val farewell = SESSION_END_PHRASES.random()
            val sm = core?.speechManager
            if (sm != null) {
                sm.onSpeechDone = {
                    setupCoreCallbacks()
                    handler.postDelayed({ resumeWakeWordListening() }, MIC_HANDOVER_MS)
                }
                sm.speak(farewell)
            } else {
                handler.postDelayed({ resumeWakeWordListening() }, MIC_HANDOVER_MS)
            }
        } else {
            handler.postDelayed({ resumeWakeWordListening() }, MIC_HANDOVER_MS)
        }
    }

    private fun resumeWakeWordListening() {
        commandRetryCount = 0
        voskTranscriber?.reset()
        if (state != VoiceState.IDLE) transitionTo(VoiceState.IDLE)
        if (voskModel != null) startListening()
    }

    // ── WAKE LOCK ─────────────────────────────────────────────────
    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock?.release()
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, "Gideon:WakeWordLock"
            )
            wakeLock?.acquire(10 * 60 * 1000L)
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun renewWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, "Gideon:WakeWordLock"
            )
            wakeLock?.acquire(10 * 60 * 1000L)
        } catch (e: Exception) { e.printStackTrace() }
    }

    // ── NOTIFICATION ──────────────────────────────────────────────
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Gideon Wake Word",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Listens for Hey Gideon"
                setShowBadge(false)
                setSound(null, null)
            }
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Gideon")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun updateNotification(text: String) {
        try {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification(text))
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun startForegroundSafely(text: String) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(text),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification(text))
            }
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                startForeground(NOTIFICATION_ID, buildNotification("Active"))
            } catch (e2: Exception) { e2.printStackTrace() }
        }
    }

    // ── BROADCAST HELPERS ─────────────────────────────────────────
    private fun sendLocalBroadcast(action: String) {
        try {
            sendBroadcast(Intent(action).apply { setPackage(packageName) })
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun sendLocalBroadcast(action: String, key: String, value: String) {
        try {
            sendBroadcast(Intent(action).apply {
                setPackage(packageName)
                putExtra(key, value)
            })
        } catch (e: Exception) { e.printStackTrace() }
    }

    // ── SERVICE LIFECYCLE ─────────────────────────────────────────
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafely("Waiting for Hey Gideon...")
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        try {
            val restartIntent = Intent(applicationContext, WakeWordService::class.java)
            val pending = PendingIntent.getService(
                applicationContext, 1, restartIntent,
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            )
            val alarm = getSystemService(ALARM_SERVICE) as android.app.AlarmManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarm.setExactAndAllowWhileIdle(
                    android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    android.os.SystemClock.elapsedRealtime() + 1000,
                    pending
                )
            } else {
                alarm.set(
                    android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    android.os.SystemClock.elapsedRealtime() + 1000,
                    pending
                )
            }
        } catch (e: Exception) { e.printStackTrace() }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        instance = null
        handler.removeCallbacksAndMessages(null)
        // GideonSocket.disconnect() removed from here — this was the
        // actual root cause of the backend-reported reconnect gap.
        // This service can die for reasons that have nothing to do
        // with wanting the socket gone (OS killing background
        // services under memory pressure, common on exactly the
        // low-budget devices this app targets). Worse, even a
        // deliberate wake-word-disable shouldn't kill the socket —
        // typed chat, workspaces, and permission cards all depend on
        // it too, independent of voice. The socket's lifecycle is no
        // longer tied to this service's at all; see GideonSocket.kt
        // and MainActivity.onStart() for where connect() is now
        // called defensively instead.
        try {
            speechService?.stop()
            speechService      = null
            voskModel?.close()
            voskModel          = null
            voskTranscriber?.close()
            voskTranscriber    = null
            sttClient?.shutdown()
            sttClient          = null
            streamingClient?.shutdown()
            streamingClient    = null
            predictive         = null
            audioCaptureEngine?.stop()
            audioCaptureEngine = null
            ttsQueue?.shutdown()
            ttsQueue           = null
            core?.shutdown()
            core               = null
            state              = VoiceState.IDLE
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (e: Exception) { e.printStackTrace() }
        super.onDestroy()
    }
}