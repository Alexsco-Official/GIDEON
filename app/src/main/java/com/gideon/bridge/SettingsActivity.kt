package com.gideon.bridge

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var personalityManager: PersonalityManager
    private lateinit var themeManager: ThemeManager
    private var isDark = true

    private val darkBg = Color.parseColor("#060D18")
    private val darkHeader = Color.parseColor("#0D1B2E")
    private val darkSurface = Color.parseColor("#0D1117")
    private val darkDivider = Color.parseColor("#1E3A5F")
    private val darkTextPrimary = Color.WHITE
    private val darkTextSecondary = Color.parseColor("#94A3B8")
    private val lightBg = Color.parseColor("#F8FAFC")
    private val lightHeader = Color.parseColor("#FFFFFF")
    private val lightSurface = Color.parseColor("#F1F5F9")
    private val lightDivider = Color.parseColor("#E2E8F0")
    private val lightTextPrimary = Color.parseColor("#1E293B")
    private val lightTextSecondary = Color.parseColor("#5B6B82") // contrast fix: was #94A3B8 (2.34:1 in light mode, matched dark-mode value) — now 4.95:1
    private val accentBlue = Color.parseColor("#2563EB")

    companion object {
        const val KEY_VOICE_ENABLED = "voice_enabled"
        const val KEY_SPEECH_SPEED = "speech_speed"
        const val KEY_WAKE_WORD_ENABLED = "wake_word_enabled"
        const val SPEED_SLOW = "slow"
        const val SPEED_NORMAL = "normal"
        const val SPEED_FAST = "fast"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        prefs = getSharedPreferences("gideon_settings", Context.MODE_PRIVATE)
        personalityManager = PersonalityManager(this)
        themeManager = ThemeManager(this)
        isDark = themeManager.isDark()

        applySettingsTheme()
        setupHeader()
        setupThemeToggle()
        setupNickname()
        setupVoiceToggle()
        setupSpeedOptions()
        setupWakeWordToggle()
        setupNotificationToggle()
        setupStrictMode()
        setupAssistantSection()
        setupClearMemory()
        setupVersion()
        setupVoiceSettings()
        setupCommandsRow()
        styleToggles()
    }

    override fun onResume() {
        super.onResume()
        val nc = NotificationController(this)
        val hasPermission = nc.hasPermission()
        prefs.edit().putBoolean("notification_reading", hasPermission).apply()
        try {
            val toggle = findViewById<Switch>(R.id.notificationToggle)
            toggle.isChecked = hasPermission
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onBackPressed() {
        super.onBackPressed()
        overridePendingTransition(
            android.R.anim.slide_in_left,
            android.R.anim.slide_out_right
        )
    }

    // ─── THEME ────────────────────────────────────────────────────
    private fun applySettingsTheme() {
        val bg = if (isDark) darkBg else lightBg
        val header = if (isDark) darkHeader else lightHeader
        val surface = if (isDark) darkSurface else lightSurface
        val divider = if (isDark) darkDivider else lightDivider
        val textPrimary = if (isDark) darkTextPrimary else lightTextPrimary
        val textSecondary = if (isDark) darkTextSecondary else lightTextSecondary

        try {
            findViewById<LinearLayout>(R.id.settingsRoot).setBackgroundColor(bg)
        } catch (e: Exception) {}
        try {
            findViewById<LinearLayout>(R.id.settingsHeader).setBackgroundColor(header)
        } catch (e: Exception) {}

        listOf(
            R.id.div1, R.id.div2, R.id.div3, R.id.div4,
            R.id.div5, R.id.div6, R.id.div7, R.id.div8
        ).forEach {
            try {
                findViewById<android.view.View>(it).setBackgroundColor(divider)
            } catch (e: Exception) {}
        }

        listOf(
            R.id.themeRow, R.id.nicknameRow, R.id.wakeWordRow,
            R.id.notificationRow, R.id.clearMemoryRow
        ).forEach {
            try {
                findViewById<LinearLayout>(it).setBackgroundColor(surface)
            } catch (e: Exception) {}
        }

        listOf(
            R.id.themeLabel, R.id.nicknameLabel, R.id.voiceLabel,
            R.id.speedLabel, R.id.wakeWordLabel, R.id.notificationLabel,
            R.id.clearMemoryLabel, R.id.versionLabel, R.id.assistantLabel,
            R.id.strictModeLabel,
            // bug fix: these had no id at all before, so they were
            // permanently stuck at their hardcoded XML colors and, in
            // light mode specifically, became nearly invisible
            // (near-white text on a light background, ~1.1:1 contrast)
            R.id.gideonVoiceLabel, R.id.voiceStyleLabel, R.id.commandsLabel
        ).forEach {
            try { findViewById<TextView>(it).setTextColor(textPrimary) }
            catch (e: Exception) {}
        }

        listOf(
            R.id.themeValue, R.id.nicknameValue, R.id.voiceSubLabel,
            R.id.wakeWordSubLabel, R.id.notificationSubLabel,
            R.id.clearMemorySubLabel, R.id.versionValue,
            R.id.assistantSubLabel, R.id.strictModeSubLabel,
            R.id.gideonVoiceSubLabel, R.id.commandsSubLabel
        ).forEach {
            try { findViewById<TextView>(it).setTextColor(textSecondary) }
            catch (e: Exception) {}
        }
    }

    // ─── HEADER ───────────────────────────────────────────────────
    private fun setupHeader() {
        try {
            findViewById<android.widget.ImageButton>(R.id.backButton)
                .setOnClickListener {
                    finish()
                    overridePendingTransition(
                        android.R.anim.slide_in_left,
                        android.R.anim.slide_out_right
                    )
                }
        } catch (e: Exception) {}
    }

    // ─── THEME TOGGLE ─────────────────────────────────────────────
    private fun setupThemeToggle() {
        val toggle = try { findViewById<Switch>(R.id.themeToggle) }
            catch (e: Exception) { return }
        val themeValue = try { findViewById<TextView>(R.id.themeValue) }
            catch (e: Exception) { null }

        val isLight = !themeManager.isDark()
        toggle.isChecked = isLight
        themeValue?.text = if (isLight) "Light" else "Dark"

        toggle.setOnCheckedChangeListener { _, isChecked ->
            isDark = !isChecked
            themeManager.setTheme(
                if (isChecked) ThemeManager.THEME_LIGHT else ThemeManager.THEME_DARK
            )
            themeValue?.text = if (isChecked) "Light" else "Dark"
            applySettingsTheme()
        }
    }

    // ─── STYLE TOGGLES ────────────────────────────────────────────
    private fun styleToggles() {
        val activeThumb = Color.parseColor("#2563EB")
        val activeTrack = Color.parseColor("#1E3A5F")
        val inactiveThumb = Color.parseColor("#475569")
        val inactiveTrack = Color.parseColor("#0F172A")

        listOf(
            R.id.themeToggle,
            R.id.voiceToggle,
            R.id.wakeWordToggle,
            R.id.notificationToggle
        ).forEach { id ->
            try {
                val toggle = findViewById<Switch>(id)
                val isChecked = toggle.isChecked
                toggle.thumbTintList =
                    android.content.res.ColorStateList.valueOf(
                        if (isChecked) activeThumb else inactiveThumb
                    )
                toggle.trackTintList =
                    android.content.res.ColorStateList.valueOf(
                        if (isChecked) activeTrack else inactiveTrack
                    )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun updateToggleColors(toggle: Switch, isChecked: Boolean) {
        val activeThumb = Color.parseColor("#2563EB")
        val activeTrack = Color.parseColor("#1E3A5F")
        val inactiveThumb = Color.parseColor("#475569")
        val inactiveTrack = Color.parseColor("#0F172A")
        toggle.thumbTintList = android.content.res.ColorStateList.valueOf(
            if (isChecked) activeThumb else inactiveThumb
        )
        toggle.trackTintList = android.content.res.ColorStateList.valueOf(
            if (isChecked) activeTrack else inactiveTrack
        )
    }

    // ─── NICKNAME ─────────────────────────────────────────────────
    private fun setupNickname() {
        val nicknameValue = try { findViewById<TextView>(R.id.nicknameValue) }
            catch (e: Exception) { return }
        nicknameValue.text = personalityManager.getNickname()

        try {
            findViewById<LinearLayout>(R.id.nicknameRow).setOnClickListener {
                showNicknameDialog()
            }
        } catch (e: Exception) {}
    }

    private fun showNicknameDialog() {
        val input = EditText(this).apply {
            setText(personalityManager.getNickname())
            setTextColor(if (isDark) Color.WHITE else Color.parseColor("#1E293B"))
            setHintTextColor(Color.GRAY)
            hint = "Enter nickname"
        }
        val container = FrameLayout(this).apply {
            setPadding(48, 24, 48, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Change nickname")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty()) {
                    personalityManager.setNickname(newName)
                    try {
                        findViewById<TextView>(R.id.nicknameValue).text = newName
                    } catch (e: Exception) {}
                    GideonClient.updateUserName(newName)
                    Toast.makeText(
                        this, "Nickname updated", Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ─── VOICE TOGGLE ─────────────────────────────────────────────
    private fun setupVoiceToggle() {
        val toggle = try { findViewById<Switch>(R.id.voiceToggle) }
            catch (e: Exception) { return }

        toggle.isChecked = prefs.getBoolean(KEY_VOICE_ENABLED, true)
        updateToggleColors(toggle, toggle.isChecked)

        toggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_VOICE_ENABLED, isChecked).apply()
            updateToggleColors(toggle, isChecked)
            Toast.makeText(
                this,
                if (isChecked) "Voice enabled" else "Voice disabled",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    
    
    private fun setupVoiceSettings() {
    val prefs = getSharedPreferences("gideon_settings", Context.MODE_PRIVATE)

    // ── Gideon Voice toggle ──────────────────────────────────────
    // ON  = natural Edge TTS voice via backend (default)
    // OFF = on-device Android TTS (instant, works fully offline)
    val gideonVoiceSwitch = findViewById<Switch>(R.id.gideonVoiceSwitch)
    gideonVoiceSwitch.isChecked = prefs.getBoolean("use_gideon_voice", true)

    gideonVoiceSwitch.setOnCheckedChangeListener { _, isChecked ->
        prefs.edit().putBoolean("use_gideon_voice", isChecked).apply()
        val label = if (isChecked) "Gideon Voice" else "Phone Voice"
        Toast.makeText(this, "Switched to $label", Toast.LENGTH_SHORT).show()
    }

    // ── Voice style picker (only matters when Gideon Voice is ON) ──
    val voiceStyleSpinner = findViewById<Spinner>(R.id.voiceStyleSpinner)
    val voiceStyles = listOf(
        "onyx"    to "Onyx (Calm Male)",
        "echo"    to "Echo (Deep Male)",
        "alloy"   to "Alloy (Neutral Male)",
        "fable"   to "Fable (British Male)",
        "nova"    to "Nova (Warm Female)",
        "shimmer" to "Shimmer (Soft Female)",
    )
    val adapter = ArrayAdapter(
        this, android.R.layout.simple_spinner_dropdown_item,
        voiceStyles.map { it.second }
    )
    voiceStyleSpinner.adapter = adapter

    val currentStyle = prefs.getString("gideon_voice_style", "onyx") ?: "onyx"
    val currentIndex = voiceStyles.indexOfFirst { it.first == currentStyle }
    if (currentIndex >= 0) voiceStyleSpinner.setSelection(currentIndex)

    voiceStyleSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(
            parent: AdapterView<*>?, view: View?, position: Int, id: Long
        ) {
            prefs.edit().putString("gideon_voice_style", voiceStyles[position].first).apply()
        }
        override fun onNothingSelected(parent: AdapterView<*>?) {}
    }
}

    // ─── SPEECH SPEED ─────────────────────────────────────────────
    private fun setupSpeedOptions() {
        val slowBtn = try { findViewById<LinearLayout>(R.id.speedSlow) }
            catch (e: Exception) { return }
        val normalBtn = try { findViewById<LinearLayout>(R.id.speedNormal) }
            catch (e: Exception) { return }
        val fastBtn = try { findViewById<LinearLayout>(R.id.speedFast) }
            catch (e: Exception) { return }
        val slowText = try { findViewById<TextView>(R.id.slowText) }
            catch (e: Exception) { return }
        val normalText = try { findViewById<TextView>(R.id.normalText) }
            catch (e: Exception) { return }
        val fastText = try { findViewById<TextView>(R.id.fastText) }
            catch (e: Exception) { return }

        val currentSpeed = prefs.getString(KEY_SPEECH_SPEED, SPEED_NORMAL)
        updateSpeedUI(
            currentSpeed ?: SPEED_NORMAL,
            slowBtn, normalBtn, fastBtn,
            slowText, normalText, fastText
        )

        slowBtn.setOnClickListener {
            prefs.edit().putString(KEY_SPEECH_SPEED, SPEED_SLOW).apply()
            updateSpeedUI(
                SPEED_SLOW, slowBtn, normalBtn, fastBtn,
                slowText, normalText, fastText
            )
            Toast.makeText(this, "Speed set to Slow", Toast.LENGTH_SHORT).show()
        }
        normalBtn.setOnClickListener {
            prefs.edit().putString(KEY_SPEECH_SPEED, SPEED_NORMAL).apply()
            updateSpeedUI(
                SPEED_NORMAL, slowBtn, normalBtn, fastBtn,
                slowText, normalText, fastText
            )
            Toast.makeText(this, "Speed set to Normal", Toast.LENGTH_SHORT).show()
        }
        fastBtn.setOnClickListener {
            prefs.edit().putString(KEY_SPEECH_SPEED, SPEED_FAST).apply()
            updateSpeedUI(
                SPEED_FAST, slowBtn, normalBtn, fastBtn,
                slowText, normalText, fastText
            )
            Toast.makeText(this, "Speed set to Fast", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateSpeedUI(
        selected: String,
        slowBtn: LinearLayout, normalBtn: LinearLayout, fastBtn: LinearLayout,
        slowText: TextView, normalText: TextView, fastText: TextView
    ) {
        val activeBg = R.drawable.speed_option_active_bg
        val inactiveBg = R.drawable.speed_option_bg
        slowBtn.setBackgroundResource(
            if (selected == SPEED_SLOW) activeBg else inactiveBg
        )
        normalBtn.setBackgroundResource(
            if (selected == SPEED_NORMAL) activeBg else inactiveBg
        )
        fastBtn.setBackgroundResource(
            if (selected == SPEED_FAST) activeBg else inactiveBg
        )
        slowText.setTextColor(
            // contrast fix: was #4A6670 (3.09:1 against speed_option_bg's
            // #0D1117) and accentBlue #2563EB (2.92:1 against speed_option
            // _active_bg's #0D2A30) — both failed WCAG AA
            if (selected == SPEED_SLOW) Color.parseColor("#5B8FF9")
            else Color.parseColor("#7688A0")
        )
        normalText.setTextColor(
            if (selected == SPEED_NORMAL) Color.parseColor("#5B8FF9")
            else Color.parseColor("#7688A0")
        )
        fastText.setTextColor(
            if (selected == SPEED_FAST) Color.parseColor("#5B8FF9")
            else Color.parseColor("#7688A0")
        )
    }

    // ─── WAKE WORD ────────────────────────────────────────────────
    private fun setupWakeWordToggle() {
        val toggle = try { findViewById<Switch>(R.id.wakeWordToggle) }
            catch (e: Exception) { return }
        val subLabel = try { findViewById<TextView>(R.id.wakeWordSubLabel) }
            catch (e: Exception) { null }

        val isEnabled = prefs.getBoolean(KEY_WAKE_WORD_ENABLED, true)
        toggle.isChecked = isEnabled
        updateToggleColors(toggle, isEnabled)
        subLabel?.text = if (isEnabled) "Say \"Hey Gideon\" to activate"
            else "Wake word is off"

        toggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_WAKE_WORD_ENABLED, isChecked).apply()
            updateToggleColors(toggle, isChecked)
            subLabel?.text = if (isChecked) "Say \"Hey Gideon\" to activate"
                else "Wake word is off"
            Toast.makeText(
                this,
                if (isChecked) "Wake word enabled" else "Wake word disabled",
                Toast.LENGTH_SHORT
            ).show()
        }

        val wakeRow = try { findViewById<LinearLayout>(R.id.wakeWordRow) }
            catch (e: Exception) { null }

        wakeRow?.setOnLongClickListener {
            AlertDialog.Builder(this)
                .setTitle("Wake Word Reliability Tips")
                .setMessage(
                    "For Hey Gideon to work reliably in background:\n\n" +
                    "1. Settings > Battery > Find Gideon\n" +
                    "   Set to No Restrictions\n\n" +
                    "2. Settings > Apps > Gideon > Battery\n" +
                    "   Select Unrestricted\n\n" +
                    "3. Keep Gideon in your recent apps\n" +
                    "   Do not swipe it away\n\n" +
                    "4. Some phones need Gideon added\n" +
                    "   to the auto-start list\n\n" +
                    "This is an Android system limitation."
                )
                .setPositiveButton("OK", null)
                .show()
            true
        }
    }

    // ─── NOTIFICATION TOGGLE ──────────────────────────────────────
    private fun setupNotificationToggle() {
        val toggle = try { findViewById<Switch>(R.id.notificationToggle) }
            catch (e: Exception) { return }

        val nc = NotificationController(this)
        val hasPermission = nc.hasPermission()
        toggle.isChecked = hasPermission
        updateToggleColors(toggle, hasPermission)
        prefs.edit().putBoolean("notification_reading", hasPermission).apply()

        toggle.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked && !nc.hasPermission()) {
                toggle.isChecked = false
                updateToggleColors(toggle, false)
                AlertDialog.Builder(this)
                    .setTitle("Notification Access Required")
                    .setMessage(
                        "To read notifications aloud:\n\n" +
                        "1. Tap Open Settings\n" +
                        "2. Find Gideon in the list\n" +
                        "3. Toggle it ON\n" +
                        "4. Come back here\n\n" +
                        "The toggle enables automatically once granted."
                    )
                    .setPositiveButton("Open Settings") { _, _ ->
                        nc.requestPermission()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            } else {
                prefs.edit().putBoolean("notification_reading", isChecked).apply()
                updateToggleColors(toggle, isChecked)
                Toast.makeText(
                    this,
                    if (isChecked) "Notification reading enabled"
                    else "Notification reading disabled",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // ─── STRICT MODE ──────────────────────────────────────────────
    private fun setupStrictMode() {
        val strictRow = try { findViewById<LinearLayout>(R.id.strictModeRow) }
            catch (e: Exception) { return }

        val sc = StrictModeController(this)
        val subLabel = try { findViewById<TextView>(R.id.strictModeSubLabel) }
            catch (e: Exception) { null }

        subLabel?.text = "${sc.getLevelName()} — ${sc.getLevelDescription()}"

        strictRow.setOnClickListener {
            val levels = arrayOf(
                "Off — No restrictions",
                "Gentle — Reminders and suggestions",
                "Focus — App time limits and blocking",
                "Discipline — Aggressive enforcement"
            )
            val current = sc.getLevel()

            AlertDialog.Builder(this)
                .setTitle("Strict Mode Level")
                .setSingleChoiceItems(levels, current) { dialog, which ->
                    sc.setLevel(which)
                    subLabel?.text =
                        "${sc.getLevelName()} — ${sc.getLevelDescription()}"
                    val msg = when (which) {
                        StrictModeController.LEVEL_GENTLE ->
                            "Gentle mode on."
                        StrictModeController.LEVEL_FOCUS ->
                            "Focus mode on. App time limits are active."
                        StrictModeController.LEVEL_DISCIPLINE ->
                            "Discipline mode on. Distractions will be blocked."
                        else -> "Strict mode off."
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    dialog.dismiss()
                }
                .setNeutralButton("Manage Apps") { _, _ ->
                    showManageBlockedApps(sc)
                }
                .setPositiveButton("Set Time Limits") { _, _ ->
                    showTimeLimitsDialog(sc)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showManageBlockedApps(sc: StrictModeController) {
        val apps = try {
            val pm = packageManager
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            pm.queryIntentActivities(intent, 0)
                .map { it.activityInfo.packageName }
                .distinct()
                .filter { it != "com.gideon.bridge" }
                .map { pkg ->
                    val label = try {
                        pm.getApplicationLabel(
                            pm.getApplicationInfo(pkg, 0)
                        ).toString()
                    } catch (e: Exception) { pkg }
                    Pair(pkg, label)
                }
                .sortedBy { it.second }
        } catch (e: Exception) { emptyList() }

        if (apps.isEmpty()) {
            Toast.makeText(this, "No apps found", Toast.LENGTH_SHORT).show()
            return
        }

        val labels = apps.map { it.second }.toTypedArray()
        val blocked = sc.getUserBlockedApps()
        val checked = apps.map { blocked.contains(it.first) }.toBooleanArray()

        AlertDialog.Builder(this)
            .setTitle("Apps to Monitor")
            .setMessage("Select apps Gideon should monitor and limit")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val pkg = apps[which].first
                if (isChecked) sc.addBlockedApp(pkg)
                else sc.removeBlockedApp(pkg)
            }
            .setPositiveButton("Done") { _, _ ->
                Toast.makeText(this, "App list updated", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showTimeLimitsDialog(sc: StrictModeController) {
        val options = arrayOf(
            "15 minutes", "30 minutes", "45 minutes", "1 hour", "2 hours"
        )
        val values = intArrayOf(15, 30, 45, 60, 120)
        val current = values.indexOfFirst {
            it == sc.getSessionLimitMinutes()
        }.coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("Session Limit Per App")
            .setSingleChoiceItems(options, current) { dialog, which ->
                sc.setSessionLimitMinutes(values[which])
                Toast.makeText(
                    this,
                    "Session limit set to ${options[which]}",
                    Toast.LENGTH_SHORT
                ).show()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ─── ASSISTANT SECTION ────────────────────────────────────────
    private fun setupAssistantSection() {
        val assistRow = try { findViewById<LinearLayout>(R.id.assistantRow) }
            catch (e: Exception) { return }

        assistRow.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Enable Gideon Assistant Features")
                .setMessage(
                    "For full assistant powers enable two things:\n\n" +
                    "1. DEFAULT ASSISTANT\n" +
                    "   Settings > Apps > Default apps >\n" +
                    "   Digital assistant > Select Gideon\n\n" +
                    "2. ACCESSIBILITY\n" +
                    "   Settings > Accessibility >\n" +
                    "   Downloaded apps > Gideon > Enable\n\n" +
                    "These allow Gideon to read the screen and " +
                    "respond to home button hold."
                )
                .setPositiveButton("Open Accessibility") { _, _ ->
                    try {
                        startActivity(
                            Intent(
                                android.provider.Settings
                                    .ACTION_ACCESSIBILITY_SETTINGS
                            )
                        )
                    } catch (e: Exception) {
                        Toast.makeText(
                            this, "Could not open settings", Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                .setNeutralButton("Device Admin") { _, _ ->
                    try {
                        startActivity(
                            Intent(
                                android.app.admin.DevicePolicyManager
                                    .ACTION_ADD_DEVICE_ADMIN
                            ).apply {
                                putExtra(
                                    android.app.admin.DevicePolicyManager
                                        .EXTRA_DEVICE_ADMIN,
                                    android.content.ComponentName(
                                        this@SettingsActivity,
                                        GideonDeviceAdmin::class.java
                                    )
                                )
                                putExtra(
                                    android.app.admin.DevicePolicyManager
                                        .EXTRA_ADD_EXPLANATION,
                                    "Required for Gideon to lock your device."
                                )
                            }
                        )
                    } catch (e: Exception) {
                        Toast.makeText(
                            this, "Could not open device admin", Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                .setNegativeButton("Later", null)
                .show()
        }
    }

    // ─── COMMANDS ROW ─────────────────────────────────────────────
    private fun setupCommandsRow() {
        try {
            findViewById<LinearLayout>(R.id.commandsRow).setOnClickListener {
                startActivity(Intent(this, CommandsActivity::class.java))
            }
        } catch (e: Exception) {}
    }

    // ─── CLEAR MEMORY ─────────────────────────────────────────────
    private fun setupClearMemory() {
        try {
            findViewById<LinearLayout>(R.id.clearMemoryRow).setOnClickListener {
                AlertDialog.Builder(this)
                    .setTitle("Clear Memory")
                    .setMessage(
                        "This will erase all conversation history " +
                        "and reset Gideon's memory. Are you sure?"
                    )
                    .setPositiveButton("Clear") { _, _ ->
                        MemoryManager(this).clear()
                        // bug fix: this never cleared persisted room
                        // chat history either — see ChatRoomManager
                        // .clearAllHistory() and ChatHistoryActivity
                        try {
                            ChatRoomManager(this).clearAllHistory()
                        } catch (e: Exception) { e.printStackTrace() }
                        GideonClient.clearMemory {}
                        Toast.makeText(
                            this, "Memory cleared", Toast.LENGTH_SHORT
                        ).show()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        } catch (e: Exception) {}
    }

    // ─── VERSION ──────────────────────────────────────────────────
    private fun setupVersion() {
        try {
            val version = packageManager.getPackageInfo(packageName, 0).versionName
            findViewById<TextView>(R.id.versionValue).text = version
        } catch (e: Exception) {
            try {
                findViewById<TextView>(R.id.versionValue).text = "1.0"
            } catch (e2: Exception) {}
        }
    }
}