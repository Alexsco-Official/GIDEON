package com.gideon.bridge

import java.lang.ref.WeakReference

object VoiceOverlayBridge {

    private var overlayRef: WeakReference<VoiceOverlayActivity>? = null

    fun register(activity: VoiceOverlayActivity) {
        overlayRef = WeakReference(activity)
    }

    fun unregister() {
        overlayRef = null
    }

    private fun get(): VoiceOverlayActivity? = overlayRef?.get()

    fun updateMode(mode: String) {
        get()?.runOnUiThread { get()?.setMode(mode) }
    }

    fun updateTranscript(text: String) {
        get()?.runOnUiThread { get()?.setTranscript(text) }
    }

    fun updateResponse(text: String) {
        get()?.runOnUiThread { get()?.setResponse(text) }
    }

    fun dismiss() {
        get()?.runOnUiThread { get()?.finish() }
    }

    fun onAudioLevel(rmsDb: Float) {
        get()?.onAudioLevel(rmsDb)
    }

    fun isShowing(): Boolean = get() != null
}