package com.gideon.bridge

import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

// ================================================================
// VOSK STREAMING TRANSCRIBER
// ----------------------------------------------------------------
// Full-vocabulary transcription — the same bundled Vosk model used
// for wake-word detection, but WITHOUT the setGrammar() restriction
// that locks it to a handful of wake phrases. Fed directly from
// AudioCaptureEngine's capture loop via feed(), one PCM chunk at a
// time — this class never opens its own AudioRecord and never
// touches SpeechService or Android's SpeechRecognizer. That's what
// makes zero-handoff full-duplex actually possible: one microphone,
// held once, for an entire session, instead of pausing/resuming or
// swapping ownership between engines every single turn.
//
// Endpointing (deciding a phrase is "done") is still owned entirely
// by AudioCaptureEngine's existing RMS-based VAD, same as before —
// this class only transcribes whatever audio it's handed, it never
// decides when speech starts or stops.
//
// Same low-level org.vosk.Recognizer API and JSON shape the
// wake-word listener already uses in WakeWordService.kt —
// {"partial": "..."} while speech is ongoing, {"text": "..."} once
// finalized. Reusing that exact shape rather than inventing a new
// one, so anyone reading both files sees one consistent pattern.
// ================================================================
class VoskStreamingTranscriber(model: Model, sampleRate: Float = 16000.0f) {

    private val recognizer = Recognizer(model, sampleRate)

    /**
     * Feed one chunk of PCM audio — literally the same buffer
     * AudioCaptureEngine's capture loop already reads on every
     * iteration, passed through, not duplicated or re-captured.
     * Returns the current partial transcript (for PredictiveProcessor
     * to evaluate), or null if there's nothing new worth reporting.
     */
    fun feed(buffer: ShortArray, read: Int): String? {
        return try {
            recognizer.acceptWaveForm(buffer, read)
            val json = JSONObject(recognizer.partialResult)
            val partial = json.optString("partial", "").trim()
            partial.ifBlank { null }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Call once AudioCaptureEngine's VAD decides speech has ended —
     * flushes and returns the final transcript for that utterance.
     * Automatically resets internal state, ready for the next turn
     * without recreating the Recognizer (same reasoning as reusing
     * commandRecognizer across a session in the old code — avoiding
     * per-turn setup cost).
     */
    fun finalizeResult(): String {
        return try {
            val json = JSONObject(recognizer.finalResult)
            json.optString("text", "").trim()
        } catch (e: Exception) {
            e.printStackTrace()
            ""
        } finally {
            reset()
        }
    }

    /** Clears in-progress state between utterances within a session. */
    fun reset() {
        try { recognizer.reset() } catch (e: Exception) { e.printStackTrace() }
    }

    fun close() {
        try { recognizer.close() } catch (e: Exception) { e.printStackTrace() }
    }
}
