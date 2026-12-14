package com.gideon.bridge

import android.content.Context

class VoiceController(private val context: Context) {

    val speechManager = SpeechManager(context)

    // ─── VOICE STATES ─────────────────────────────────────────────
    enum class VoiceState {
        IDLE,
        LISTENING,
        SPEAKING,
        WAKE_WORD
    }

    private var currentState = VoiceState.IDLE

    // ─── CALLBACKS ────────────────────────────────────────────────
    var onStateChanged: ((VoiceState) -> Unit)? = null

    // ─── SPEAK ────────────────────────────────────────────────────
    fun speak(text: String) {
        if (text.isBlank()) return
        setState(VoiceState.SPEAKING)
        speechManager.speakWithSync(text)
    }

    fun speakShort(text: String) {
        if (text.isBlank()) return
        setState(VoiceState.SPEAKING)
        speechManager.speak(text)
    }

    // ─── INTERRUPT ────────────────────────────────────────────────
    fun interrupt() {
        speechManager.interrupt()
        setState(VoiceState.IDLE)
    }

    // ─── STOP SILENTLY ────────────────────────────────────────────
    fun stopSilently() {
        speechManager.stopSilently()
        setState(VoiceState.IDLE)
    }

    // ─── STATE ────────────────────────────────────────────────────
    fun setState(state: VoiceState) {
        currentState = state
        onStateChanged?.invoke(state)
    }

    fun getState(): VoiceState = currentState

    fun isSpeaking(): Boolean = speechManager.isSpeaking()

    // ─── SHUTDOWN ─────────────────────────────────────────────────
    fun shutdown() {
        speechManager.shutdown()
    }
}