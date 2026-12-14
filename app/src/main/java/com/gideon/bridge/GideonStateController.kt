package com.gideon.bridge

// ================================================================
// GIDEON STATE CONTROLLER
// ----------------------------------------------------------------
// Single entry point for backend-driven orb state (state.changed
// events per GIDEON_EVENT_SCHEMA.md), sitting alongside the existing
// four local-trigger functions rather than replacing them.
//
// Deliberately NOT a rewrite of startIdleAnimation() etc. — those
// stay exactly as they are in MainActivityUI.kt, called directly by
// local UI triggers (mic tap, TTS start/done) same as today. This
// file adds the one thing that didn't exist yet: a way for the
// backend to drive the same orb through the same four functions,
// plus the two states (WARNING, OFFLINE) that had a color defined in
// GideonCoreView since Phase One but no call site anywhere.
//
// DANGER is intentionally excluded from applyStateEvent(). It's
// already owned end to end by flashCoreDanger()/stopCoreDangerFlash()
// in MainActivityNotify.kt as a transient flash-then-restore, tied to
// this app's own four local error paths. A backend task.failed event
// should call flashCoreDanger() directly (see below), not go through
// this controller, so there's exactly one path to DANGER and one
// timing behavior for it.
// ================================================================

internal fun MainActivity.startWarningAnimation() {
    binding.gideonCore.state = CoreState.WARNING
    binding.livingBackground.state = CoreState.WARNING
}

internal fun MainActivity.startOfflineAnimation() {
    binding.gideonCore.state = CoreState.OFFLINE
    binding.livingBackground.state = CoreState.OFFLINE
}

/**
 * The one thing a decoded `state.changed` event should call.
 * `state` is the lowercase wire value from GIDEON_EVENT_SCHEMA.md
 * (dormant|listening|thinking|executing|warning|offline — danger
 * excluded, see note above). Unknown values are ignored, not crashed
 * on, per the schema's forward-compatibility rule.
 *
 * `label`, if present, overrides the canned orbStatusHint text
 * (e.g. "Verifying the answer" while state stays "thinking") without
 * touching setStatus()'s existing keyword-matched color logic.
 */
internal fun MainActivity.applyStateEvent(state: String, label: String? = null) {
    // Connectivity is derived from the same signal, not a second event
    // type — "offline" reaching the orb IS the offline signal for the
    // active workspace too. One source of truth, not two that can drift.
    workspaceManager.setOffline(state.lowercase() == "offline")

    when (state.lowercase()) {
        "dormant"   -> startIdleAnimation()
        "listening" -> startListeningAnimation()
        "thinking"  -> startThinkingAnimation()
        "executing" -> startSpeakingAnimation()
        "warning"   -> startWarningAnimation()
        "offline"   -> startOfflineAnimation()
        // "danger" deliberately not handled here — route task.failed
        // to flashCoreDanger() directly instead.
        else -> return // unrecognized state: leave the orb where it is
    }

    if (label != null) {
        try {
            binding.orbStatusHint.text = label
        } catch (e: Exception) { e.printStackTrace() }
    }
}
