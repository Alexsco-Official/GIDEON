package com.gideon.bridge

import android.service.voice.VoiceInteractionService

// Bug fix: this class didn't exist before. GideonAssistService (which
// actually extends VoiceInteractionSessionService) was incorrectly
// declared in the manifest as if IT were the VoiceInteractionService —
// they're two different, unrelated base classes in Android's voice
// interaction framework. This is the correct top-level service:
// Android's Settings > Default apps > Digital assistant app picker
// discovers this class via the manifest intent-filter, and the
// interaction_service.xml meta-data tells the framework that
// GideonAssistService (a VoiceInteractionSessionService) is the class
// that actually creates a session when the assistant is invoked
// (long-press home, assist gesture, etc.) — see GideonAssistService.kt.
//
// No overrides are required for basic assist support; the framework
// handles binding and delegates session creation via sessionService.
class GideonVoiceInteractionService : VoiceInteractionService()
