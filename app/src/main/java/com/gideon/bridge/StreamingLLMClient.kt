package com.gideon.bridge

import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

// ================================================================
// PHASE 2 — STREAMING LLM CLIENT
// ----------------------------------------------------------------
// Connects to the /stream SSE endpoint on Railway and reads sentence
// chunks as they arrive. Each complete sentence is sent to TTSQueue
// immediately — TTS starts on sentence 1 while sentence 2, 3...
// are still being generated on the server.
//
// SSE format from server:
//   data: <sentence>\n\n          → sentence chunk, hand to TTSQueue
//   data: [ACTION:<cmd>]\n\n     → execute device action
//   data: [ERROR]<message>\n\n   → error, deliver as reply text
//   data: [DONE]\n\n             → stream complete
// ================================================================
class StreamingLLMClient(private val context: Context) {

    companion object {
        private const val TAG         = "StreamingLLM"
        private const val BASE_URL    = "https://binary-option-terminal-production-965b.up.railway.app"
        private const val TIMEOUT_MS  = 30_000
    }

    private val scope      = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val mainThread = android.os.Handler(android.os.Looper.getMainLooper())

    // Bug fix: ConversationController.sendMessage() used to be the only
    // path to the server, and it did two things beyond the HTTP call —
    // enriched the prompt with personality context, and saved every
    // exchange to memory once the reply came back. StreamingLLMClient
    // was added later as a faster path (used directly by WakeWordService,
    // and now also by GideonCore's manual mic-tap/typed-chat path) but
    // never replicated either of those two things — so streamed
    // conversations were silently not being remembered, and weren't
    // getting the personality-flavored prompt either. Fixing it here
    // once fixes it for every caller instead of requiring each call
    // site to remember to do both steps itself.
    private val memoryManager      = MemoryManager(context)
    private val personalityManager = PersonalityManager(context)

    // ── CALLBACKS ─────────────────────────────────────────────────
    var onSentence:    ((String) -> Unit)? = null  // each sentence chunk
    var onFullReply:   ((String) -> Unit)? = null  // full assembled reply
    var onActionTrigger: ((String) -> Unit)? = null
    var onError:       ((String) -> Unit)? = null
    var onDone:        (() -> Unit)? = null

    private var activeJob: Job? = null

    // ── STREAM MESSAGE ────────────────────────────────────────────
    fun streamMessage(message: String) {
        // cancel any in-flight stream
        activeJob?.cancel()

        activeJob = scope.launch {
            var conn: HttpURLConnection? = null
            val fullReplyBuilder = StringBuilder()
            val enrichedMessage = try {
                personalityManager.enrichPrompt(message)
            } catch (e: Exception) {
                e.printStackTrace()
                message
            }

            try {
                val body = JSONObject().apply {
                    put("action",    "process")
                    put("data",      enrichedMessage)
                    put("message",   enrichedMessage)
                    put("device_id", GideonClient.getDeviceId())
                    put("user_name", getUserName())
                    put("nickname",  getUserName())
                }

                val url = URL("$BASE_URL/stream")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type",  "application/json")
                    setRequestProperty("Accept",        "text/event-stream")
                    setRequestProperty("Cache-Control", "no-cache")
                    connectTimeout = TIMEOUT_MS
                    readTimeout    = TIMEOUT_MS
                    doOutput = true
                    doInput  = true
                }

                val writer = OutputStreamWriter(conn.outputStream, "UTF-8")
                writer.write(body.toString())
                writer.flush()
                writer.close()

                val code = conn.responseCode
                if (code !in 200..299) {
                    Log.e(TAG, "HTTP $code from /stream")
                    mainThread.post {
                        onError?.invoke("Connection error ($code). Please try again.")
                    }
                    return@launch
                }

                val reader = BufferedReader(
                    InputStreamReader(conn.inputStream, Charsets.UTF_8)
                )

                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    if (!isActive) break  // coroutine cancelled — stop reading
                    val raw = line ?: continue
                    if (!raw.startsWith("data: ")) continue

                    val payload = raw.removePrefix("data: ").trim()

                    when {
                        payload == "[DONE]" -> {
                            val full = fullReplyBuilder.toString().trim()
                            Log.d(TAG, "Stream complete. Full reply length: ${full.length}")
                            if (full.isNotBlank()) {
                                try {
                                    memoryManager.save(message, full)
                                } catch (e: Exception) { e.printStackTrace() }
                            }
                            mainThread.post {
                                onFullReply?.invoke(full)
                                onDone?.invoke()
                            }
                            break
                        }

                        payload.startsWith("[ERROR]") -> {
                            val errMsg = payload.removePrefix("[ERROR]")
                            Log.w(TAG, "Stream error: $errMsg")
                            mainThread.post { onError?.invoke(errMsg) }
                            break
                        }

                        payload.startsWith("[ACTION:") && payload.endsWith("]") -> {
                            val action = payload
                                .removePrefix("[ACTION:")
                                .removeSuffix("]")
                                .trim()
                            Log.d(TAG, "Stream action: $action")
                            mainThread.post { onActionTrigger?.invoke(action) }
                        }

                        payload.isNotBlank() -> {
                            // regular sentence chunk
                            fullReplyBuilder.append(payload).append(" ")
                            Log.d(TAG, "Stream sentence: ${payload.take(60)}...")
                            mainThread.post { onSentence?.invoke(payload) }
                        }
                    }
                }

                reader.close()

            } catch (e: CancellationException) {
                Log.d(TAG, "Stream cancelled")
                // A barge-in calls cancel(), which cancels this coroutine —
                // that used to mean whatever had already streamed back was
                // just dropped, never saved anywhere. Same bug as the
                // server side (see _stream_groq's GeneratorExit handling):
                // if the user interrupts Gideon mid-sentence, both sides
                // need to remember what was actually said up to that
                // point, or a follow-up like "wait, what were you saying"
                // has nothing to work with.
                val partial = fullReplyBuilder.toString().trim()
                if (partial.isNotBlank()) {
                    try {
                        memoryManager.save(message, partial)
                        Log.d(TAG, "Saved partial reply on barge-in (${partial.length} chars)")
                    } catch (ex: Exception) { ex.printStackTrace() }
                }
            } catch (e: java.net.SocketTimeoutException) {
                Log.e(TAG, "Stream timeout: ${e.message}")
                mainThread.post {
                    onError?.invoke("Connection timed out. Please try again.")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Stream error: ${e.message}")
                mainThread.post {
                    onError?.invoke("Something went wrong. Please try again.")
                }
            } finally {
                conn?.disconnect()
            }
        }
    }

    // ── CANCEL ────────────────────────────────────────────────────
    // Call this when the user interrupts Gideon mid-sentence.
    // Cancels the in-flight HTTP stream so we stop receiving chunks
    // for the reply that's being discarded.
    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        Log.d(TAG, "Stream cancelled by caller")
    }

    fun isActive(): Boolean = activeJob?.isActive == true

    // ── SHUTDOWN ──────────────────────────────────────────────────
    fun shutdown() {
        activeJob?.cancel()
        scope.cancel()
    }

    private fun getUserName(): String {
        return try {
            val prefs = context.getSharedPreferences(
                "gideon_personality", Context.MODE_PRIVATE
            )
            val nick = prefs.getString("user_nickname", "") ?: ""
            if (nick.isNotBlank()) nick
            else prefs.getString("user_name", "User") ?: "User"
        } catch (e: Exception) { "User" }
    }
}
