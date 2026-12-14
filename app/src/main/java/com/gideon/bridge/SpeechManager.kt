package com.gideon.bridge

import android.content.Context
import android.content.SharedPreferences
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class SpeechManager(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val prefs: SharedPreferences = context.getSharedPreferences(
        "gideon_settings", Context.MODE_PRIVATE
    )

    var onWordSpoken: ((String) -> Unit)? = null
    var onSpeechDone: (() -> Unit)? = null
    var onInterrupted: ((String) -> Unit)? = null

    private var currentWords = listOf<String>()
    private var wordHandler = android.os.Handler(android.os.Looper.getMainLooper())

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                ttsReady = true
                setupCallbacks()
            }
        }
    }

    private val ttsHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var ttsRunning = false

    private fun startTtsLevelSimulation() {
        ttsRunning = true
        var tick = 0
        ttsHandler.post(object : Runnable {
            override fun run() {
                if (!ttsRunning) return
                tick++
                // simulate varying audio levels
                val level = (2f + 8f * Math.abs(Math.sin(tick * 0.4))).toFloat()
                VoiceOverlayBridge.onAudioLevel(level)
                ttsHandler.postDelayed(this, 120)
            }
        })
    }

    private fun stopTtsLevelSimulation() {
        ttsRunning = false
        ttsHandler.removeCallbacksAndMessages(null)
        VoiceOverlayBridge.onAudioLevel(0f)
    }

    // ─── GIDEON VOICE (Edge TTS via backend) — MediaPlayer playback ──
    private var mediaPlayer: android.media.MediaPlayer? = null

    fun playAudioBytes(bytes: ByteArray, onDone: () -> Unit) {
        try {
            val tempFile = java.io.File.createTempFile(
                "gideon_tts", ".mp3",
                context.cacheDir
            )
            tempFile.writeBytes(bytes)

            mediaPlayer?.release()
            mediaPlayer = android.media.MediaPlayer().apply {
                setDataSource(tempFile.absolutePath)
                prepare()
                setOnCompletionListener {
                    tempFile.delete()
                    stopTtsLevelSimulation()
                    onDone()
                }
                setOnErrorListener { _, _, _ ->
                    tempFile.delete()
                    stopTtsLevelSimulation()
                    onDone()
                    true
                }
                start()
            }
            // drive the overlay waveform / level simulation for the
            // duration of Gideon Voice playback too, same as Android TTS
            startTtsLevelSimulation()
        } catch (e: Exception) {
            e.printStackTrace()
            stopTtsLevelSimulation()
            onDone()
        }
    }

    private fun simulateWordSync(text: String) {
        val words = text.split(" ")
        val avgWordDuration = 200L
        words.forEachIndexed { index, word ->
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                onWordSpoken?.invoke(word)
            }, index * avgWordDuration)
        }
    }

    private fun setupCallbacks() {
        tts?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {

                override fun onStart(utteranceId: String?) {
                    startTtsLevelSimulation()
                }

                override fun onDone(utteranceId: String?) {
                    stopTtsLevelSimulation()
                    onSpeechDone?.invoke()
                }

                override fun onError(utteranceId: String?) {
                    stopTtsLevelSimulation()
                    onSpeechDone?.invoke()
                }
            }
        )
    }

    // ─── MAIN ENTRY POINT ──────────────────────────────────────────
    // SpeechManager.speak() now ONLY does Android TTS.
    // Gideon Voice (Edge TTS) is handled by GideonCore.speak() which
    // starts Android TTS immediately then plays Gideon Voice when it
    // arrives. Having requestTTS here AND in GideonCore.speak() was
    // causing both voices to fire simultaneously — the root cause of
    // both TTS voices taking the same time and audio playing twice.
    fun speak(text: String) {
        if (text.isBlank()) return
        if (!prefs.getBoolean("voice_enabled", true)) return
        val natural = makeNatural(text)
        speakWithAndroidTts(natural)
    }

    internal fun speakWithAndroidTts(natural: String) {
        if (!ttsReady) {
            onSpeechDone?.invoke()
            return
        }

        val speed = prefs.getString("speech_speed", "normal")
        tts?.setSpeechRate(when (speed) {
            "slow" -> 0.85f
            "fast" -> 1.2f
            else -> 1.0f
        })
        tts?.setPitch(1.0f)

        tts?.speak(natural, TextToSpeech.QUEUE_FLUSH, null, "gideon_speak")
    }

    private fun makeNatural(text: String): String {
        return text
            // remove markdown that TTS reads literally
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("\\*(.+?)\\*"), "$1")
            .replace(Regex("#{1,6}\\s"), "")
            .replace(Regex("^[-•]\\s", RegexOption.MULTILINE), "")
            // expand common abbreviations TTS mispronounces
            .replace("e.g.", "for example")
            .replace("i.e.", "that is")
            .replace("etc.", "and so on")
            .replace("vs.", "versus")
            .replace("approx.", "approximately")
            .replace("min.", "minutes")
            .replace("sec.", "seconds")
            .replace("hrs.", "hours")
            // make percentages sound natural
            .replace(Regex("(\\d+)%"), "$1 percent")
            // make URLs less robotic
            .replace(Regex("https?://\\S+"), "a link")
            // clean multiple spaces and newlines
            .replace(Regex("\\n+"), ". ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    fun speakSilent(text: String) {
        if (text.isBlank()) return
        val voiceEnabled = prefs.getBoolean("voice_enabled", true)
        if (!voiceEnabled) {
            onSpeechDone?.invoke()
            return
        }
        if (!ttsReady) {
            onSpeechDone?.invoke()
            return
        }
        val speed = prefs.getString("speech_speed", "normal")
        val rate = when (speed) {
            "slow" -> 0.75f
            "fast" -> 1.35f
            else -> 1.0f
        }
        tts?.setSpeechRate(rate)
        // does NOT trigger onWordSpoken, so chat UI stays clean
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "gideon_system")
    }

    fun speakWithSync(text: String) = speak(text)

    fun interrupt() {
        wordHandler.removeCallbacksAndMessages(null)
        tts?.stop()
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
            mediaPlayer = null
        } catch (e: Exception) { e.printStackTrace() }
        stopTtsLevelSimulation()
    }

    fun stopSilently() {
        wordHandler.removeCallbacksAndMessages(null)
        tts?.stop()
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
            mediaPlayer = null
        } catch (e: Exception) { e.printStackTrace() }
        stopTtsLevelSimulation()
    }

    fun isSpeaking(): Boolean {
        val playerSpeaking = try { mediaPlayer?.isPlaying == true } catch (e: Exception) { false }
        return tts?.isSpeaking == true || playerSpeaking
    }

    fun shutdown() {
        wordHandler.removeCallbacksAndMessages(null)
        tts?.stop()
        tts?.shutdown()
        try {
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (e: Exception) { e.printStackTrace() }
        stopTtsLevelSimulation()
    }
}
