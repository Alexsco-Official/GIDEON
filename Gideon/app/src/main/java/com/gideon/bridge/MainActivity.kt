package com.gideon.bridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer
import android.view.View
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.gideon.bridge.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    companion object {
        // Simple, standard-pattern foreground tracker — needed so
        // WakeWordService (and now GideonOverlayService) can know
        // whether to show in-app feedback (the embedded orb) or the
        // floating bubble's expanded state, without those being
        // redundant with each other. No third-party lifecycle library
        // needed for this — onStart/onStop below is reliable and
        // matches how Android actually defines "visible to the user."
        @Volatile var isInForeground = false
            private set
    }

    override fun onStart() {
        super.onStart()
        isInForeground = true

        // Per the backend dev's confirmed requirement: reconnect on
        // app foreground, in case the OS suspended/killed the
        // connection while backgrounded. connect() is a safe no-op if
        // already connected (checks webSocket != null internally), so
        // this is cheap to call on every single foreground transition
        // rather than trying to track "do we actually need this."
        GideonSocket.connect(this)
    }

    override fun onStop() {
        super.onStop()
        isInForeground = false
    }

    // ─── BINDING AND VIEWMODEL ────────────────────────────────────
    internal var _binding: ActivityMainBinding? = null
    internal val binding get() = _binding!!
    internal val viewModel: GideonViewModel by viewModels()
    private var sensorManager: android.hardware.SensorManager? = null
    private val tiltListener = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(event: android.hardware.SensorEvent) {
            // values[0]/[1] are tilt around the X/Y axes in m/s^2 for
            // TYPE_ACCELEROMETER — clamp and scale down to a gentle,
            // usable range rather than raw sensor noise.
            try {
                val x = (-event.values[0]).coerceIn(-6f, 6f)
                val y = (event.values[1]).coerceIn(-6f, 6f)
                binding.livingBackground.setTilt(x, y)
            } catch (e: Exception) { e.printStackTrace() }
        }
        override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
    }

    // ─── MANAGERS ─────────────────────────────────────────────────
    internal lateinit var themeManager: ThemeManager
    internal lateinit var chatRoomManager: ChatRoomManager
    internal lateinit var workspaceManager: GideonWorkspaceManager

    // ─── SPEECH ───────────────────────────────────────────────────
    internal lateinit var speechRecognizer: SpeechRecognizer
    internal lateinit var speechIntent: Intent

    // ─── CHAT STATE ───────────────────────────────────────────────
    internal var activeBotMessage: TextView? = null
    internal var activeBotText = ""
    internal var typingIndicatorView: View? = null
    internal var lastSentMessage = ""
    internal var currentRoom: ChatRoom? = null
    internal val rooms = mutableListOf<ChatRoom>()

    // ─── ASSISTANT STATE ──────────────────────────────────────────
    internal var isAssistantActive = false
    internal var isContinuousMode = false
    internal val handler = Handler(Looper.getMainLooper())

    // ─── SCREEN CONTEXT ───────────────────────────────────────────
    internal var lastScreenContext = ""

    // ─── THEME STATE ──────────────────────────────────────────────
    internal var isDarkTheme = true

    internal val darkBg = Color.parseColor("#060D18")
    internal val darkHeader = Color.parseColor("#0D1B2E")
    internal val darkInput = Color.parseColor("#0F172A")
    internal val darkDivider = Color.parseColor("#1E3A5F")
    internal val darkTextPrimary = Color.WHITE
    internal val darkTextSecondary = Color.parseColor("#94A3B8")

    internal val lightBg = Color.parseColor("#F8FAFC")
    internal val lightHeader = Color.parseColor("#FFFFFF")
    internal val lightInput = Color.parseColor("#F1F5F9")
    internal val lightDivider = Color.parseColor("#E2E8F0")
    internal val lightTextPrimary = Color.parseColor("#1E293B")
    internal val lightTextSecondary = Color.parseColor("#94A3B8")

    internal val accentBlue = Color.parseColor("#2563EB")

    // ─── BROADCAST RECEIVERS ──────────────────────────────────────
    internal val wakeWordReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                WakeWordService.ACTION_WAKE_WORD_DETECTED ->
                    onWakeWordDetected()
                "com.gideon.bridge.SESSION_ENDED" ->
                    onSessionEnded()
                "com.gideon.bridge.GIDEON_REPLY" -> {
                    val reply = intent.getStringExtra("reply") ?: return
                    runOnUiThread { addMessage(reply, false) }
                }
                "com.gideon.bridge.WAKE_COMMAND" -> {
                    val command = intent.getStringExtra("command") ?: return
                    runOnUiThread { addMessage(command, true) }
                }
            }
        }
    }

    internal val quickCommandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val command = intent?.getStringExtra("command") ?: return
            handleUserMessage(command)
        }
    }

    internal val screenContextReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val text = intent?.getStringExtra("text") ?: return
            val pkg = intent.getStringExtra("package") ?: ""
            if (text.isNotBlank()) {
                lastScreenContext = "Current app: $pkg\nScreen: $text"
            }
        }
    }

    internal val appChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // reserved for future context-aware responses
        }
    }

    // ─── LIFECYCLE ────────────────────────────────────────────────
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // permission check
        if (!PermissionActivity.allGranted(this)) {
            startActivity(Intent(this, PermissionActivity::class.java))
            finish()
            return
        }

        // privacy check
        if (!PrivacyActivity.hasAccepted(this)) {
            startActivity(Intent(this, PrivacyActivity::class.java))
            finish()
            return
        }

        // onboarding check
        val personality = PersonalityManager(this)
        if (!personality.isOnboardingDone()) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }

        _binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // ─── WORKSPACE ENGINE (Phase 5) ────────────────────────────
        // Routes workspace.open / workspace.update / connectivity
        // straight to whichever workspace UI is active. Add a new
        // `when` branch here each time a new workspace gets built —
        // Teaching and Coding are the only two that exist so far.
        workspaceManager = GideonWorkspaceManager(object : WorkspaceRenderer {

            override fun onModeChanged(mode: UIMode) {
                // Nothing else reacts to mode yet — safe to leave empty.
            }

            override fun onWorkspaceOpened(state: WorkspaceState) {
                val sendAction: (String) -> Unit = { action ->
                    if (action == WorkspaceAction.BACK) {
                        // Going back is a local UI decision, not
                        // something the backend needs to decide —
                        // handled here directly, never sent over the
                        // network like a real workspace.action.
                        workspaceManager.close()
                    } else {
                        // Real send now — the TODO is closed. GideonSocket
                        // is a standalone object (not tied to this
                        // Activity's lifecycle), so this works whether
                        // or not the connection is currently up; if it's
                        // down, the action is dropped rather than queued
                        // (see GideonSocket.send()'s reasoning comment).
                        GideonSocket.sendWorkspaceAction(state.workspace, action)
                    }
                }
                when (state.workspace) {
                    Workspace.teaching -> showTeachingWorkspace(state, sendAction)
                    Workspace.coding -> showCodingWorkspace(state, sendAction)
                    Workspace.research -> showResearchWorkspace(state, sendAction)
                    Workspace.planning -> showPlanningWorkspace(state, sendAction)
                    Workspace.writing -> showWritingWorkspace(state, sendAction)
                    Workspace.science -> showScienceWorkspace(state, sendAction)
                    Workspace.file -> showFileWorkspace(state, sendAction)
                    else -> {} // other workspaces not built yet
                }
            }

            override fun onWorkspaceUpdated(state: WorkspaceState) {
                when (state.workspace) {
                    Workspace.teaching -> updateTeachingWorkspace(state)
                    Workspace.coding -> updateCodingWorkspace(state)
                    Workspace.research -> updateResearchWorkspace(state)
                    Workspace.planning -> updatePlanningWorkspace(state)
                    Workspace.writing -> updateWritingWorkspace(state)
                    Workspace.science -> updateScienceWorkspace(state)
                    Workspace.file -> updateFileWorkspace(state)
                    else -> {}
                }
            }

            override fun onWorkspaceClosed() {
                hideTeachingWorkspace()
                hideCodingWorkspace()
                hideResearchWorkspace()
                hidePlanningWorkspace()
                hideWritingWorkspace()
                hideScienceWorkspace()
                hideFileWorkspace()
            }

            override fun onConnectivityChanged(offline: Boolean) {
                when (workspaceManager.activeWorkspace?.workspace) {
                    Workspace.teaching -> setTeachingWorkspaceOffline(offline)
                    Workspace.coding -> setCodingWorkspaceOffline(offline)
                    Workspace.research -> setResearchWorkspaceOffline(offline)
                    Workspace.planning -> setPlanningWorkspaceOffline(offline)
                    Workspace.writing -> setWritingWorkspaceOffline(offline)
                    Workspace.science -> setScienceWorkspaceOffline(offline)
                    Workspace.file -> setFileWorkspaceOffline(offline)
                    else -> {}
                }
            }
        })

        // Real backend connection — register so incoming state.changed/
        // workspace.open/permission.required events reach this Activity.
        // GideonSocket itself is started/kept alive by WakeWordService
        // (see its onCreate/onDestroy), not here, so voice-triggered
        // events still have somewhere to go even when this Activity
        // doesn't exist — this call only wires up the UI-dispatch side.
        GideonSocket.registerMainActivity(this)

        // Debug-only: long-press the orb to cycle through each built
        // workspace with sample data. See DebugWorkspaceTrigger.kt —
        // delete both once the real backend sends real workspace.open
        // events and this is no longer needed to test.
        setupDebugWorkspaceTrigger()

        // Permission card — separate from workspaceManager since it's
        // not tied to a workspace lifecycle, just a one-shot ask/answer.
        // TODO: wire the real permission.required decode from your
        // network layer to call showPermissionCard(payload) { decision ->
        //     // send permission.response with payload.permission_id + decision
        // }

        GideonClient.init(this)

        // Phase Ten ("before the user asks, Gideon prepares"):
        // checkHealth() has existed in GideonClient since before this
        // project started and was never once called anywhere in the
        // app. Proactively pinging it here — before setupOrb() even
        // runs, before any user interaction — means if the backend is
        // down, Gideon already knows before you've asked it anything.
        // Deliberately quiet on success (that's the expected default,
        // no need to announce it) and non-blocking on failure — a
        // status text change plus the real DANGER flash already built
        // in Phase Nine, not a dialog that stops you from using the
        // app. "Never interrupts."
        GideonClient.checkHealth { isHealthy ->
            if (!isHealthy) {
                try {
                    setStatus("Reconnecting...")
                    flashCoreDanger()
                } catch (e: Exception) { e.printStackTrace() }
            }
        }

        themeManager = ThemeManager(this)
        isDarkTheme = themeManager.isDark()
        chatRoomManager = ChatRoomManager(this)

        // keep wake word alive
        WakeWordJobService.schedule(this)

        // register quick command receiver
        registerQuickCommandReceiver()

        QuickCommandService.start(this)

        // ensure a default room exists for history saving
        ensureDefaultRoom()

        // setup UI

        setupOrb()
        startAdaptiveContextLoop()
        revealHeaderChrome() // starts visible, timer begins counting down from launch
        setupDrawer()
        setupViewSwitcher()
        applyTheme(animated = false)
        setupObservers()
        // setupSpeechRecognizer() removed — MainActivityVoice.kt's
        // separate SpeechRecognizer implementation is gone. Manual mic
        // taps now route through WakeWordService.requestManualSession()
        // directly (see MainActivitySetup.kt's micButton handler).
        setupButtons()
        setupSpeechCallbacks()

        viewModel.core.personalityManager.markLaunched()

        // welcome message after short delay
        Handler(Looper.getMainLooper()).postDelayed({
            showWelcomeMessage()
        }, 1000)
    }

    override fun onResume() {
        super.onResume()
        isDarkTheme = themeManager.isDark()
        applyTheme(animated = false)

        registerWakeWordReceiver()
        registerScreenContextReceiver()
        registerAppChangedReceiver()

        val wakeEnabled = getSharedPreferences(
            "gideon_settings", Context.MODE_PRIVATE
        ).getBoolean("wake_word_enabled", true)

        if (wakeEnabled) WakeWordService.start(this)
        else WakeWordService.stop(this)

        // Floating bubble — only actually creates a window if the
        // overlay permission is already granted (GideonOverlayService
        // checks Settings.canDrawOverlays() itself before adding the
        // view). Starting it unconditionally here is safe either way.
        // NOTE: nothing in the app currently requests this permission
        // anywhere — see the open flag about this in the accompanying
        // message. Without that request flow, this will silently do
        // nothing on a fresh install.
        GideonOverlayService.start(this)

        // Tilt parallax: only listens while the app is actually
        // visible — sensors are cheap but not free, no reason to keep
        // this running in the background.
        try {
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as? android.hardware.SensorManager
            val accelerometer = sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
            if (accelerometer != null) {
                sensorManager?.registerListener(tiltListener, accelerometer, android.hardware.SensorManager.SENSOR_DELAY_GAME)
            }
        } catch (e: Exception) { e.printStackTrace() }
    }

    override fun onPause() {
        super.onPause()
        safeUnregister(wakeWordReceiver)
        safeUnregister(screenContextReceiver)
        safeUnregister(appChangedReceiver)
        try { sensorManager?.unregisterListener(tiltListener) } catch (e: Exception) { e.printStackTrace() }
    }

    // Phase Eleven: called automatically by Android on any touch/key
    // event dispatched to this Activity — no manual touch
    // interception needed. Wakes the header chrome back to full
    // visibility on literally any interaction anywhere in the app.
    override fun onUserInteraction() {
        super.onUserInteraction()
        try { revealHeaderChrome() } catch (e: Exception) { e.printStackTrace() }
    }

    override fun onDestroy() {
        // Only unregister from GideonSocket, don't disconnect it — the
        // connection itself outlives this Activity (see WakeWordService),
        // this just stops routing incoming events to a dead Activity.
        GideonSocket.unregisterMainActivity()

        // Bug fix: this was throwing-and-catching on every fresh-install
        // launch (Splash -> MainActivity -> immediate redirect to
        // PermissionActivity before permissions are granted, destroying
        // MainActivity before speechRecognizer's lateinit ever gets set
        // up). Harmless — already caught, never crashed — but a proper
        // initialization check is cleaner than relying on an exception
        // for normal control flow.
        if (::speechRecognizer.isInitialized) {
            try { speechRecognizer.destroy() }
            catch (e: Exception) { e.printStackTrace() }
        }
        // quickCommandReceiver is a plain val (always constructed), not
        // lateinit — safeUnregister() already catches "never registered"
        // safely on its own, so this didn't need the same treatment.
        safeUnregister(quickCommandReceiver)
        // Bug fix (confirmed via crash log): the orb's old infinite-repeat
        // ValueAnimators used to survive Activity destruction and crash
        // touching `binding` after it was nulled below. GideonCoreView
        // (Phase One) fixes this at the source — its own animation clock
        // is started in onAttachedToWindow and cancelled in
        // onDetachedFromWindow, which the Android view system calls
        // automatically as this Activity's view hierarchy is torn down,
        // so no manual cancellation is needed here anymore.
        try { statusDotAnimator?.cancel() } catch (e: Exception) { e.printStackTrace() }
        stopAdaptiveContextLoop()
        stopGideonNotifications()
        stopCoreDangerFlash()
        stopHeaderChromeTimer()
        stopPlaceholderRotation()
        try { hideResponse() } catch (e: Exception) { e.printStackTrace() }
        try { hideResponse() } catch (e: Exception) { e.printStackTrace() }
        _binding = null
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
override fun onBackPressed() {
    // Drawer check removed — no drawer exists anymore.
    moveTaskToBack(true)
}

    // ─── RECEIVER REGISTRATION HELPERS ───────────────────────────
    private fun registerQuickCommandReceiver() {
        val filter = IntentFilter("com.gideon.bridge.QUICK_COMMAND")
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(
                    quickCommandReceiver, filter,
                    Context.RECEIVER_NOT_EXPORTED
                )
            } else {
                registerReceiver(quickCommandReceiver, filter)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun registerWakeWordReceiver() {
        val filter = IntentFilter(WakeWordService.ACTION_WAKE_WORD_DETECTED).also {
            it.addAction("com.gideon.bridge.SESSION_ENDED")
            it.addAction("com.gideon.bridge.GIDEON_REPLY")
            it.addAction("com.gideon.bridge.WAKE_COMMAND")
        }
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(
                    wakeWordReceiver, filter,
                    Context.RECEIVER_NOT_EXPORTED
                )
            } else {
                registerReceiver(wakeWordReceiver, filter)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun registerScreenContextReceiver() {
        val filter = IntentFilter("com.gideon.bridge.SCREEN_CONTEXT")
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(
                    screenContextReceiver, filter,
                    Context.RECEIVER_NOT_EXPORTED
                )
            } else {
                registerReceiver(screenContextReceiver, filter)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun registerAppChangedReceiver() {
        val filter = IntentFilter("com.gideon.bridge.APP_CHANGED")
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(
                    appChangedReceiver, filter,
                    Context.RECEIVER_NOT_EXPORTED
                )
            } else {
                registerReceiver(appChangedReceiver, filter)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun safeUnregister(receiver: BroadcastReceiver) {
        try { unregisterReceiver(receiver) }
        catch (e: Exception) { e.printStackTrace() }
    }

    // ─── DEFAULT ROOM ─────────────────────────────────────────────
    private fun ensureDefaultRoom() {
    try {
        val existingRooms = chatRoomManager.loadRooms()
        currentRoom = if (existingRooms.isEmpty()) {
            chatRoomManager.createRoom("General")
        } else {
            existingRooms.first()
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

    // ─── WELCOME MESSAGE ──────────────────────────────────────────
    internal fun MainActivity.showWelcomeMessage() {
    val name = try {
        PersonalityManager(this).getNickname().ifBlank { "there" }
    } catch (e: Exception) { "there" }

    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val greeting = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else      -> "Good evening"
    }

    val welcomeText = "$greeting, $name. I'm Gideon, your AI assistant. " +
        "Tap the mic to speak or switch to Chat to type."

    // show in voice mode response card
    showResponse(welcomeText)

    // add welcome card to chat container
    addWelcomeChatCard(name, greeting)

    // speak the welcome message — check voice setting before playing
    val prefs = getSharedPreferences("gideon_settings", Context.MODE_PRIVATE)
    if (prefs.getBoolean("voice_enabled", true)) {
        viewModel.speakSystem(welcomeText)
    }
}

    // addWelcomeChatCard(name, greeting) lives in MainActivityUI.kt —
    // it was previously duplicated here too, which caused an overload-
    // resolution ambiguity at the call site above. Removed in favor of
    // the single internal version in MainActivityUI.kt.

    // setStatus(text) lives in MainActivityUI.kt — it was previously
    // duplicated here as a member function, which silently shadowed the
    // fuller extension version (member functions win over extensions in
    // Kotlin). That meant orbStatusHint ("Listening...", "Speaking...",
    // etc.) and the Offline/Reconnect color states never actually ran.
    // Removed here so calls now resolve to the complete version.

    // ─── WAKE WORD ────────────────────────────────────────────────
    internal fun onWakeWordDetected() {
        // WakeWordService owns the full session now — it handles mic
        // capture, recognition, GideonCore, and the continuous loop.
        // MainActivity only updates UI state here.
        runOnUiThread {
            isAssistantActive = true
            isContinuousMode  = true
            startListeningAnimation()
            setStatus("Listening...")
        }
    }

    internal fun onSessionEnded() {
        runOnUiThread {
            isAssistantActive = false
            isContinuousMode  = false
            startIdleAnimation()
            setStatus("Online")
        }
    }

    // ─── RESTART WAKE WORD ────────────────────────────────────────
    internal fun restartWakeWord() {
        val enabled = getSharedPreferences(
            "gideon_settings", Context.MODE_PRIVATE
        ).getBoolean("wake_word_enabled", true)
        if (enabled) WakeWordService.start(this)
    }

    // ─── REBUILD CHAT (no-op in new UI) ──────────────────────────
    internal fun rebuildChat() {
        // chat history is now a separate screen
        // nothing to rebuild on main screen
    }

    // ─── AUTO NAME ROOM ───────────────────────────────────────────
    internal fun autoNameRoom(roomId: String, firstMessage: String) {
        try {
            val name = if (firstMessage.length > 30)
                firstMessage.take(30) + "..."
            else firstMessage
            chatRoomManager.renameRoom(roomId, name)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // ─── DP HELPER ────────────────────────────────────────────────
    internal val Int.dp: Int
        get() = (this * resources.displayMetrics.density + 0.5f).toInt()
}