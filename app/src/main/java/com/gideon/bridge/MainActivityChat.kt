package com.gideon.bridge

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// ─── FLOATING CONTROLS ──────────────────────────────────────────
// Replaces the old drawer entirely. Settings gets its own standalone
// floating button now (was buried in the drawer before); New Chat,
// Commands, About, and Memory (history) fold into the new lightweight
// More popup instead — see showMoreMenu() in MainActivityMoreMenu.kt.
internal fun MainActivity.setupDrawer() {
    binding.settingsButton.setOnClickListener {
        startActivity(Intent(this, SettingsActivity::class.java))
        overridePendingTransition(
            android.R.anim.slide_in_left, android.R.anim.slide_out_right
        )
    }

    binding.moreButton.setOnClickListener {
        showMoreMenu()
    }

    binding.deleteChatButton.setOnClickListener {
        currentRoom?.let { room ->
            android.app.AlertDialog.Builder(this)
                .setTitle("Clear chat?")
                .setMessage("This will clear the current conversation.")
                .setPositiveButton("Clear") { _, _ ->
                    try {
                        binding.chatContainer.removeAllViews()
                        // FIX: delete the room's message file rather than
                        // writing a blank entry, which left ghost records on disk
                        clearRoomMessages(room.id)
                    } catch (e: Exception) { e.printStackTrace() }
                    hideResponse()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    binding.themeToggleButton.setOnClickListener {
        isDarkTheme = !isDarkTheme
        themeManager.setTheme(
            if (isDarkTheme) ThemeManager.THEME_DARK else ThemeManager.THEME_LIGHT
        )
        setupOrb()
        applyTheme(false)
    }

    // Switch back to voice mode — lives inside chatInputBar itself now
    // (see activity_main.xml), not a separate floating element.
    binding.chatBackToVoice.setOnClickListener {
        updateViewMode(true, animate = true)
    }
}

// ─── NEW ROOM ─────────────────────────────────────────────────────
// Extracted so both the drawer button and the header + button use
// exactly the same logic, and both persist the new room as active.
internal fun MainActivity.openNewRoom() {
    try {
        val room = chatRoomManager.createRoom("New Chat")
        currentRoom = room
        // FIX: persist the new room as active so the next app open
        // restores this room instead of the previous one
        chatRoomManager.setActiveRoomId(room.id)
        hideResponse()
        try { binding.chatContainer.removeAllViews() } catch (e: Exception) {}
    } catch (e: Exception) { e.printStackTrace() }
}

// ─── CLEAR ROOM MESSAGES ──────────────────────────────────────────
// Deletes the room's message file properly instead of writing a
// blank entry, which previously left ghost records on disk.
private fun MainActivity.clearRoomMessages(roomId: String) {
    try {
        val file = java.io.File(filesDir, "room_${roomId}.json")
        if (file.exists()) file.delete()
    } catch (e: Exception) { e.printStackTrace() }
}

// ─── ROOMS ────────────────────────────────────────────────────────
internal fun MainActivity.setupRooms() {
    try {
        val existing = chatRoomManager.loadRooms()

        if (existing.isEmpty()) {
            currentRoom = chatRoomManager.createRoom("General")
            chatRoomManager.setActiveRoomId(currentRoom!!.id)
            return
        }

        // FIX: restore the room the user was actually in last time,
        // not just whichever room sorts first. Falls back to the most
        // recent room if the saved ID no longer exists.
        val savedId = chatRoomManager.getActiveRoomId()
        currentRoom = if (savedId.isNotBlank()) {
            existing.find { it.id == savedId } ?: existing.first()
        } else {
            existing.first()
        }

        // FIX: restore saved messages into the chat UI so the
        // conversation history is visible when the app reopens.
        // Previously the messages were saved correctly to disk but
        // never loaded back into the view on startup.
        restoreRoomMessages(currentRoom!!.id)

    } catch (e: Exception) { e.printStackTrace() }
}

// ─── RESTORE ROOM MESSAGES ────────────────────────────────────────
// Loads saved exchanges for a room and replays them into the chat UI.
// Called on startup and whenever the user switches rooms (future use).
internal fun MainActivity.restoreRoomMessages(roomId: String) {
    try {
        binding.chatContainer.removeAllViews()
        val messages = chatRoomManager.loadRoomMessages(roomId)

        for (i in 0 until messages.length()) {
            val entry      = messages.getJSONObject(i)
            val userMsg    = entry.optString("user", "")
            val gideonReply = entry.optString("gideon", "")

            // skip blank entries left by the old clear-chat bug
            if (userMsg.isBlank() && gideonReply.isBlank()) continue

            if (userMsg.isNotBlank())    addMessage(userMsg, true)
            if (gideonReply.isNotBlank()) addMessage(gideonReply, false)
        }

        // scroll to the bottom so the most recent exchange is visible
        binding.chatScroll.post {
            binding.chatScroll.fullScroll(View.FOCUS_DOWN)
        }
    } catch (e: Exception) { e.printStackTrace() }
}

internal fun MainActivity.autoNameRoom(roomId: String, firstMessage: String) {
    try {
        val name = if (firstMessage.length > 30)
            firstMessage.take(30) + "..."
        else firstMessage
        chatRoomManager.renameRoom(roomId, name)
    } catch (e: Exception) { e.printStackTrace() }
}

// ─── TYPING INDICATOR ─────────────────────────────────────────────
private var typingView:    GideonTypingView?            = null
private var typingWrapper: android.widget.LinearLayout? = null

internal fun MainActivity.showTypingIndicator() {
    try {
        if (typingView != null) return

        val wrapper = LinearLayout(this).apply {
            orientation  = LinearLayout.HORIZONTAL
            gravity      = Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(GideonTheme.Spacing.sm.dp, GideonTheme.Spacing.xs.dp + 1.dp, GideonTheme.Spacing.sm.dp, GideonTheme.Spacing.xs.dp + 1.dp) }
        }

        wrapper.addView(GideonTheme.buildAvatar(this, isDarkTheme))

        val tv = GideonTypingView(this).apply {
            layoutParams = LinearLayout.LayoutParams(80.dp, 44.dp)
        }
        tv.start()
        wrapper.addView(tv)

        typingView    = tv
        typingWrapper = wrapper

        wrapper.alpha = 0f
        wrapper.animate().alpha(1f).setDuration(200).start()

        binding.chatContainer.addView(wrapper)
        binding.chatScroll.post {
            binding.chatScroll.fullScroll(View.FOCUS_DOWN)
        }
    } catch (e: Exception) { e.printStackTrace() }
}

internal fun MainActivity.hideTypingIndicator() {
    try {
        val wrapper = typingWrapper ?: return
        typingView?.stop()
        wrapper.animate().alpha(0f).setDuration(150).withEndAction {
            try { binding.chatContainer.removeView(wrapper) } catch (e: Exception) {}
            typingView    = null
            typingWrapper = null
        }.start()
    } catch (e: Exception) { e.printStackTrace() }
}

// ─── HANDLE USER MESSAGE ──────────────────────────────────────────
internal fun MainActivity.handleUserMessage(text: String) {
    if (text.isBlank()) return
    lastSentMessage = text

    if (!NetworkManager.isConnected(this)) {
        if (!isVoiceMode) {
            addMessage(text, true)
            addMessage(
                "No internet connection. I will send your message automatically when you reconnect.",
                false, isError = true
            )
        } else {
            showResponse("No internet connection. I will retry when you reconnect.")
        }
        setStatus("Offline")
        NetworkManager.queueRetry(text) { retryMsg ->
            runOnUiThread {
                setStatus("Reconnected. Sending...")
                handleUserMessage(retryMsg)
            }
        }
        return
    }

    // Phase Five: "thinking becomes visible." intensity is a crude but
    // real signal — input length — not a fake random flourish. Short
    // question = low intensity = small energy movement. Long/complex
    // input = higher intensity = more neural nodes, and past the
    // threshold, the Core visibly separates into processing clusters.
    // This is a proxy, not true task-complexity analysis — worth
    // swapping for something smarter (e.g. word count vs. multi-step
    // detection) if a real signal becomes available later.
    val intensity = (text.length / 160f).coerceIn(0.15f, 1f)
    binding.gideonCore.thinkingIntensity = intensity

    if (!isVoiceMode) {
        addMessage(text, true)
        showTypingIndicator()
        // was missing entirely — the badge used to just sit there
        // during chat-mode thinking instead of reflecting it
        startThinkingAnimation()
    } else {
        setStatus("Thinking...")
        startThinkingAnimation()
    }

    val enriched = if (lastScreenContext.isNotBlank() &&
        (text.contains("screen") || text.contains("what") ||
         text.contains("this")   || text.contains("here") ||
         text.contains("open")   || text.contains("see"))
    ) {
        "$text\n\n[Context: $lastScreenContext]"
    } else {
        text
    }

    viewModel.sendMessage(enriched)

    currentRoom?.let { room ->
        try {
            val isFirst = chatRoomManager.loadRoomMessages(room.id).length() == 0
            if (isFirst && room.name == "General") {
                autoNameRoom(room.id, text)
            }
        } catch (e: Exception) { e.printStackTrace() }
    }
}
