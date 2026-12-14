package com.gideon.bridge

import java.util.Locale

// ================================================================
// FUZZY COMMAND NORMALIZER — Phase 8, second half
// ----------------------------------------------------------------
// OfflineCommandHandler's existing dispatch (2000+ lines of exact
// contains() checks) stays completely untouched by this. This runs
// once, before that dispatch ever sees the input, and appends the
// exact canonical phrase the existing checks already look for
// whenever a known rephrasing is detected — so "dim things a bit"
// becomes "dim things a bit decrease brightness" and the existing
// msg.contains("decrease brightness") check just works, with zero
// changes to any of the dispatch logic itself.
//
// Deliberately a curated list, not generic fuzzy string matching
// (edit distance, embeddings, etc.):
//   - No new dependency, no bundled model, no APK size cost.
//   - Predictable and reviewable — you can read every rule here.
//   - Safer for device-control commands specifically. Generic fuzzy
//     matching risks misfiring on safety-relevant phrases (e.g.
//     accidentally matching "clock my phone" to "lock my phone"),
//     which is worse than just falling through to the cloud, which
//     is already the safe default for anything unrecognized.
//
// This was built despite Phase 8's own stop condition (only build
// this if API latency or cost actually becomes a real problem) never
// having been triggered — nothing in this project has hit that wall
// yet. Built anyway on request, kept intentionally small because of
// that: this is a curated list that can grow over time, not a
// trained model that needs its own maintenance lifecycle.
// ================================================================
object FuzzyCommandNormalizer {

    // Each entry: if the input contains ANY of these rephrasings,
    // append the canonical phrase the existing dispatch already
    // recognizes exactly. Add more groups here as real rephrasings
    // show up in actual use — that's the whole maintenance model.
    private val synonymGroups: List<Pair<List<String>, String>> = listOf(
        listOf(
            "dim it", "dim things", "dim the screen", "make it darker",
            "too bright", "lower the light", "screen's too bright",
            "screen is too bright"
        ) to "decrease brightness",

        listOf(
            "brighten", "make it brighter", "too dark", "can't see the screen",
            "screen's too dark", "screen is too dark", "raise the light"
        ) to "increase brightness",

        listOf(
            "quiet down", "turn it down", "too loud", "lower the sound",
            "keep it down", "sound's too loud", "that's loud"
        ) to "volume down",

        listOf(
            "louder", "turn it up", "can't hear", "raise the sound",
            "crank it up", "sound's too low", "can't hear that"
        ) to "volume up",

        listOf(
            "turn on the light", "i need light", "shine a light",
            "give me some light", "light it up", "it's dark in here"
        ) to "flashlight on",

        listOf(
            "turn off the light", "kill the light", "lights off"
        ) to "flashlight off",

        listOf(
            "how much charge", "how much juice", "power level",
            "battery status", "how's the battery", "hows the battery"
        ) to "battery",

        listOf(
            "secure my phone", "lock it up", "lock the device",
            "lock this thing"
        ) to "lock phone",
    )

    /**
     * Returns the input unchanged if no known rephrasing matches, or
     * the input with matched canonical phrase(s) appended if one or
     * more do. Safe to call unconditionally on every message — a
     * no-match is a no-op, identical to behavior before this existed.
     */
    fun normalize(input: String): String {
        val lower = input.lowercase(Locale.getDefault())
        var result = input
        for ((rephrasings, canonical) in synonymGroups) {
            if (canonical !in lower && rephrasings.any { it in lower }) {
                result = "$result $canonical"
            }
        }
        return result
    }
}
