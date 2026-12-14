package com.gideon.bridge

// ─── WAKE WORD DETECTED ───────────────────────────────────────────
// onWakeWordDetected() lives in MainActivity.kt as a member function —
// WakeWordService now owns the full session (mic capture, recognition,
// GideonCore, continuous loop). This file previously had a second,
// unreachable copy here that stopped WakeWordService and ran its own
// local SpeechRecognizer loop instead — leftover from an earlier
// architecture. Removed; see MainActivity.kt for the live version.

// ─── SPEECH RECOGNIZER SETUP — REMOVED ────────────────────────────
// setupSpeechRecognizer() used to run a SECOND, independent
// SpeechRecognizer here for the manual mic-tap path, completely
// separate from WakeWordService's own capture pipeline. That meant
// two different implementations of essentially the same thing:
// tapping the mic got the old beep + turn-based stop/start cycling,
// while saying "Hey Gideon" got the newer zero-handoff continuous
// capture — same app, two different experiences depending on how
// you started talking.
//
// Fixed by deleting this entirely rather than porting the same fix
// here a second time (Option B, per project decision — see
// WakeWordService.kt's requestManualSession()/startManualSession()).
// The mic button in MainActivitySetup.kt now calls
// WakeWordService.requestManualSession() directly, reusing the exact
// same capture/transcription/barge-in machinery "Hey Gideon" uses —
// tapping the mic is now functionally identical to speaking the wake
// phrase, minus the spoken greeting (redundant when the person just
// tapped a button — see beginSession(speakAck) in WakeWordService.kt).
//
// This also means MainActivity's own `speechRecognizer`/`speechIntent`
// properties are no longer initialized by anything. They're safe to
// leave declared (nothing reachable calls .startListening() on them
// anymore — see the isContinuousMode dead-code note in
// MainActivitySetup.kt), but a proper follow-up cleanup pass should
// remove those property declarations too once confirmed nothing else
// in the app still references them.
