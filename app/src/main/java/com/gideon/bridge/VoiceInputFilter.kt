package com.gideon.bridge

// ================================================================
// VOICE INPUT FILTER — Phase 2
// ----------------------------------------------------------------
// Shared between WakeWordService (wake-word-triggered sessions) and
// MainActivityVoice (manual mic-tap sessions). This logic previously
// only existed inside WakeWordService as a private function, so the
// manual mic-tap path had no defense against filler words or
// background speech being sent straight to GideonCore as if they
// were real commands. Centralizing it here means future tuning only
// has to happen in one place instead of two copies drifting apart.
// ================================================================
object VoiceInputFilter {

    // Centralized here for the same reason the rest of this object
    // already exists — this list previously lived only inside
    // WakeWordService.kt as SESSION_STOP_PHRASES, while
    // MainActivityVoice.kt had its own separate, shorter set of
    // .contains() checks for roughly the same purpose. Two copies of
    // "what ends a conversation" drift apart over time — Wake Word's
    // version already had "stop", "bye", "go to sleep" that the
    // manual-tap path didn't. One list now, both paths use it.
    val sessionStopPhrases = setOf(
        "stop gideon", "goodbye gideon", "bye gideon",
        "stop listening", "go to sleep", "that's all gideon",
        "that will be all", "stop", "goodbye", "bye",
        "that's all", "thats all"
    )

    fun isSessionStopPhrase(text: String): Boolean {
        val lower = text.lowercase().trim()
        return sessionStopPhrases.any { phrase -> lower == phrase || lower.contains(phrase) }
    }

    // single-word utterances that are almost never real commands —
    // usually a stray sound or a reflexive "yeah"/"okay" picked up
    // by the mic rather than something directed at Gideon
    private val fillerWords = setOf(
        "hmm", "uh", "um", "ah", "oh", "yeah", "yep", "nope",
        "okay", "ok", "right", "sure", "no", "yes"
    )

    private val questionWords = setOf(
        "what", "who", "where", "when", "why", "how", "which",
        "can", "could", "will", "would", "should", "do", "does",
        "is", "are", "was", "were", "tell", "show", "open",
        "turn", "set", "play", "stop", "find", "search", "check"
    )

    private val commandVerbs = setOf(
        "open", "close", "turn", "set", "play", "stop", "find",
        "search", "check", "send", "call", "lock", "unlock",
        "dim", "brighten", "lower", "raise", "read", "show",
        "tell", "remind", "schedule", "cancel", "navigate"
    )

    // ── IS FILLER WORD ────────────────────────────────────────────
    // True for single-word noise like "um", "okay", "yeah".
    fun isFillerWord(text: String): Boolean {
        val lower = text.lowercase().trim()
        val words = lower.split("\\s+".toRegex())
        return words.size == 1 && fillerWords.contains(lower)
    }

    // ── IS AMBIGUOUS ──────────────────────────────────────────────
    // True when the recognized text doesn't look like it was directed
    // at Gideon — no question word, no verb, no real structure. Used
    // to ask "were you talking to me?" once before acting, rather
    // than treating overheard conversation as a command.
    fun isAmbiguous(text: String): Boolean {
        val lower = text.lowercase().trim()
        val words = lower.split("\\s+".toRegex())

        // very short and not a known command type — probably noise
        if (words.size < 2) return true

        // starts with a question word — clearly directed at Gideon
        if (questionWords.contains(words.first())) return false

        // contains a question mark — clearly a question
        if (text.contains("?")) return false

        // contains common command verbs anywhere
        if (words.any { commandVerbs.contains(it) }) return false

        // 2-4 words with no question word or verb — likely overheard
        // speech, e.g. "yeah that's good", "I think so", "no problem"
        if (words.size <= 4) {
            val hasVerb = words.any { w ->
                w.endsWith("ing") || w.endsWith("ed") ||
                commandVerbs.contains(w)
            }
            if (!hasVerb) return true
        }

        return false
    }
}
