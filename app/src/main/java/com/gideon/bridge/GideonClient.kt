package com.gideon.bridge

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object GideonClient {

    private const val TAG = "GideonClient"
    private const val BASE_URL =
        "https://binary-option-terminal-production-965b.up.railway.app"
    private const val TIMEOUT_MS = 15000

    private val executor = Executors.newCachedThreadPool()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var appContext: Context? = null
    private var deviceId: String = "default"

    /**
     * Location and file-search results arrive asynchronously, well
     * after the original chat turn's onSuccess/onError already fired —
     * they come from CommandToolHandler's own follow-up sendCommand()
     * call, triggered deep inside executeActionTrigger, not the
     * original sendMessage() call. GideonClient itself has no reference
     * to whatever screen is currently showing the chat, so rather than
     * invent a second delivery mechanism, this reuses the existing
     * "com.gideon.bridge.GIDEON_REPLY" local broadcast that
     * WakeWordService already sends for the same kind of out-of-band
     * reply, and that MainActivity's wakeWordReceiver already listens
     * for and appends to the chat via addMessage(). No Activity-side
     * changes needed — the receiver is already registered.
     *
     * Also broadcasts "com.gideon.bridge.SPEAK_REPLY", which
     * WakeWordService now listens for and speaks via its existing
     * core?.speak() path, the same one every normal voice-session reply
     * already goes through. If WakeWordService isn't running (e.g. wake
     * word disabled, or the request came from typed chat rather than a
     * voice session), this speak request is simply never picked up —
     * the chat bubble still shows either way via GIDEON_REPLY above.
     */
    fun deliverChatReply(reply: String) {
        if (reply.isBlank()) return
        val ctx = appContext ?: run {
            Log.w(TAG, "deliverChatReply: no context available, dropping: $reply")
            return
        }
        mainHandler.post {
            ctx.sendBroadcast(Intent("com.gideon.bridge.GIDEON_REPLY").apply {
                putExtra("reply", reply)
                setPackage(ctx.packageName)
            })
            ctx.sendBroadcast(Intent("com.gideon.bridge.SPEAK_REPLY").apply {
                putExtra("reply", reply)
                setPackage(ctx.packageName)
            })
        }
    }

    // Single shared OfflineCommandHandler instance, reused across every
    // executeActionTrigger() call instead of creating a new one each
    // time. This keeps pronoun-toggle memory (lastToggleAction etc)
    // consistent and avoids repeated object construction.
    private var sharedOfflineHandler: OfflineCommandHandler? = null

    // ─── INIT ─────────────────────────────────────────────────────
    fun init(context: Context) {
        appContext = context.applicationContext
        deviceId = getOrCreateDeviceId(context)
        sharedOfflineHandler = OfflineCommandHandler(appContext!!)
    }

    private fun getOrCreateDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences(
            "gideon_settings", Context.MODE_PRIVATE
        )
        var id = prefs.getString("device_id", null)
        if (id.isNullOrBlank()) {
            id = java.util.UUID.randomUUID().toString()
            prefs.edit().putString("device_id", id).apply()
        }
        return id
    }

    // ─── SEND MESSAGE ─────────────────────────────────────────────
    fun sendMessage(
        message: String,
        history: JSONArray = JSONArray(),
        personality: JSONObject = JSONObject(),
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        executor.execute {
            try {
                val body = JSONObject().apply {
                    put("action", "process")
                    put("data", message)
                    put("message", message)
                    put("device_id", deviceId)
                    put("user_name", getUserName())
                    put("nickname", getUserName())
                }

                val response = post("/run", body)

                if (response == null) {
                    Log.e(TAG, "Response was null - likely no internet")
                    mainHandler.post {
                        onError(
                            "No internet connection. " +
                            "Please check your network and try again."
                        )
                    }
                    return@execute
                }

                Log.d(TAG, "Raw response: $response")

                val reply = response.optString("reply", "")
                val actionTrigger = response.optString("action_trigger", "")

                Log.d(TAG, "Reply: '$reply'")
                Log.d(TAG, "Action trigger: '$actionTrigger'")

                if (reply.isBlank()) {
                    mainHandler.post {
                        onError(
                            "I did not receive a response. " +
                            "Please check your internet and try again."
                        )
                    }
                    return@execute
                }

                if (actionTrigger.isNotBlank() &&
                    actionTrigger != "None" &&
                    actionTrigger != "null"
                ) {
                    Log.d(TAG, "Executing action trigger: '$actionTrigger'")
                    mainHandler.post {
                        executeActionTrigger(actionTrigger)
                    }
                } else {
                    Log.d(TAG, "No action trigger in response")
                }

                mainHandler.post {
                    onSuccess(reply)
                }

            } catch (e: Exception) {
                Log.e(TAG, "sendMessage error: ${e.message}")
                val friendlyMsg = when (e) {
                    is java.net.UnknownHostException ->
                        "No internet connection. " +
                        "Please check your network and try again."
                    is java.net.SocketTimeoutException ->
                        "Connection timed out. Please try again."
                    is java.net.ConnectException ->
                        "Cannot reach server. Please check your internet."
                    else -> buildFriendlyError(e.message ?: "")
                }
                mainHandler.post { onError(friendlyMsg) }
            }
        }
    }

    // ─── TTS REQUEST ─────────────────────────────────────────────
    // Calls the backend /tts endpoint (Edge TTS primary, OpenAI
    // fallback server-side). Gate renamed from openai_tts_enabled to
    // use_gideon_voice, and now DEFAULTS TO TRUE so it actually fires
    // without needing a settings screen first. Voice style is also
    // read from prefs instead of being hardcoded to "onyx".
    fun requestTTS(
        text: String,
        onAudio: (ByteArray) -> Unit,
        onFallback: () -> Unit
    ) {
        executor.execute {
            try {
                val context = appContext ?: run {
                    mainHandler.post { onFallback() }
                    return@execute
                }

                val prefs = context.getSharedPreferences(
                    "gideon_settings",
                    Context.MODE_PRIVATE
                )

                if (!prefs.getBoolean("use_gideon_voice", true)) {
                    Log.d(TAG, "Gideon Voice disabled in settings, using fallback")
                    mainHandler.post { onFallback() }
                    return@execute
                }

                val voice = prefs.getString("gideon_voice_style", "onyx") ?: "onyx"

                val body = JSONObject().apply {
                    put("text", text)
                    put("voice", voice)
                    put("device_id", deviceId)
                }

                val response = post("/tts", body)
                val audioB64 = response?.optString("audio", "") ?: ""

                if (audioB64.isNotBlank()) {
                    val audioBytes = android.util.Base64.decode(
                        audioB64, android.util.Base64.DEFAULT
                    )
                    Log.d(TAG, "TTS audio received: ${audioBytes.size} bytes")
                    mainHandler.post { onAudio(audioBytes) }
                } else {
                    val err = response?.optString("error", "no audio in response") ?: "null response"
                    Log.w(TAG, "TTS returned no audio: $err")
                    mainHandler.post { onFallback() }
                }
            } catch (e: Exception) {
                Log.e(TAG, "TTS error: ${e.message}")
                mainHandler.post { onFallback() }
            }
        }
    }

    // ─── SEND COMMAND ─────────────────────────────────────────────
    fun sendCommand(
        action: String,
        data: String,
        callback: (String) -> Unit
    ) {
        executor.execute {
            try {
                val body = JSONObject().apply {
                    put("action", action)
                    put("data", data)
                    put("message", data)
                    put("device_id", deviceId)
                    put("user_name", getUserName())
                }

                val response = post("/run", body)
                val reply = response?.optString("reply", "") ?: ""
                mainHandler.post { callback(reply) }

            } catch (e: Exception) {
                Log.e(TAG, "sendCommand error: ${e.message}")
                mainHandler.post { callback("") }
            }
        }
    }

    // ─── UPDATE USER NAME ─────────────────────────────────────────
    fun updateUserName(name: String) {
        executor.execute {
            try {
                val body = JSONObject().apply {
                    put("action", "update_name")
                    put("data", name)
                    put("device_id", deviceId)
                    put("user_name", name)
                    put("nickname", name)
                }
                post("/run", body)
            } catch (e: Exception) {
                Log.e(TAG, "updateUserName error: ${e.message}")
            }
        }
    }

    // ─── CLEAR MEMORY ─────────────────────────────────────────────
    fun clearMemory(onDone: () -> Unit) {
        executor.execute {
            try {
                val body = JSONObject().apply {
                    put("action", "clear_memory")
                    put("device_id", deviceId)
                    put("user_name", getUserName())
                }
                post("/run", body)
                mainHandler.post { onDone() }
            } catch (e: Exception) {
                Log.e(TAG, "clearMemory error: ${e.message}")
                mainHandler.post { onDone() }
            }
        }
    }

    // ─── HEALTH CHECK ─────────────────────────────────────────────
    fun checkHealth(callback: (Boolean) -> Unit) {
        executor.execute {
            try {
                val url = URL("$BASE_URL/health")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                conn.requestMethod = "GET"
                val code = conn.responseCode
                mainHandler.post { callback(code == 200) }
            } catch (e: Exception) {
                mainHandler.post { callback(false) }
            }
        }
    }

    // ─── NORMALIZE ACTION ─────────────────────────────────────────
    private fun normalizeAction(action: String): String {
        val lower = action.lowercase().trim()
        return when {
            lower.contains("lock") && lower.contains("phone") -> "lock my phone"
            lower.contains("lock") && lower.contains("device") -> "lock my phone"
            lower.contains("lock") && lower.contains("screen") -> "lock my phone"
            lower == "lock it" || lower == "lock" -> "lock my phone"
            lower.contains("flash") && (lower.contains("on") ||
                lower.contains("turn on")) -> "flashlight on"
            lower.contains("torch") && lower.contains("on") -> "flashlight on"
            lower.contains("flash") && (lower.contains("off") ||
                lower.contains("turn off")) -> "flashlight off"
            lower.contains("torch") && lower.contains("off") -> "flashlight off"
            lower.contains("silent") -> "silent mode"
            lower.contains("vibrate") && lower.contains("mode") -> "vibrate mode"
            lower.contains("ring mode") || lower.contains("normal mode") -> "ring mode"
            lower.contains("screenshot") || lower.contains("screen shot") ->
                "take screenshot"
            lower.contains("capture screen") || lower.contains("snap screen") ->
                "take screenshot"
            lower.startsWith("open ") -> lower
            lower.contains("open whatsapp") -> "open whatsapp"
            lower.contains("open instagram") -> "open instagram"
            lower.contains("open youtube") -> "open youtube"
            lower.contains("open spotify") -> "open spotify"
            lower.contains("open camera") -> "open camera"
            lower.contains("open chrome") -> "open chrome"
            lower.contains("open gmail") -> "open gmail"
            lower.contains("open twitter") -> "open twitter"
            lower.contains("open facebook") -> "open facebook"
            lower.contains("open telegram") -> "open telegram"
            lower.contains("open files") -> "open files"
            lower.contains("open gallery") -> "open gallery"
            lower.contains("open maps") -> "open maps"
            lower.contains("do not disturb on") || lower == "dnd on" ||
                lower.contains("enable dnd") -> "do not disturb on"
            lower.contains("do not disturb off") || lower == "dnd off" ||
                lower.contains("disable dnd") -> "do not disturb off"
            lower.contains("home screen") || lower == "go home" ||
                lower == "home" -> "go home"
            lower.contains("go back") || lower == "back" -> "go back"
            lower.contains("recent") -> "recent apps"
            lower.contains("notification") && lower.contains("open") ->
                "open notifications"
            lower.contains("battery") -> "battery level"
            lower.contains("min brightness") || lower.contains("dim") ||
                lower.contains("decrease brightness") ||
                lower.contains("lower brightness") -> "min brightness"
            lower.contains("max brightness") || lower.contains("full brightness") ||
                lower.contains("brightest") -> "max brightness"
            lower.contains("increase brightness") ||
                lower.contains("brighter") -> "increase brightness"
            lower.contains("min volume") || lower.contains("lowest volume") ->
                "min volume"
            lower.contains("max volume") || lower.contains("full volume") ||
                lower.contains("maximum volume") -> "max volume"
            lower.contains("volume up") || lower.contains("increase volume") ->
                "volume up"
            lower.contains("volume down") || lower.contains("lower volume") ||
                lower.contains("decrease volume") -> "volume down"
            lower.contains("mute") && !lower.contains("unmute") -> "mute"
            lower.contains("unmute") -> "unmute"
            lower.contains("sleep mode") -> "sleep mode"
            lower.contains("study mode") -> "study mode"
            lower.contains("work mode") -> "work mode"
            lower.contains("morning routine") -> "morning routine"
            lower.contains("focus session") -> "focus session"
            lower.contains("gaming mode") -> "gaming mode"
            lower.contains("reading mode") -> "reading mode"
            lower.contains("commute mode") -> "commute mode"
            lower.contains("presentation mode") -> "presentation mode"
            lower.contains("focus mode") ||
                lower.contains("strict mode focus") -> "strict mode focus"
            lower.contains("strict mode discipline") ||
                lower.contains("discipline mode") -> "strict mode discipline"
            lower.contains("strict mode off") ||
                lower.contains("focus mode off") -> "strict mode off"
            lower.contains("strict mode") -> "strict mode on"
            lower.contains("play music") -> "play music"
            lower.contains("pause music") || lower.contains("pause") -> "pause music"
            lower.contains("next song") || lower.contains("skip") -> "next song"
            lower.contains("weather") -> "weather"
            lower.contains("news") -> "latest news"
            lower.contains("storage") -> "how much storage"
            lower.contains("internet") || lower.contains("connected") ->
                "check internet"
            lower.contains("wifi") -> "wifi settings"
            lower.contains("bluetooth") -> "bluetooth settings"
            lower.contains("clipboard") -> "read clipboard"
            lower.contains("read") && lower.contains("screen") -> "read my screen"
            lower.contains("what") && lower.contains("screen") -> "read my screen"
            lower.contains("what do you see") -> "read my screen"
            lower.startsWith("search for ") -> lower
            lower.startsWith("search ") -> lower
            lower.startsWith("call ") -> lower
            else -> lower
        }
    }

    // ─── EXECUTE ACTION TRIGGER ───────────────────────────────────
    fun executeActionTrigger(action: String) {
        val ctx = appContext ?: run {
            Log.e(TAG, "executeActionTrigger: appContext is null")
            return
        }

        // Structured tool calls arrive as JSON, e.g.
        // {"tool": "sms", "params": {"number": "...", "message": "..."}}
        // Only dispatched if it actually parses as JSON with a "tool"
        // field and ToolRegistry recognizes the name, otherwise falls
        // through to the legacy phrase-matching path below untouched.
        val trimmed = action.trim()
        if (trimmed.startsWith("{")) {
            try {
                val json = org.json.JSONObject(trimmed)
                val toolName = json.optString("tool", "")
                if (toolName.isNotBlank()) {
                    val params = json.optJSONObject("params") ?: org.json.JSONObject()
                    val handled = CommandToolHandler.dispatch(ctx, toolName, params)
                    if (handled) return
                    Log.w(TAG, "Unrecognized tool '$toolName', falling back to phrase matching")
                }
            } catch (e: org.json.JSONException) {
                Log.w(TAG, "action_trigger looked like JSON but failed to parse: ${e.message}")
            }
        }

        val normalized = normalizeAction(action)
        Log.d(TAG, "executeActionTrigger: '$action' -> '$normalized'")

        try {
            // use the shared instance so toggle-memory (lastToggleAction
            // etc) stays consistent; falls back to a fresh instance only
            // if init() was somehow never called
            val offlineHandler = sharedOfflineHandler ?: OfflineCommandHandler(ctx)

            val agentKeywords = listOf(
                "sleep mode", "study mode", "morning routine",
                "work mode", "focus session", "gaming mode",
                "reading mode", "commute mode", "presentation mode",
                "emergency", "daily report", "optimize my phone",
                "going out", "prepare my class"
            )
            val agentMatch = agentKeywords.firstOrNull { normalized.contains(it) }
            if (agentMatch != null) {
                Log.d(TAG, "Routing to agent: $agentMatch")
                offlineHandler.handle(agentMatch)
                return
            }

            val normalResult = offlineHandler.handle(normalized)
            if (normalResult.handled) return

            if (normalized != action.lowercase().trim()) {
                val originalResult = offlineHandler.handle(action.lowercase().trim())
                if (originalResult.handled) return
            }

            if (normalized.startsWith("open ")) {
                val appName = normalized.removePrefix("open ").trim()
                val result = offlineHandler.handle("open $appName")
                if (result.handled) return
            }

            if (normalized.startsWith("call ")) {
                val contact = normalized.removePrefix("call ").trim()
                val result = offlineHandler.handle("call $contact")
                if (result.handled) return
            }

            if (normalized.contains("brightness")) {
                val result = when {
                    normalized.contains("min") || normalized.contains("dim") ->
                        offlineHandler.handle("min brightness")
                    normalized.contains("max") || normalized.contains("full") ->
                        offlineHandler.handle("max brightness")
                    normalized.contains("increase") ->
                        offlineHandler.handle("increase brightness")
                    normalized.contains("decrease") ->
                        offlineHandler.handle("decrease brightness")
                    else -> offlineHandler.handle(normalized)
                }
                if (result.handled) return
            }

            if (normalized.contains("volume")) {
                val result = when {
                    normalized.contains("min") || normalized.contains("down") ->
                        offlineHandler.handle("min volume")
                    normalized.contains("max") || normalized.contains("up") ||
                        normalized.contains("full") ->
                        offlineHandler.handle("max volume")
                    else -> offlineHandler.handle(normalized)
                }
                if (result.handled) return
            }

            val stripped = normalized
                .replace(
                    Regex("(?i)please|can you|would you|could you|for me|now"),
                    ""
                )
                .replace(Regex("\\s+"), " ")
                .trim()

            if (stripped != normalized && stripped.isNotBlank()) {
                val strippedResult = offlineHandler.handle(stripped)
                if (strippedResult.handled) return
            }

            Log.w(TAG, "No handler matched for: '$action'")

        } catch (e: Exception) {
            Log.e(TAG, "executeActionTrigger error: ${e.message}")
        }
    }

    // ─── FRIENDLY ERROR MESSAGES ──────────────────────────────────
    private fun buildFriendlyError(raw: String): String {
        val lower = raw.lowercase()
        return when {
            raw == "no_connection" ||
            lower.contains("unknownhost") ||
            lower.contains("unable to resolve") ||
            lower.contains("failed to connect") ->
                "No internet connection. Please check your network and try again."
            lower.contains("sockettimeout") ||
            lower.contains("timeout") ||
            lower.contains("timed out") ->
                "The request timed out. Check your connection and try again."
            lower.contains("connection refused") ||
            lower.contains("connectexception") ->
                "Cannot reach the server right now. Please try again in a moment."
            lower.contains("500") ->
                "The server ran into a problem. Please try again shortly."
            lower.contains("401") || lower.contains("403") ->
                "Server authentication issue. Please try again."
            lower.contains("429") ->
                "Too many requests. Please wait a moment before trying again."
            lower.contains("eofexception") ||
            lower.contains("empty") ->
                "Got an empty response. Please try again."
            else ->
                "Something went wrong. Please try again."
        }
    }

    // ─── HTTP POST ────────────────────────────────────────────────
    private fun post(path: String, body: JSONObject): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$BASE_URL$path")
            conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.doOutput = true
            conn.doInput = true

            val writer = OutputStreamWriter(conn.outputStream, "UTF-8")
            writer.write(body.toString())
            writer.flush()
            writer.close()

            val responseCode = conn.responseCode
            val stream = if (responseCode in 200..299) {
                conn.inputStream
            } else {
                conn.errorStream
            }

            val response = stream?.bufferedReader(Charsets.UTF_8)?.readText() ?: ""
            if (response.isBlank()) return null

            JSONObject(response)

        } catch (e: Exception) {
            Log.e(TAG, "POST $path error: ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }

    // ─── HELPERS ──────────────────────────────────────────────────
    private fun getUserName(): String {
        return try {
            val ctx = appContext ?: return "User"
            // PersonalityManager stores the real name in "gideon_personality"
            // under keys "user_nickname" / "user_name" — NOT in "gideon_settings"
            // under "nickname". Reading the wrong file was causing the server
            // to always receive "User" instead of the real name.
            val personalityPrefs = ctx.getSharedPreferences(
                "gideon_personality", Context.MODE_PRIVATE
            )
            val nickname = personalityPrefs.getString("user_nickname", "") ?: ""
            if (nickname.isNotBlank()) return nickname

            val fullName = personalityPrefs.getString("user_name", "") ?: ""
            if (fullName.isNotBlank()) return fullName

            "User"
        } catch (e: Exception) {
            "User"
        }
    }

    fun getDeviceId(): String = deviceId
}