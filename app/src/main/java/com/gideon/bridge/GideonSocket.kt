package com.gideon.bridge

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.serialization.json.*
import okhttp3.*
import java.lang.ref.WeakReference
import java.time.Instant
import java.util.concurrent.TimeUnit

// ================================================================
// GIDEON SOCKET — real WebSocket connection to the backend
// ----------------------------------------------------------------
// Per the backend dev's confirmed details:
//   wss://<railway-domain>/ws?device_id=<device_id>
// Plain WebSocket, raw JSON text frames, exactly matching
// GIDEON_EVENT_SCHEMA.md's envelope shape. device_id is the same
// value already sent to /run and /stream — it IS the session_id,
// no separate ID scheme.
//
// Lives here as a standalone object rather than owned by
// MainActivity, for the same reason WakeWordService's session
// survives MainActivity being destroyed: voice-triggered backend
// events need somewhere to go even when the app isn't open. Started
// from WakeWordService (always-alive), UI-affecting events are
// dispatched to MainActivity only when one is actually registered —
// same WeakReference-bridge pattern already used by
// VoiceOverlayBridge and GideonOverlayService.
//
// Only state.changed is real on the backend right now (per their
// handoff doc) — workspace.open/update and permission.required are
// still decoded and dispatched here anyway, since the receiving UI
// is already built and tested. Zero extra client work needed the
// day the backend adds them.
// ================================================================
object GideonSocket {

    private const val TAG = "GideonSocket"
    private const val WS_BASE = "wss://binary-option-terminal-production-965b.up.railway.app"

    private val json = Json { ignoreUnknownKeys = true }
    private val handler = Handler(Looper.getMainLooper())

    private var appContext: Context? = null
    private var client: OkHttpClient? = null
    private var webSocket: WebSocket? = null
    private var manuallyDisconnected = false
    private var reconnectAttempts = 0

    private var mainActivityRef: WeakReference<MainActivity>? = null

    fun registerMainActivity(activity: MainActivity) {
        mainActivityRef = WeakReference(activity)
    }

    fun unregisterMainActivity() {
        mainActivityRef = null
    }

    fun connect(context: Context) {
        appContext = context.applicationContext
        manuallyDisconnected = false
        if (webSocket != null) return // already connected, no-op

        val deviceId = GideonClient.getDeviceId()
        val request = Request.Builder()
            .url("$WS_BASE/ws?device_id=$deviceId")
            .build()

        if (client == null) {
            client = OkHttpClient.Builder()
                // keeps the connection alive through idle periods —
                // Railway (like most reverse proxies) will drop a
                // silent connection after some idle timeout
                .pingInterval(20, TimeUnit.SECONDS)
                .build()
        }

        webSocket = client!!.newWebSocket(request, listener)
        Log.d(TAG, "Connecting (device_id=$deviceId)")
    }

    fun disconnect() {
        manuallyDisconnected = true
        webSocket?.close(1000, "client disconnect")
        webSocket = null
    }

    // ── OUTGOING ─────────────────────────────────────────────────

    fun sendWorkspaceAction(workspace: Workspace, action: String) {
        send("workspace.action", buildJsonObject {
            put("workspace", workspace.name)
            put("action", action)
        })
    }

    fun sendPermissionResponse(permissionId: String, decision: PermissionDecision) {
        send("permission.response", buildJsonObject {
            put("permission_id", permissionId)
            put("decision", decision.name)
        })
    }

    fun sendVoiceInterrupt() {
        send("voice.interrupt", buildJsonObject { })
    }

    fun sendTaskCancel(taskId: String) {
        send("task.cancel", buildJsonObject {
            put("task_id", taskId)
        })
    }

    private fun send(event: String, payload: JsonObject) {
        val ws = webSocket
        if (ws == null) {
            // Not connected — dropping silently rather than queuing.
            // These are all live-UI-action events (a button tap, a
            // barge-in); replaying a stale "I tapped Allow" 30 seconds
            // after reconnecting would be actively wrong, not just
            // late. If this becomes a real problem in testing, revisit
            // with an actual bounded queue, not an unbounded one.
            Log.d(TAG, "send($event) dropped — not connected")
            return
        }
        val envelope = buildJsonObject {
            put("event", event)
            put("session_id", GideonClient.getDeviceId())
            put("task_id", JsonNull)
            put("timestamp", Instant.now().toString())
            put("payload", payload)
        }
        ws.send(envelope.toString())
    }

    // ── INCOMING ─────────────────────────────────────────────────

    private val listener = object : WebSocketListener() {
        override fun onOpen(ws: WebSocket, response: Response) {
            reconnectAttempts = 0
            Log.d(TAG, "Connected")
        }

        override fun onMessage(ws: WebSocket, text: String) {
            handleEnvelope(text)
        }

        override fun onClosed(ws: WebSocket, code: Int, reason: String) {
            Log.d(TAG, "Closed: $code $reason")
            webSocket = null
            scheduleReconnect()
        }

        override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
            Log.d(TAG, "Connection failed: ${t.message}")
            webSocket = null
            scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        if (manuallyDisconnected) return
        reconnectAttempts++
        // True exponential now (1s→2s→4s→8s→16s, capped at 30s),
        // matching the backend dev's exact spec — was linear before
        // (2s/4s/6s/8s...), which stayed elevated too long across a
        // real outage instead of backing off properly.
        val delayMs = minOf(30_000L, 1_000L * (1L shl minOf(reconnectAttempts, 5)))
        handler.postDelayed({
            appContext?.let { connect(it) }
        }, delayMs)
    }

    private fun handleEnvelope(text: String) {
        try {
            val envelope = json.parseToJsonElement(text).jsonObject
            val event = envelope["event"]?.jsonPrimitive?.contentOrNull ?: return
            val payload = envelope["payload"]?.jsonObject ?: return

            when (event) {
                "state.changed" -> {
                    val state = payload["state"]?.jsonPrimitive?.contentOrNull ?: return
                    val label = payload["label"]?.jsonPrimitive?.contentOrNull
                    handler.post {
                        mainActivityRef?.get()?.applyStateEvent(state, label)
                    }
                }

                "workspace.open" -> {
                    val decoded = json.decodeFromJsonElement(WorkspaceOpenPayload.serializer(), envelope["payload"]!!)
                    handler.post {
                        mainActivityRef?.get()?.workspaceManager?.open(decoded)
                    }
                }

                "workspace.update" -> {
                    val decoded = json.decodeFromJsonElement(WorkspaceUpdatePayload.serializer(), envelope["payload"]!!)
                    handler.post {
                        mainActivityRef?.get()?.workspaceManager?.update(decoded)
                    }
                }

                "permission.required" -> {
                    val decoded = json.decodeFromJsonElement(PermissionRequiredPayload.serializer(), envelope["payload"]!!)
                    handler.post {
                        mainActivityRef?.get()?.showPermissionCard(decoded) { decision ->
                            sendPermissionResponse(decoded.permission_id, decision)
                        }
                    }
                }

                // Not in the original schema doc — added by the backend
                // dev to close a real gap: the existing [ACTION:...] tag
                // only works riding inside an in-flight HTTP response.
                // A permission-card decision has no such request — it
                // resolves on its own time over the socket, so the
                // approved action needs its own delivery event.
                "action.execute" -> {
                    val decoded = json.decodeFromJsonElement(ActionExecutePayload.serializer(), envelope["payload"]!!)
                    handler.post {
                        // Execute unconditionally — this must happen
                        // whether or not anything is currently on
                        // screen, same as the existing [ACTION:...]
                        // path doesn't care whether MainActivity is
                        // visible when it fires.
                        GideonClient.executeActionTrigger(decoded.action)

                        // Deliver the confirmation message two ways,
                        // since this can arrive seconds later or after
                        // the app's been backgrounded — no single
                        // delivery path is guaranteed to reach the user:
                        val addedToChat = mainActivityRef?.get()?.let { activity ->
                            activity.addMessage(decoded.message, false)
                            true
                        } ?: false

                        // Speak it too, but only if no voice session is
                        // active — never barges into a live conversation
                        // with an unrelated confirmation. If chat wasn't
                        // reachable AND no session is active either, the
                        // message still gets spoken via this path the
                        // next time an announce is possible — for now,
                        // best-effort delivery is the honest answer,
                        // not a guaranteed one, since neither surface
                        // may be available at the exact moment this
                        // arrives.
                        WakeWordService.announceIfIdle(decoded.message)

                        if (!addedToChat) {
                            Log.d(TAG, "action.execute message had no chat to reach: '${decoded.message}'")
                        }
                    }
                }

                // Forward-compat per schema §1 — unknown event types
                // are ignored, not an error, connection stays open.
                else -> Log.d(TAG, "Unknown event ignored: $event")
            }
        } catch (e: Exception) {
            // Malformed JSON — per schema, ignore and keep the
            // connection open, don't crash, don't disconnect.
            Log.d(TAG, "Failed to parse envelope: ${e.message}")
        }
    }
}
