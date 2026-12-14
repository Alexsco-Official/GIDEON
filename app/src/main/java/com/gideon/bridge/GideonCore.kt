package com.gideon.bridge

import android.content.Context
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

class GideonCore(private val context: Context) {

    companion object {
        // Spoken while a network call is in flight so the user hears
        // something immediately instead of waiting in silence.
        // speakSilent() is used — no chat bubble, no word-sync animation.
        private val THINKING_PHRASES = listOf(
            "Let me check that for you.",
            "One moment.",
            "Give me a second.",
            "On it.",
            "Looking into that.",
            "Sure, just a moment.",
            "Right, let me think.",
            "Checking now."
        )
    }

    // ─── BACKGROUND EXECUTOR ──────────────────────────────────────
    // sendMessage() does real work (PackageManager, camera, file IO)
    // through OfflineCommandHandler. Running that on the main thread
    // risks blocking the UI long enough to trigger an ANR dialog.
    // All message processing now runs on a background thread, and
    // callbacks are posted back to the main thread where needed.
    private val executor    = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    // ─── CONTROLLERS ──────────────────────────────────────────────
    val voiceController      = VoiceController(context)
    val memoryManager        = MemoryManager(context)
    val offlineCommandHandler = OfflineCommandHandler(context)
    val intentDetector       = IntentDetector()
    val personalityManager   = PersonalityManager(context)
    val conversationController = ConversationController(
        context, memoryManager, personalityManager
    )
    val notificationController = NotificationController(context)

    val speechManager get() = voiceController.speechManager

    // ─── PROACTIVE MONITORING ─────────────────────────────────────
    private val monitorHandler      = Handler(Looper.getMainLooper())
    private var batteryWarningGiven = false

    private val monitorRunnable = object : Runnable {
        override fun run() {
            checkBatteryProactively()
            monitorHandler.postDelayed(this, 5 * 60 * 1000L)
        }
    }

    // ─── CALLBACKS ────────────────────────────────────────────────
    var onReplyReceived: ((String) -> Unit)? = null
        set(value) {
            field = value
            conversationController.onReplyReceived = value
        }

    var onThinking: (() -> Unit)? = null
        set(value) {
            field = value
            conversationController.onThinking = value
        }

    var onError: ((String) -> Unit)? = null
        set(value) {
            field = value
            conversationController.onError = value
        }

    // ─── INIT ─────────────────────────────────────────────────────
    init {
        GideonNotificationService.onNotification = { notification ->
            val speech = notification.toSpeech()
            voiceController.speakShort(speech)
        }

        val strictController = StrictModeController(context)
        if (strictController.getLevel() != StrictModeController.LEVEL_OFF) {
            strictController.start()
        }

        monitorHandler.postDelayed(monitorRunnable, 60000L)
    }

    // ─── STREAMING PIPELINE ───────────────────────────────────────
    // Phase 1: the manual mic-tap / typed-chat path previously went
    // through ConversationController.sendMessage() — a single blocking
    // HTTP call that waited for the ENTIRE reply before anything was
    // shown or spoken. WakeWordService already had a much faster
    // sentence-streaming pipeline (StreamingLLMClient + TTSQueue) that
    // only the "Hey Gideon" path used. This brings that same pipeline
    // here so every entry point — wake word, mic button, typed text —
    // feels the same instead of the manual paths feeling noticeably
    // slower and more "chunky."
    //
    // Lazily created because StreamingLLMClient/TTSQueue aren't needed
    // until the first network-routed message.
    private var streamingClient: StreamingLLMClient? = null
    private var ttsQueue: TTSQueue? = null

    // Fired once per arriving sentence chunk, in addition to
    // onReplyReceived (which still fires once with the full reply, for
    // chat history / callers that don't care about progressive text).
    // Optional — existing callers that don't set this see no change.
    var onReplyChunk: ((String) -> Unit)? = null

    private fun ensureStreamingPipeline() {
        if (streamingClient == null) {
            streamingClient = StreamingLLMClient(context)
        }
    }

    // ─── SEND MESSAGE ─────────────────────────────────────────────
    // Runs on a background thread to avoid blocking the main thread
    // with PackageManager, camera, and file IO from OfflineCommandHandler,
    // which was the root cause of the ANR "Gideon isn't responding" dialog.
    fun sendMessage(input: String) {
        if (input.isBlank()) return

        executor.execute {
            try {
                // agent-level tasks
                val agentController = AgentController(context)
                val plan = agentController.buildPlan(input)
                if (plan != null) {
                    mainHandler.post { onThinking?.invoke() }
                    agentController.executePlan(
                        plan,
                        onStepUpdate = { step ->
                            mainHandler.post { onReplyReceived?.invoke(step) }
                        },
                        onComplete = { summary ->
                            mainHandler.post {
                                onReplyReceived?.invoke(summary)
                                // bug fix: this used to speak unconditionally —
                                // every other path (offline commands, streaming)
                                // already respects the voice_enabled setting,
                                // this one didn't
                                val prefs = context.getSharedPreferences(
                                    "gideon_settings", Context.MODE_PRIVATE
                                )
                                if (prefs.getBoolean("voice_enabled", true)) {
                                    speechManager.speak(summary)
                                }
                            }
                        }
                    )
                    return@execute
                }

                // offline commands — these run in background now so
                // PackageManager scans don't block the UI thread
                //
                // DELIBERATE DECISION, not an oversight: this runs
                // BEFORE the network path and returns immediately on a
                // match, meaning matched commands (currently: "open
                // <app>" style requests — WhatsApp, Instagram, Chrome,
                // etc.) never reach the backend and never get a
                // permission.required confirmation card, even though
                // the same phrase COULD be routed through the backend's
                // action.execute flow instead. Confirmed intentional:
                // opening an app is equivalent in risk to tapping its
                // icon on the home screen — no data sent, nothing
                // destructive/financial. If OfflineCommandHandler's
                // scope ever grows to include anything riskier
                // (sending messages, calls, deleting files), this
                // decision needs to be revisited — the safety argument
                // here depends entirely on the current scope staying
                // low-risk.
                val result = offlineCommandHandler.handle(input)
                if (result.handled) {
                    val prefs = context.getSharedPreferences(
                        "gideon_settings", Context.MODE_PRIVATE
                    )
                    val voiceEnabled = prefs.getBoolean("voice_enabled", true)
                    mainHandler.post {
                        if (result.speak && voiceEnabled) {
                            speechManager.speak(result.response)
                        }
                        onReplyReceived?.invoke(result.response)
                    }
                    return@execute
                }

                // network path — speak engagement phrase immediately
                // so the user isn't staring at silence during the
                // round trip to the server. This gets ducked the
                // moment the first real sentence chunk arrives (see
                // below) rather than always playing to completion.
                val phrase = THINKING_PHRASES.random()
                var fillerDucked = false
                mainHandler.post {
                    onThinking?.invoke()
                    speechManager.speakSilent(phrase)
                }

                ensureStreamingPipeline()
                val client = streamingClient!!

                val prefs = context.getSharedPreferences(
                    "gideon_settings", Context.MODE_PRIVATE
                )
                val voiceEnabled = prefs.getBoolean("voice_enabled", true)

                // fresh queue for this response; drain callback restores
                // the normal "assistant finished speaking" signal that
                // callers already listen for via speechManager.onSpeechDone
                ttsQueue?.flush()
                ttsQueue = TTSQueue(speechManager) {
                    mainHandler.post { speechManager.onSpeechDone?.invoke() }
                }
                val queue = ttsQueue!!

                client.onSentence = { sentence ->
                    if (voiceEnabled) {
                        if (!fillerDucked) {
                            fillerDucked = true
                            // cut the filler phrase off cleanly (no
                            // premature onSpeechDone) right as the
                            // real reply starts arriving
                            speechManager.stopSilently()
                        }
                        queue.enqueue(sentence)
                    }
                    mainHandler.post { onReplyChunk?.invoke(sentence) }
                }
                client.onActionTrigger = { action ->
                    executor.execute {
                        try {
                            // was: called offlineCommandHandler.handle(action)
                            // directly, a third independent path that
                            // never got the JSON tool-call fix applied
                            // to WakeWordService's version of this same
                            // callback. Since this class owns its own
                            // separate StreamingLLMClient instance
                            // (line ~118), fixing WakeWordService never
                            // touched this one, manual mic-tap sessions
                            // (which route through here via
                            // GideonViewModel -> GideonCore) kept
                            // hitting the old phrase-matcher directly,
                            // JSON tool calls included, no matter how
                            // many other paths got fixed.
                            GideonClient.executeActionTrigger(action)
                        }
                        catch (e: Exception) { e.printStackTrace() }
                    }
                }
                client.onError = { errMsg ->
                    mainHandler.post { onError?.invoke(errMsg) }
                }
                client.onFullReply = { full ->
                    mainHandler.post { onReplyReceived?.invoke(full) }
                }

                client.streamMessage(input)

            } catch (e: Exception) {
                e.printStackTrace()
                mainHandler.post {
                    onError?.invoke("Something went wrong. Please try again.")
                }
            }
        }
    }

    // ─── SPEAK ────────────────────────────────────────────────────
    // FIX: starts Android TTS immediately so the user hears something
    // within milliseconds, then plays Gideon Voice when it arrives.
    // Previously there was 2-4 seconds of silence while waiting for
    // the backend TTS response on slow connections.
    fun speak(text: String) {
        var played = false  // single guard — only ONE voice plays, ever

        // Start Android TTS immediately for zero-delay feedback.
        // If Edge TTS arrives before Android TTS finishes, we stop
        // Android TTS and switch to Edge TTS cleanly. If Edge TTS
        // never arrives (network issue), Android TTS plays to the end.
        speechManager.speakWithAndroidTts(text)

        GideonClient.requestTTS(
            text = text,
            onAudio = { bytes ->
                if (!played) {
                    played = true
                    // Stop Android TTS immediately — it's still speaking
                    // but Edge TTS has arrived and sounds better.
                    // stopSilently() stops without triggering onSpeechDone
                    // so the ViewModel doesn't get a premature "done" signal
                    speechManager.stopSilently()
                    speechManager.playAudioBytes(bytes) {
                        speechManager.onSpeechDone?.invoke()
                    }
                }
                // if played is already true (shouldn't happen), discard
            },
            onFallback = {
                // Edge TTS failed — Android TTS is already playing, let it finish
                // Mark played=true so if onAudio somehow arrives late, it's ignored
                played = true
            }
        )

        // If Edge TTS never arrives, Android TTS will finish and call
        // onSpeechDone naturally — ViewModel status updates correctly
    }

    // ─── INTERRUPT ────────────────────────────────────────────────
    fun interrupt() { voiceController.interrupt() }

    // ─── STOP SILENTLY ────────────────────────────────────────────
    fun stopSilently() { voiceController.stopSilently() }

    // ─── IS SPEAKING ──────────────────────────────────────────────
    fun isSpeaking(): Boolean = voiceController.isSpeaking()

    // ─── WELCOME MESSAGE ──────────────────────────────────────────
    fun getWelcomeMessage(): String = personalityManager.buildWelcomeMessage()

    // ─── PROACTIVE BATTERY CHECK ──────────────────────────────────
    private fun checkBatteryProactively() {
        try {
            val bm = context.getSystemService(Context.BATTERY_SERVICE)
                as BatteryManager
            val level      = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val isCharging = bm.isCharging

            val prefs = context.getSharedPreferences(
                "gideon_settings", Context.MODE_PRIVATE
            )
            if (!prefs.getBoolean("voice_enabled", true)) return

            when {
                level <= 10 && !isCharging && !batteryWarningGiven -> {
                    batteryWarningGiven = true
                    val name = personalityManager.getNickname()
                    voiceController.speakShort(
                        "$name, critical battery warning. " +
                        "Only $level percent remaining. " +
                        "Please charge your phone immediately."
                    )
                }
                level <= 20 && !isCharging && !batteryWarningGiven -> {
                    batteryWarningGiven = true
                    val name = personalityManager.getNickname()
                    voiceController.speakShort(
                        "$name, your battery is at $level percent. " +
                        "You should charge your phone soon."
                    )
                }
                level <= 5 && !isCharging -> { batteryWarningGiven = false }
                level > 25 || isCharging  -> { batteryWarningGiven = false }
            }
        } catch (e: Exception) { e.printStackTrace() }
    }

    // ─── SHUTDOWN ─────────────────────────────────────────────────
    fun shutdown() {
        monitorHandler.removeCallbacks(monitorRunnable)
        executor.shutdown()
        voiceController.shutdown()
        conversationController.shutdown()
        ttsQueue?.shutdown()
        try { streamingClient?.cancel() } catch (e: Exception) { e.printStackTrace() }
    }
}
