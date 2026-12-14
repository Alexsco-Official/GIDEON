package com.gideon.bridge

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

// ================================================================
// PHASE 5 — AUDIO CAPTURE ENGINE
// ----------------------------------------------------------------
// This is the foundation of full-duplex voice. AudioRecord captures
// raw PCM audio continuously — the microphone NEVER turns off once
// a session starts. Instead of starting/stopping the mic between
// commands, we keep it running and use:
//
//   1. AcousticEchoCanceler (AEC) — hardware-level filter that
//      removes Gideon's own TTS output from the mic input so
//      Gideon cannot hear itself speaking.
//
//   2. NoiseSuppressor — reduces background noise.
//
//   3. Simple RMS energy VAD — detects when real speech starts
//      (energy rises above silence threshold) and stops (energy
//      drops back to silence level). Replaces the SpeechRecognizer
//      silence detection that was causing the mic to turn off.
//
//   4. Barge-in detection — if energy rises while Gideon is in
//      SPEAKING state, onBargeIn fires immediately so TTSQueue
//      can flush and Gideon stops talking.
//
// The mic going on/off you were seeing was caused by SpeechRecognizer
// managing its own mic lifecycle. AudioRecord gives us direct control
// so we decide when the mic starts and stops — which is: starts when
// session begins, stops when session ends. That's it.
// ================================================================
class AudioCaptureEngine(
    private val context: Context,
    private val onSpeechStart: () -> Unit,
    private val onSpeechEnd:   (ByteArray) -> Unit,  // raw PCM, kept for a future cloud-STT fallback path
    private val onBargeIn:     () -> Unit,            // user spoke during playback
    private val onRmsLevel:    (Float) -> Unit,       // for waveform animation
) {
    /**
     * Fired on every audio chunk WHILE inSpeech is true — including the
     * very first chunk that triggers speech-start. This is what makes
     * zero-handoff full-duplex possible: a live transcriber (Vosk)
     * gets fed directly from this single already-open AudioRecord
     * instead of needing its own separate mic hold. Deliberately kept
     * generic (raw buffer + read count, no Vosk import here) so this
     * engine doesn't need to know or care what's consuming the audio —
     * same separation of concerns as the other four callbacks above.
     */
    var onLiveAudioFrame: ((ShortArray, Int) -> Unit)? = null

    companion object {
        private const val TAG          = "AudioCapture"
        private const val SAMPLE_RATE  = 16_000   // Hz — matches Vosk requirement
        private const val CHANNEL_IN   = AudioFormat.CHANNEL_IN_MONO
        private const val ENCODING     = AudioFormat.ENCODING_PCM_16BIT

        // VAD thresholds — tuned for phone speaker distance
        // RMS value (0-32768 scale for 16-bit PCM)
        private const val SPEECH_THRESHOLD   = 800f    // above = speech
        private const val SILENCE_THRESHOLD  = 400f    // below = silence
        private const val SPEECH_START_FRAMES  = 3     // frames above threshold to confirm speech start
        private const val SPEECH_END_FRAMES    = 20    // frames below threshold to confirm speech end
        private const val BARGE_IN_THRESHOLD   = 600f  // lower = more sensitive barge-in
        private const val BARGE_IN_FRAMES      = 2     // frames to confirm barge-in
    }

    private val bufferSize = maxOf(
        AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_IN, ENCODING) * 2,
        3200  // ~100ms at 16kHz mono 16bit
    )

    private var audioRecord: AudioRecord? = null
    private var aec:         AcousticEchoCanceler? = null
    private var ns:          NoiseSuppressor?       = null

    private val isRunning    = AtomicBoolean(false)
    private val isSpeaking   = AtomicBoolean(false)  // true = Gideon is talking
    private val executor     = Executors.newSingleThreadExecutor()
    private val mainHandler  = Handler(Looper.getMainLooper())

    // VAD state
    private var speechFrames   = 0
    private var silenceFrames  = 0
    private var inSpeech       = false
    private var bargeInFrames  = 0

    // accumulate PCM bytes for the current utterance
    private val speechBuffer = mutableListOf<Byte>()

    // ── START ─────────────────────────────────────────────────────
    fun start() {
        if (isRunning.getAndSet(true)) return
        Log.d(TAG, "Starting permanent microphone capture")
        openAudioRecord()
        executor.execute { captureLoop() }
    }

    private fun openAudioRecord() {
        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                CHANNEL_IN,
                ENCODING,
                bufferSize
            )

            val audioSessionId = audioRecord!!.audioSessionId

            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(audioSessionId)
                aec?.enabled = true
                Log.d(TAG, "AEC enabled (hardware echo cancellation active)")
            } else {
                Log.w(TAG, "AEC not available on this device")
            }

            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(audioSessionId)
                ns?.enabled = true
            }

            audioRecord!!.startRecording()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start AudioRecord: ${e.message}")
        }
    }

    // ── CAPTURE LOOP ──────────────────────────────────────────────
    // Runs permanently on a background thread while session is active.
    // Reads raw PCM, computes RMS energy, runs VAD logic, detects
    // barge-in, and fires callbacks to WakeWordService.
    private fun captureLoop() {
        val buffer = ShortArray(bufferSize / 2)

        while (isRunning.get()) {
            val read = audioRecord?.read(buffer, 0, buffer.size) ?: break
            if (read <= 0) continue

            // compute RMS energy for this frame
            val rms = computeRms(buffer, read)
            mainHandler.post { onRmsLevel(rms) }

            // ── BARGE-IN DETECTION ─────────────────────────────────
            // If Gideon is currently speaking and we detect voice energy,
            // fire onBargeIn so TTSQueue flushes immediately.
            // Uses a slightly lower threshold than speech start to be
            // more sensitive during playback.
            if (isSpeaking.get()) {
                if (rms > BARGE_IN_THRESHOLD) {
                    bargeInFrames++
                    if (bargeInFrames >= BARGE_IN_FRAMES) {
                        Log.d(TAG, "Barge-in detected (rms=$rms)")
                        bargeInFrames = 0
                        mainHandler.post { onBargeIn() }
                        // don't also run speech VAD during barge-in
                        continue
                    }
                } else {
                    bargeInFrames = 0
                }
                // while Gideon is speaking, don't accumulate speech buffer
                // — AEC should be filtering our own audio, but we don't
                // want to accidentally recognize Gideon's voice as a command
                continue
            }

            bargeInFrames = 0

            // ── SPEECH VAD ────────────────────────────────────────
            if (!inSpeech) {
                if (rms > SPEECH_THRESHOLD) {
                    speechFrames++
                    if (speechFrames >= SPEECH_START_FRAMES) {
                        inSpeech      = true
                        speechFrames  = 0
                        silenceFrames = 0
                        speechBuffer.clear()
                        Log.d(TAG, "Speech start (rms=$rms)")
                        // convert current buffer to bytes and add to speech
                        addToSpeechBuffer(buffer, read)
                        onLiveAudioFrame?.invoke(buffer, read)
                        mainHandler.post { onSpeechStart() }
                    }
                } else {
                    speechFrames = 0
                }
            } else {
                // in speech — accumulate audio
                addToSpeechBuffer(buffer, read)
                onLiveAudioFrame?.invoke(buffer, read)

                if (rms < SILENCE_THRESHOLD) {
                    silenceFrames++
                    if (silenceFrames >= SPEECH_END_FRAMES) {
                        inSpeech      = false
                        silenceFrames = 0
                        Log.d(TAG, "Speech end — ${speechBuffer.size} bytes captured")
                        val pcmBytes = speechBuffer.toByteArray()
                        speechBuffer.clear()
                        mainHandler.post { onSpeechEnd(pcmBytes) }
                    }
                } else {
                    silenceFrames = 0
                }
            }
        }

        Log.d(TAG, "Capture loop exited")
    }

    // ── SPEAKING STATE ────────────────────────────────────────────
    // Call these from WakeWordService when Gideon starts/stops speaking
    // so barge-in detection knows when to activate.
    fun onGideonStartedSpeaking() {
        isSpeaking.set(true)
        bargeInFrames = 0
        Log.d(TAG, "Gideon speaking — barge-in detection active")
    }

    fun onGideonStoppedSpeaking() {
        isSpeaking.set(false)
        bargeInFrames = 0
        Log.d(TAG, "Gideon stopped speaking — normal VAD resumed")
    }

    // ── PAUSE / RESUME (for handoff to SpeechRecognizer) ────────────
    // AudioRecord and SpeechRecognizer cannot hold the microphone at
    // the same time on most devices. When VAD detects speech start,
    // WakeWordService calls pause() to release AudioRecord's mic hold,
    // hands the mic to SpeechRecognizer for that utterance, then calls
    // resume() once SpeechRecognizer returns a result — re-acquiring
    // continuous VAD/barge-in monitoring automatically, with no need
    // for the user to say the wake word again.
    private val isPaused = AtomicBoolean(false)

    fun pause() {
        if (isPaused.getAndSet(true)) return
        Log.d(TAG, "Pausing capture for SpeechRecognizer handoff")
        try {
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
        } catch (e: Exception) { e.printStackTrace() }
        try { aec?.release(); aec = null } catch (e: Exception) {}
        try { ns?.release();  ns  = null } catch (e: Exception) {}
    }

    fun resume() {
        if (!isPaused.getAndSet(false)) return
        if (!isRunning.get()) return
        Log.d(TAG, "Resuming capture after SpeechRecognizer handoff")

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE, CHANNEL_IN, ENCODING, bufferSize
            )
            val sessionId = audioRecord!!.audioSessionId
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(sessionId)
                aec?.enabled = true
            }
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(sessionId)
                ns?.enabled = true
            }
            audioRecord!!.startRecording()
            inSpeech      = false
            speechFrames  = 0
            silenceFrames = 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resume AudioRecord: ${e.message}")
        }
    }

    // ── STOP ──────────────────────────────────────────────────────
    fun stop() {
        isRunning.set(false)
        try {
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
        } catch (e: Exception) { e.printStackTrace() }
        try { aec?.release(); aec = null } catch (e: Exception) {}
        try { ns?.release();  ns  = null } catch (e: Exception) {}
        speechBuffer.clear()
        inSpeech      = false
        speechFrames  = 0
        silenceFrames = 0
        bargeInFrames = 0
        Log.d(TAG, "AudioCaptureEngine stopped")
    }

    // ── HELPERS ───────────────────────────────────────────────────
    private fun computeRms(buffer: ShortArray, read: Int): Float {
        var sum = 0.0
        for (i in 0 until read) {
            val sample = buffer[i].toDouble()
            sum += sample * sample
        }
        return Math.sqrt(sum / read).toFloat()
    }

    private fun addToSpeechBuffer(buffer: ShortArray, read: Int) {
        for (i in 0 until read) {
            val sample = buffer[i]
            speechBuffer.add((sample.toInt() and 0xFF).toByte())
            speechBuffer.add(((sample.toInt() shr 8) and 0xFF).toByte())
        }
    }

    fun isCapturing(): Boolean = isRunning.get()
}
