package com.gideon.bridge

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

// ================================================================
// PHASE 5 — WORKSPACE ENGINE
// ----------------------------------------------------------------
// Owns which of the three top-level modes Gideon is in (Presence /
// Conversation / Workspace, per UI doc §1) and the lifecycle of
// whichever workspace is currently open. Deliberately has zero
// Android View code in it — it's a pure state coordinator. Whatever
// implements WorkspaceRenderer (MainActivity) decides how a mode
// change or workspace update actually looks on screen. That split
// is what lets this get unit-tested without an Activity, and keeps
// this file stable while eight different workspace UIs get built
// against it one at a time.
// ================================================================

enum class UIMode { PRESENCE, CONVERSATION, WORKSPACE }

data class WorkspaceState(
    val workspace: Workspace,
    val title: String,
    val mode: String,
    var data: JsonObject
)

interface WorkspaceRenderer {
    fun onModeChanged(mode: UIMode)
    fun onWorkspaceOpened(state: WorkspaceState)
    fun onWorkspaceUpdated(state: WorkspaceState)
    fun onWorkspaceClosed()
    /**
     * Gap from the roadmap review: the doc never said what a workspace
     * shows when connectivity drops mid-task. Answer: it doesn't
     * freeze silently and it doesn't disappear — it stays visible with
     * whatever data it last had, goes read-only, and shows a banner.
     * Real for the actual target users (unreliable/expensive mobile
     * data), not an edge case.
     */
    fun onConnectivityChanged(offline: Boolean)
}

class GideonWorkspaceManager(private val renderer: WorkspaceRenderer) {

    var mode: UIMode = UIMode.PRESENCE
        private set

    var activeWorkspace: WorkspaceState? = null
        private set

    var isOffline: Boolean = false
        private set

    /** Call from GideonStateController.applyStateEvent() on every state.changed event. */
    fun setOffline(offline: Boolean) {
        if (isOffline == offline) return
        isOffline = offline
        renderer.onConnectivityChanged(offline)
    }

    /** Routing entry point: call this on a decoded workspace.open event. */
    fun open(payload: WorkspaceOpenPayload) {
        val dataObj = payload.data as? JsonObject ?: buildJsonObject { }
        val state = WorkspaceState(payload.workspace, payload.title, payload.mode, dataObj)
        activeWorkspace = state
        setMode(UIMode.WORKSPACE)
        renderer.onWorkspaceOpened(state)
    }

    /**
     * workspace.update carries a partial PATCH per GIDEON_EVENT_SCHEMA.md
     * §5, not a full replacement — merged shallowly, one key at a time,
     * into the current data. A field the backend never re-sends stays
     * whatever it already was.
     */
    fun update(payload: WorkspaceUpdatePayload) {
        val current = activeWorkspace ?: return
        val patch = payload.data as? JsonObject ?: return
        val merged = buildJsonObject {
            current.data.forEach { (k, v) -> put(k, v) }
            patch.forEach { (k, v) -> put(k, v) }
        }
        current.data = merged
        renderer.onWorkspaceUpdated(current)
    }

    /** User taps back / task completes and returns to chat. */
    fun close() {
        activeWorkspace = null
        setMode(UIMode.CONVERSATION)
        renderer.onWorkspaceClosed()
    }

    fun enterConversation() = setMode(UIMode.CONVERSATION)

    fun enterPresence() {
        // Presence is the resting state — no workspace stays open
        // underneath it. Going home clears it rather than leaving a
        // stale workspace to silently resume later.
        activeWorkspace = null
        setMode(UIMode.PRESENCE)
    }

    private fun setMode(newMode: UIMode) {
        if (mode == newMode) return
        mode = newMode
        renderer.onModeChanged(newMode)
    }
}
