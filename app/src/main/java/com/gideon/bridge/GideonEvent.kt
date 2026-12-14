package com.gideon.bridge

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Android-side model for GIDEON_EVENT_SCHEMA.md v1.
 * The UI is a pure function of these — never infer state locally.
 */

@Serializable
data class GideonEnvelope(
    val event: String,
    val session_id: String,
    val task_id: String? = null,
    val timestamp: String,
    val payload: JsonElement
)

enum class GideonState {
    // Matches the real CoreState enum in GideonCoreView.kt exactly —
    // this previously listed idle/understanding/planning/verifying/
    // responding/error, none of which exist as real orb states.
    // applyStateEvent() in GideonStateController.kt does its own
    // string-based matching and was never actually broken by this,
    // but any code that DID try to use this enum for real decoding
    // (like the WebSocket client) would have silently failed to
    // match anything real.
    dormant, listening, thinking, executing, warning, danger, offline
}

enum class Workspace {
    teaching, coding, research, planning, writing, science, file
}

enum class PermissionLevel {
    read, write, execute, communicate, device_control, financial, account_access, destructive
}

enum class PermissionDecision { allow_once, always_allow, deny }

// ---- Server -> Client payloads ----

@Serializable
data class StateChangedPayload(val state: GideonState)

@Serializable
data class TaskStartedPayload(val intent: String, val workspace: Workspace, val summary: String)

@Serializable
data class TaskPlanningPayload(val steps: List<String>)

@Serializable
data class TaskProgressPayload(
    val step_index: Int,
    val step_total: Int,
    val label: String,
    val percent: Int
)

@Serializable
data class TaskCompletedPayload(val summary: String, val result: JsonElement? = null)

@Serializable
data class TaskFailedPayload(val error: String, val message: String, val recoverable: Boolean)

@Serializable
data class SkillActivityPayload(val skill: String, val label: String)

@Serializable
data class ToolActivityPayload(
    val tool: String,
    val label: String,
    val duration_ms: Long? = null,
    val error: String? = null,
    val recoverable: Boolean? = null
)

@Serializable
data class WorkspaceOpenPayload(
    val workspace: Workspace,
    val title: String,
    val mode: String,
    val data: JsonElement
)

@Serializable
data class WorkspaceUpdatePayload(val data: JsonElement)

@Serializable
data class PermissionRequiredPayload(
    val permission_id: String,
    val action: String,
    val level: PermissionLevel,
    val reason: String
)

@Serializable
data class ActionExecutePayload(
    // Same string format as the existing [ACTION:...] tag from
    // /run and /stream HTTP responses — same whitelist, same
    // on-device execution path, just a second arrival point for
    // decisions resolved via the permission card instead of an
    // in-flight request.
    val action: String,
    // Same confirmation text that already accompanies approvals
    // through the normal chat flow — no separate event exists for
    // delivering conversational text, so it rides along here.
    val message: String
)

@Serializable
data class VoiceEndedPayload(val transcript: String)

// ---- Client -> Server payloads ----

@Serializable
data class PermissionResponsePayload(val permission_id: String, val decision: PermissionDecision)

@Serializable
data class TaskCancelPayload(val task_id: String)

@Serializable
data class WorkspaceActionPayload(
    val workspace: Workspace,
    val action: String,
    val params: JsonElement? = null
)

/**
 * Sealed wrapper for exhaustive `when` handling once an envelope's
 * `event` string is resolved and its payload decoded. Build this in the
 * repository layer that owns the WebSocket connection; ViewModels should
 * only ever see GideonEvent, never raw envelopes.
 */
sealed class GideonEvent {
    data class StateChanged(val payload: StateChangedPayload) : GideonEvent()
    data class TaskStarted(val taskId: String, val payload: TaskStartedPayload) : GideonEvent()
    data class TaskPlanning(val taskId: String, val payload: TaskPlanningPayload) : GideonEvent()
    data class TaskProgress(val taskId: String, val payload: TaskProgressPayload) : GideonEvent()
    data class TaskCompleted(val taskId: String, val payload: TaskCompletedPayload) : GideonEvent()
    data class TaskFailed(val taskId: String, val payload: TaskFailedPayload) : GideonEvent()
    data class SkillStarted(val taskId: String, val payload: SkillActivityPayload) : GideonEvent()
    data class ToolStarted(val taskId: String, val payload: ToolActivityPayload) : GideonEvent()
    data class ToolCompleted(val taskId: String, val payload: ToolActivityPayload) : GideonEvent()
    data class ToolFailed(val taskId: String, val payload: ToolActivityPayload) : GideonEvent()
    data class WorkspaceOpen(val taskId: String, val payload: WorkspaceOpenPayload) : GideonEvent()
    data class WorkspaceUpdate(val taskId: String, val payload: WorkspaceUpdatePayload) : GideonEvent()
    data class PermissionRequired(val taskId: String?, val payload: PermissionRequiredPayload) : GideonEvent()
    object VoiceStarted : GideonEvent()
    data class VoiceEnded(val payload: VoiceEndedPayload) : GideonEvent()
    data class Unknown(val raw: GideonEnvelope) : GideonEvent()
}
