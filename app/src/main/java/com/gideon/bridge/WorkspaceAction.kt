package com.gideon.bridge

// ================================================================
// SHARED WORKSPACE ACTION REGISTRY
// ----------------------------------------------------------------
// Gap from the roadmap review: each workspace mockup in the UI doc
// shows its own button set with no shared vocabulary, so every
// workspace was on track to invent its own action strings. One
// registry, reused by every workspace's action grid. Adding a new
// action for one workspace is one line here, visible to all of them,
// instead of a silent string invented inside a single file.
//
// `wireValue` is exactly what travels in a workspace.action event's
// `action` field (GIDEON_EVENT_SCHEMA.md §9) — backend and UI must
// agree on these strings, so this file is the source of truth for
// both sides, not just the UI.
//
// `icon` is a plain emoji glyph, not a drawable/icon-font resource —
// zero asset overhead, renders on every device including the
// lowest-end ones this project targets, and Android's system emoji
// font handles it for free.
//
// `destructive` marks actions that need a confirm step before firing
// — File's Delete is the first real case of this. A single tap
// should never be enough to trigger something irreversible.
// ================================================================

enum class WorkspaceAction(
    val wireValue: String,
    val label: String,
    val icon: String,
    val destructive: Boolean = false
) {
    // Teaching
    EXPLAIN("explain", "Explain", "\uD83D\uDCA1"),
    PRACTICE("practice", "Practice", "\u270F\uFE0F"),
    QUIZ("quiz", "Quiz", "\uD83D\uDCDD"),
    ASK("ask", "Ask Gideon", "\uD83D\uDCAC"),

    // Cross-workspace
    CONTINUE("continue", "Continue", "\u27A1\uFE0F"),
    SAVE("save", "Save", "\uD83D\uDCBE"),
    RETRY("retry", "Retry", "\uD83D\uDD01"),

    // Coding
    RUN("run", "Run", "\u25B6\uFE0F"),
    STOP("stop", "Stop", "\u23F9\uFE0F"),

    // Research
    SUMMARIZE("summarize", "Summarize", "\uD83D\uDCC4"),
    SOURCES("sources", "Sources", "\uD83D\uDD17"),
    COMPARE("compare", "Compare", "\u2696\uFE0F"),
    CITATIONS("citations", "Citations", "\uD83D\uDCDA"),

    // Writing
    IMPROVE("improve", "Improve", "\u2728"),
    REWRITE("rewrite", "Rewrite", "\uD83D\uDD8A\uFE0F"),
    RESEARCH("research", "Research", "\uD83D\uDD0D"),

    // Science
    RUN_SIMULATION("run_simulation", "Run Simulation", "\u269B\uFE0F"),

    // File
    OPEN("open", "Open", "\uD83D\uDCC2"),
    MOVE("move", "Move", "\uD83D\uDCE6"),
    RENAME("rename", "Rename", "\u270D\uFE0F"),
    COPY("copy", "Copy", "\uD83D\uDCCB"),
    DELETE("delete", "Delete", "\uD83D\uDDD1\uFE0F", destructive = true),
    SHARE("share", "Share", "\uD83D\uDCE4"),
    ANALYZE("analyze", "Analyze", "\uD83D\uDD0E"),
    ORGANIZE("organize", "Organize", "\uD83D\uDDC2\uFE0F"),

    // Reserved for upcoming workspaces — filled in as each is built,
    // not guessed ahead of time.
    ;

    val labelWithIcon: String get() = "$icon $label"

    companion object {
        fun fromWire(value: String): WorkspaceAction? =
            values().find { it.wireValue == value }

        /** workspace.back isn't a workspace action, it's chrome — kept separate. */
        const val BACK = "workspace.back"
    }
}
