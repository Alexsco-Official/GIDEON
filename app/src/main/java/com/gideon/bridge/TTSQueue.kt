package com.gideon.bridge

import android.util.Log
import kotlinx.coroutines.*
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

// ================================================================
// PHASE 2 — TTS QUEUE
// ----------------------------------------------------------------
// Receives sentence chunks from StreamingLLMClient one at a time
// and plays them sequentially via GideonCore.speak(). This creates
// the "streaming voice" effect — sentence 1 is already playing while
// sentences 2, 3... are still arriving from the server.
//
// Key behaviors:
//   - enqueue() adds a sentence; playback starts immediately if idle
//   - flush() discards all pending sentences (for interruptions)
//   - Each sentence plays fully before the next one starts
//   - The queue drains automatically; caller only needs to enqueue
// ================================================================
class TTSQueue(
    private val speechManager: SpeechManager,
    private val onQueueEmpty: (() -> Unit)? = null
) {
    companion object {
        private const val TAG = "TTSQueue"
    }

    private val queue      = LinkedBlockingQueue<String>()
    private val isPlaying  = AtomicBoolean(false)
    private val isFlushed  = AtomicBoolean(false)
    private val scope      = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val mainThread = android.os.Handler(android.os.Looper.getMainLooper())

    // ── ENQUEUE ───────────────────────────────────────────────────
    // Called by StreamingLLMClient.onSentence for each arriving chunk.
    fun enqueue(sentence: String) {
        if (sentence.isBlank()) return
        if (isFlushed.get()) return  // discard if flushed mid-stream

        Log.d(TAG, "Enqueue: ${sentence.take(50)}...")
        queue.offer(sentence)

        // start playing if not already
        if (isPlaying.compareAndSet(false, true)) {
            playNext()
        }
    }

    // ── PLAY NEXT ─────────────────────────────────────────────────
    private fun playNext() {
        val sentence = queue.poll()
        if (sentence == null || isFlushed.get()) {
            isPlaying.set(false)
            if (!isFlushed.get()) {
                Log.d(TAG, "Queue empty")
                mainThread.post { onQueueEmpty?.invoke() }
            }
            return
        }

        Log.d(TAG, "Playing: ${sentence.take(50)}...")

        // Use GideonCore.speak() which handles the Android TTS →
        // Gideon Voice handoff logic. We override onSpeechDone
        // temporarily to advance the queue when this sentence finishes.
        val previousDone = speechManager.onSpeechDone

        speechManager.onSpeechDone = {
            // restore the original callback
            speechManager.onSpeechDone = previousDone

            if (isFlushed.get()) {
                isPlaying.set(false)
            } else {
                // play the next sentence in the queue
                playNext()
            }
        }

        var played = false

        // Start Android TTS immediately — zero wait for the user
        speechManager.speakWithAndroidTts(sentence)

        // Request Gideon Voice in parallel — if it arrives before
        // Android TTS finishes, switch to it cleanly
        GideonClient.requestTTS(
            text    = sentence,
            onAudio = { bytes ->
                if (!played) {
                    played = true
                    speechManager.stopSilently()   // stop Android TTS
                    speechManager.playAudioBytes(bytes) {
                        speechManager.onSpeechDone?.invoke()
                    }
                }
            },
            onFallback = {
                // Gideon Voice failed — Android TTS is already handling it
                played = true
            }
        )
    }

    // ── FLUSH ─────────────────────────────────────────────────────
    // Call when the user interrupts Gideon mid-sentence.
    // Stops current playback immediately and discards all pending sentences.
    fun flush() {
        Log.d(TAG, "Flush — discarding ${queue.size} pending sentences")
        isFlushed.set(true)
        queue.clear()
        isPlaying.set(false)

        // stop current audio immediately
        try {
            speechManager.stopSilently()
        } catch (e: Exception) { e.printStackTrace() }
    }

    // ── RESUME ────────────────────────────────────────────────────
    // Call after flush() to allow the queue to accept new sentences again.
    fun resume() {
        isFlushed.set(false)
        Log.d(TAG, "Queue resumed")
    }

    // ── STATE ─────────────────────────────────────────────────────
    fun isBusy(): Boolean = isPlaying.get() || queue.isNotEmpty()

    fun pendingCount(): Int = queue.size

    // ── SHUTDOWN ──────────────────────────────────────────────────
    fun shutdown() {
        flush()
        scope.cancel()
    }
}
