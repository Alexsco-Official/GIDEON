package com.gideon.bridge

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData

class GideonViewModel(application: Application) : AndroidViewModel(application) {

    // ─── CORE ─────────────────────────────────────────────────────
    val core = GideonCore(application.applicationContext)

    // ─── LIVE DATA ────────────────────────────────────────────────
    val replyLiveData = MutableLiveData<String>()
    val thinkingLiveData = MutableLiveData<Boolean>()
    val errorLiveData = MutableLiveData<String>()
    val statusLiveData = MutableLiveData<String>()

    // Fires per-sentence as the streamed reply arrives (Phase 1).
    // Optional for the UI to observe — replyLiveData still fires once
    // with the full text when the reply completes, so nothing that
    // already observes replyLiveData needs to change.
    val replyChunkLiveData = MutableLiveData<String>()

    init {
        core.onReplyReceived = { reply ->
            replyLiveData.postValue(reply)
            statusLiveData.postValue("Speaking...")
        }

        core.onReplyChunk = { chunk ->
            replyChunkLiveData.postValue(chunk)
        }

        core.onThinking = {
            thinkingLiveData.postValue(true)
            statusLiveData.postValue("Thinking...")
        }

        core.onError = { error ->
            errorLiveData.postValue(error)
            statusLiveData.postValue("Online")
        }

        core.speechManager.onSpeechDone = {
            statusLiveData.postValue("Online")
        }
    }

    // ─── SEND ─────────────────────────────────────────────────────
    fun sendMessage(input: String) {
        core.sendMessage(input)
    }

    // ─── SPEAK ────────────────────────────────────────────────────
    fun speak(text: String) {
        core.speak(text)
    }

    fun speakSystem(text: String) {
        core.speechManager.speakSilent(text)
    }

    // ─── INTERRUPT ────────────────────────────────────────────────
    fun interrupt() {
        core.interrupt()
    }

    // ─── STOP SILENTLY ────────────────────────────────────────────
    fun stopSilently() {
        core.stopSilently()
    }

    // ─── WELCOME ──────────────────────────────────────────────────
    fun getWelcomeMessage(): String {
        return core.getWelcomeMessage()
    }

    // ─── CLEANUP ──────────────────────────────────────────────────
    override fun onCleared() {
        super.onCleared()
        core.shutdown()
    }
}