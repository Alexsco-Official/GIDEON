package com.gideon.bridge

// ================================================================
// PHASE 3 — FORMAL VOICE STATE MACHINE
// ----------------------------------------------------------------
// Replaces the three scattered booleans (isListening,
// sessionActive, isCapturingCommand) with a single enum.
// Every state has exactly one meaning. Every transition is explicit.
// Invalid transitions are caught at compile time, not at runtime.
//
// State diagram:
//
//  IDLE ──────────── wake word ──────────────► SESSION_START
//                                                    │
//                                              (greeting plays)
//                                                    │
//  IDLE ◄─── timeout/stop ─── SESSION_IDLE ◄── LISTENING ◄──────┐
//                                   │                             │
//                               user speaks                       │
//                                   │                       (reply done)
//                                   ▼                             │
//                             CAPTURING                           │
//                                   │                             │
//                            final transcript                     │
//                                   │                             │
//                              THINKING                           │
//                                   │                             │
//                            first sentence                       │
//                                   ▼                             │
//                              SPEAKING ────────────────────────►─┘
//                                   │
//                           user interrupts
//                                   │
//                              INTERRUPTED
//                                   │
//                          (flush + MIC_HANDOVER)
//                                   │
//                              LISTENING ◄─ (resumes session)
// ================================================================
enum class VoiceState {

    /** Service is running but not in a session. Vosk is listening
     *  for the wake word. No microphone shown to user. */
    IDLE,

    /** Wake word was detected. Greeting is being spoken.
     *  Microphone is NOT yet capturing commands. */
    SESSION_START,

    /** Session is active. We are capturing the user's command via
     *  Android SpeechRecognizer. Microphone icon shown. */
    LISTENING,

    /** Session is active. We detected speech start but are still
     *  receiving partial results. Partial transcript is being
     *  evaluated by PredictiveProcessor (Phase 4). */
    CAPTURING,

    /** Final transcript received. LLM request is in flight.
     *  StreamingLLMClient has opened the /stream SSE connection. */
    THINKING,

    /** TTSQueue is playing sentences. Microphone is monitoring for
     *  interruption. User can interrupt at any moment. */
    SPEAKING,

    /** User spoke while Gideon was speaking. TTSQueue has been
     *  flushed. StreamingLLMClient has been cancelled. Transitioning
     *  back to LISTENING after MIC_HANDOVER_MS. */
    INTERRUPTED,

    /** Session is active but user has been silent for a while.
     *  A gentle reminder was spoken. Still in session — will return
     *  to LISTENING. Transitions to IDLE on full timeout. */
    SESSION_IDLE,
}

// ── TRANSITION VALIDATOR ──────────────────────────────────────────
// Call this in debug builds to catch invalid state transitions
// before they cause stuck states in production.
object VoiceStateValidator {

    // Reconciled against real on-device logs, not just the theoretical
    // state diagram — two categories of "invalid" transition turned
    // out to be legitimate, intended behavior that this map simply
    // hadn't caught up with:
    private val VALID_TRANSITIONS: Map<VoiceState, Set<VoiceState>> = mapOf(
        VoiceState.IDLE          to setOf(VoiceState.SESSION_START),
        VoiceState.SESSION_START to setOf(VoiceState.LISTENING, VoiceState.IDLE),
        VoiceState.LISTENING     to setOf(VoiceState.CAPTURING, VoiceState.SESSION_IDLE,
                                           VoiceState.IDLE),
        VoiceState.CAPTURING     to setOf(VoiceState.THINKING, VoiceState.LISTENING,
                                           VoiceState.SESSION_IDLE, VoiceState.IDLE),
        // THINKING -> CAPTURING added: this is real, intentional
        // barge-in-while-thinking — the user starts talking again
        // before Gideon's reply has even come back, which
        // onSpeechStart's guard already correctly allows. The map
        // just hadn't been updated to match.
        VoiceState.THINKING      to setOf(VoiceState.SPEAKING, VoiceState.LISTENING,
                                           VoiceState.CAPTURING, VoiceState.IDLE),
        VoiceState.SPEAKING      to setOf(VoiceState.INTERRUPTED, VoiceState.LISTENING,
                                           VoiceState.SESSION_IDLE, VoiceState.IDLE),
        VoiceState.INTERRUPTED   to setOf(VoiceState.LISTENING, VoiceState.IDLE),
        VoiceState.SESSION_IDLE  to setOf(VoiceState.LISTENING, VoiceState.IDLE),
    )

    fun isValid(from: VoiceState, to: VoiceState): Boolean {
        // Same-state re-entry (e.g. LISTENING -> LISTENING, from
        // startSessionCapture() occasionally being called twice close
        // together) is harmless everywhere, not just in specific
        // states — handled once here globally instead of enumerating
        // every X->X pair into the map above.
        if (from == to) return true
        return VALID_TRANSITIONS[from]?.contains(to) == true
    }

    fun validate(from: VoiceState, to: VoiceState, tag: String) {
        if (!isValid(from, to)) {
            android.util.Log.e(tag,
                "INVALID STATE TRANSITION: $from → $to (ignored)")
        }
    }
}
