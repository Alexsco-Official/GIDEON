package com.gideon.bridge

import android.os.Handler
import android.os.Looper

// ================================================================
// Text input as a routing surface - scoped to what's real.
// ----------------------------------------------------------------
// The original spec asked for live "intent analysis," simultaneous
// multi-agent execution, and 10+ fabricated department nodes
// (Strategist, Finance, Chief of Staff...). None of that exists in
// this app - GideonClient only returns a finished reply after a full
// round trip, nothing mid-keystroke, and there's no real per-agent
// routing signal (confirmed earlier when Phase Seven was scoped out
// entirely for the same reason).
//
// What's real and built here instead: simple keyword substring
// matching against the 7 actual capability nodes already in
// GideonCoreView - the exact same primitive technique
// GideonClient.normalizeAction already uses elsewhere in this app.
// It's honest specifically because it's transparently simple
// pattern-matching, not because it pretends to be something smarter.
// ================================================================

private val capabilityKeywords: Map<String, List<String>> = mapOf(
    "Memory" to listOf("remember", "recall", "memory", "forget", "note that"),
    "Weather" to listOf("weather", "forecast", "rain", "temperature", "cold", "hot outside"),
    "Automation" to listOf("open ", "turn on", "turn off", "call ", "text ", "launch ", "toggle"),
    "Commands" to listOf("command", "setting", "settings", "configure"),
    "Focus" to listOf("focus", "productiv", "distraction", "timer", "pomodoro"),
    "Study" to listOf("study", "learn", "explain", "quiz", "homework", "teach me"),
    "Voice" to listOf("listen", "speak", "voice", "say ")
)

// Real, honest routing: lowercase substring matching, nothing more.
// Returns the set of real capability labels whose keywords appear in
// the text. Empty set if nothing matches - that's a legitimate,
// expected result, not a failure state.
internal fun routeCapabilities(text: String): Set<String> {
    if (text.isBlank()) return emptySet()
    val lower = text.lowercase()
    return capabilityKeywords.filterValues { keywords ->
        keywords.any { lower.contains(it) }
    }.keys
}

// IDLE PLACEHOLDER ROTATION
private val idleExamples = listOf(
    "Ask Gideon anything...",
    "Try: \"Remember my birthday\"",
    "Try: \"What's the weather today?\"",
    "Try: \"Open Chrome\"",
    "Try: \"Help me focus for 25 minutes\"",
    "Try: \"Explain this like I'm new to it\""
)

private var placeholderHandler: Handler? = null

internal fun MainActivity.startPlaceholderRotation() {
    stopPlaceholderRotation()
    var index = 0
    placeholderHandler = Handler(Looper.getMainLooper())
    val tick = object : Runnable {
        override fun run() {
            try {
                // Only rotate while the field is actually empty and
                // unfocused - never fight text the person is reading
                // or about to type into.
                if (binding.chatInputText.text.isNullOrEmpty() && !binding.chatInputText.hasFocus()) {
                    index = (index + 1) % idleExamples.size
                    binding.chatInputText.hint = idleExamples[index]
                }
            } catch (e: Exception) { e.printStackTrace() }
            placeholderHandler?.postDelayed(this, 3500)
        }
    }
    placeholderHandler?.postDelayed(tick, 3500)
}

internal fun MainActivity.stopPlaceholderRotation() {
    placeholderHandler?.removeCallbacksAndMessages(null)
    placeholderHandler = null
}

// Real, not decorative: checks the actual current room's message
// count via the app's own shared chatRoomManager and currentRoom,
// rather than guessing based on whether anything's on screen.
internal fun MainActivity.updateFollowUpPlaceholder() {
    try {
        val roomId = currentRoom?.id
        val hasHistory = roomId != null && chatRoomManager.loadRoomMessages(roomId).length() > 0
        if (hasHistory) {
            stopPlaceholderRotation()
            binding.chatInputText.hint = "Continue asking..."
        } else {
            startPlaceholderRotation()
        }
    } catch (e: Exception) { e.printStackTrace() }
}
