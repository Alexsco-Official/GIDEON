package com.gideon.bridge

import android.content.Context
import android.os.Bundle
import android.service.voice.VoiceInteractionSession

class GideonVoiceSession(context: Context) : VoiceInteractionSession(context) {

    override fun onHandleAssist(state: AssistState) {
        val bundle = state.assistData
        val screenText = bundle?.getString(
            "android.intent.extra.ASSIST_CONTEXT", ""
        ) ?: ""

        val structuredData = state.assistStructure

        // broadcast screen context to MainActivity
        val intent = android.content.Intent("com.gideon.bridge.ASSIST_TRIGGERED")
        intent.setPackage(context.packageName)
        intent.putExtra("screen_text", screenText)
        context.sendBroadcast(intent)

        hide()
    }
}