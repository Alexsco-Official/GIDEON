package com.gideon.bridge

import android.util.Log

// ================================================================
// PHASE 4 — PREDICTIVE PROCESSOR
// ----------------------------------------------------------------
// Watches partial transcripts from SpeechRecognizer and starts the
// LLM request BEFORE the user finishes speaking, when confidence
// is high enough. This cuts perceived latency by 200-500ms because
// by the time the final transcript arrives, the server is already
// generating the response.
//
// How it works:
//   1. onPartialResult() is called many times as the user speaks
//   2. PredictiveProcessor evaluates each partial for confidence
//   3. If a partial looks like a complete thought, it pre-warms
//      the /stream connection speculatively
//   4. When the final transcript arrives:
//      - If it matches the pre-warmed query closely → use the
//        already-in-flight stream (huge latency win)
//      - If it diverges → cancel the speculative stream and start
//        a fresh one with the real final transcript
//
// Similarity threshold is intentionally conservative (0.75) to
// avoid acting on wrong partial transcripts. Better to miss a
// pre-warm than to answer the wrong question.
// ================================================================
class PredictiveProcessor(
    private val context: android.content.Context,
    private val streamingClient: StreamingLLMClient,
) {
    companion object {
        private const val TAG = "PredictiveProcessor"

        // partial must contain at least this many words to pre-warm
        private const val MIN_WORDS_TO_PREWARM = 4

        // similarity ratio (0.0-1.0) required for pre-warm to be reused
        private const val REUSE_THRESHOLD = 0.75f

        // minimum time between pre-warm attempts (avoid spamming server)
        private const val PREWARM_COOLDOWN_MS = 1_500L

        // phrases that strongly signal the user is done speaking —
        // high confidence to pre-warm on these
        private val COMPLETE_THOUGHT_ENDINGS = setOf(
            "?", "please", "now", "today", "me", "this", "that",
            "it", "them", "us", "you", "here", "there"
        )
    }

    private var prewarmedQuery:    String = ""
    private var isPrewarmed:       Boolean = false
    private var lastPrewarmTimeMs: Long    = 0L

    // ── ON PARTIAL RESULT ─────────────────────────────────────────
    // Called by WakeWordService whenever a partial transcript arrives.
    // Evaluates whether to start the LLM request speculatively.
    fun onPartial(partial: String) {
        if (partial.isBlank()) return

        val words = partial.trim().split("\\s+".toRegex())
        if (words.size < MIN_WORDS_TO_PREWARM) return

        // don't pre-warm too frequently
        val now = System.currentTimeMillis()
        if (now - lastPrewarmTimeMs < PREWARM_COOLDOWN_MS) return

        // check if partial looks like a complete thought
        val lastWord = words.last().lowercase().trimEnd('.', ',', '!')
        val looksComplete = COMPLETE_THOUGHT_ENDINGS.contains(lastWord) ||
                            partial.endsWith("?") ||
                            words.size >= 8

        if (!looksComplete) return

        // don't re-warm the same query
        if (similarity(partial, prewarmedQuery) > REUSE_THRESHOLD) return

        Log.d(TAG, "Pre-warming on partial: '$partial'")
        prewarmedQuery    = partial
        isPrewarmed       = true
        lastPrewarmTimeMs = now

        // start the speculative stream — sentences will be buffered
        // in TTSQueue until onFinal() decides whether to use them
        streamingClient.streamMessage(partial)
    }

    // ── ON FINAL RESULT ───────────────────────────────────────────
    // Called when SpeechRecognizer returns the final transcript.
    // Decides whether the pre-warmed stream is close enough to reuse.
    // Returns true if the pre-warm is being reused (caller should
    // NOT start a new stream). Returns false if caller must start fresh.
    fun onFinal(finalTranscript: String): Boolean {
        if (!isPrewarmed) return false

        val sim = similarity(finalTranscript, prewarmedQuery)
        Log.d(TAG, "Final vs pre-warm similarity: ${"%.2f".format(sim)} " +
                   "('$finalTranscript' vs '$prewarmedQuery')")

        return if (sim >= REUSE_THRESHOLD) {
            // pre-warmed stream is close enough — reuse it
            Log.d(TAG, "Reusing pre-warm stream (similarity ${"%.2f".format(sim)})")
            isPrewarmed    = false
            prewarmedQuery = ""
            true
        } else {
            // final transcript diverged — cancel speculative stream
            // and let the caller start a fresh one
            Log.d(TAG, "Discarding pre-warm (diverged). Starting fresh.")
            streamingClient.cancel()
            isPrewarmed    = false
            prewarmedQuery = ""
            false
        }
    }

    // ── RESET ─────────────────────────────────────────────────────
    // Call when the session ends or a stop command is detected.
    fun reset() {
        if (isPrewarmed) {
            streamingClient.cancel()
        }
        isPrewarmed    = false
        prewarmedQuery = ""
        Log.d(TAG, "Reset")
    }

    // ── SIMILARITY ────────────────────────────────────────────────
    // Lightweight word-overlap similarity — fast, no ML needed.
    // Returns 0.0 (no overlap) to 1.0 (identical).
    private fun similarity(a: String, b: String): Float {
        if (a.isBlank() || b.isBlank()) return 0f
        val wordsA = a.lowercase().split("\\s+".toRegex()).toSet()
        val wordsB = b.lowercase().split("\\s+".toRegex()).toSet()
        val intersection = wordsA.intersect(wordsB).size
        val union        = wordsA.union(wordsB).size
        return if (union == 0) 0f else intersection.toFloat() / union.toFloat()
    }
}
