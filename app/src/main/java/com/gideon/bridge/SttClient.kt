package com.gideon.bridge

import android.content.Context
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// ================================================================
// STT CLIENT — cloud transcription, races against local Vosk
// ----------------------------------------------------------------
// Vosk (VoskStreamingTranscriber) already produces a transcript the
// instant speech ends — free, offline, always available, but less
// accurate than a cloud model on longer/complex speech. This client
// fires the same captured audio to the backend in parallel with a
// SHORT, HARD-BOUNDED timeout. Whichever is ready first — or Vosk,
// if the cloud call is still pending when the timeout hits — is
// what actually gets used.
//
// The bound matters: this must never make a session feel less
// responsive than local-only Vosk did, even when online. If the
// timeout needs tuning later, tune it — don't remove it. An
// unbounded "wait for the best possible transcript" defeats the
// whole point of the full-duplex rework.
// ================================================================
class SttClient(private val context: Context) {

    companion object {
        private const val TAG = "SttClient"
        private const val BASE_URL = "https://binary-option-terminal-production-965b.up.railway.app"
        // Bumped from 1200ms after real-device testing showed every
        // single call timing out at that bound (see logs: "Cloud STT
        // unavailable, using local: timeout" on every attempt) — 1200ms
        // was a guess, not a measurement, and was clearly too tight for
        // real server-side transcription latency. 3000ms is still a
        // guess, just a more generous one — replace with a real number
        // once the backend dev provides actual P50/P95 latency for
        // /transcribe under normal load.
        private const val CLOUD_TIMEOUT_MS = 3000L
        // Was 1500ms — silently undermined the CLOUD_TIMEOUT_MS bump
        // above, since the underlying connection itself would cut the
        // request off at 1500ms regardless of what the outer coroutine
        // timeout allowed. Now matches CLOUD_TIMEOUT_MS so the outer
        // bound is actually the one that governs.
        private const val CONNECT_TIMEOUT_MS = 3000
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /**
     * [localFallback] is the transcript VoskStreamingTranscriber already
     * produced — pass it in already-computed, not lazily, since it costs
     * nothing extra (Vosk already ran during capture) and needs to be
     * ready the instant the timeout fires.
     *
     * onResult receives (text, source) — source is "cloud" or "local",
     * purely informational (useful for logging/debugging accuracy over
     * time), doesn't change how the text is used downstream.
     */
    fun transcribeOrFallback(
        pcmBytes: ByteArray,
        sampleRate: Int,
        localFallback: String,
        onResult: (text: String, source: String) -> Unit
    ) {
        scope.launch {
            val cloudResult = withTimeoutOrNull(CLOUD_TIMEOUT_MS) {
                requestCloudTranscription(pcmBytes, sampleRate)
            }
            val (text, source) =
                if (!cloudResult.isNullOrBlank()) cloudResult to "cloud"
                else localFallback to "local"

            withContext(Dispatchers.Main) { onResult(text, source) }
        }
    }

    private suspend fun requestCloudTranscription(pcmBytes: ByteArray, sampleRate: Int): String? =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL("$BASE_URL/transcribe?sample_rate=$sampleRate&format=pcm16")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/octet-stream")
                    setRequestProperty("X-Device-Id", GideonClient.getDeviceId())
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = CONNECT_TIMEOUT_MS
                    doOutput = true
                    doInput = true
                }
                conn.outputStream.use { it.write(pcmBytes) }

                if (conn.responseCode != 200) {
                    android.util.Log.d(TAG, "Cloud STT non-200: ${conn.responseCode}")
                    return@withContext null
                }
                val response = conn.inputStream.bufferedReader().readText()
                JSONObject(response).optString("transcript", "").trim().ifBlank { null }
            } catch (e: Exception) {
                // Expected and routine when offline or slow — this is
                // exactly the case the fallback exists for, not an error
                // worth alarming about.
                android.util.Log.d(TAG, "Cloud STT unavailable, using local: ${e.message}")
                null
            } finally {
                conn?.disconnect()
            }
        }

    fun shutdown() {
        scope.cancel()
    }
}
