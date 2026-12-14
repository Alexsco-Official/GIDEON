package com.gideon.bridge

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class ChatRoomManager(private val context: Context) {

    private val roomsFile = File(context.filesDir, "gideon_rooms.json")
    private val activeRoomKey = "active_room_id"
    private val prefs = context.getSharedPreferences(
        "gideon_rooms_prefs",
        Context.MODE_PRIVATE
    )

    // ─── LOAD ALL ROOMS ───────────────────────────────────────────
    fun loadRooms(): MutableList<ChatRoom> {
        return try {
            if (!roomsFile.exists()) return mutableListOf()

            val array = JSONArray(roomsFile.readText())
            val rooms = mutableListOf<ChatRoom>()

            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                rooms.add(
                    ChatRoom(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        createdAt = obj.getLong("createdAt"),
                        lastMessage = obj.optString("lastMessage", ""),
                        lastUpdated = obj.optLong("lastUpdated", 0L)
                    )
                )
            }

            rooms.sortByDescending { it.lastUpdated }
            rooms

        } catch (e: Exception) {
            e.printStackTrace()
            mutableListOf()
        }
    }

    // ─── SAVE ALL ROOMS ───────────────────────────────────────────
    fun saveRooms(rooms: List<ChatRoom>) {
        try {
            val array = JSONArray()

            for (room in rooms) {
                val obj = JSONObject().apply {
                    put("id", room.id)
                    put("name", room.name)
                    put("createdAt", room.createdAt)
                    put("lastMessage", room.lastMessage)
                    put("lastUpdated", room.lastUpdated)
                }
                array.put(obj)
            }

            roomsFile.writeText(array.toString())

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // ─── CREATE NEW ROOM ──────────────────────────────────────────
    fun createRoom(name: String = "New Chat"): ChatRoom {
        val room = ChatRoom(
            id = UUID.randomUUID().toString(),
            name = name,
            createdAt = System.currentTimeMillis(),
            lastUpdated = System.currentTimeMillis()
        )

        val rooms = loadRooms()
        rooms.add(0, room)
        saveRooms(rooms)

        return room
    }

    // ─── DELETE ROOM ──────────────────────────────────────────────
    fun deleteRoom(roomId: String) {
        val rooms = loadRooms()
        rooms.removeAll { it.id == roomId }
        saveRooms(rooms)

        // delete room message history
        val historyFile = File(context.filesDir, "room_${roomId}.json")
        if (historyFile.exists()) historyFile.delete()
    }

    // ─── CLEAR ALL HISTORY ────────────────────────────────────────
    // Bug fix: this didn't exist before. Both ChatHistoryActivity's
    // "Clear" button and SettingsActivity's "Clear Memory" button only
    // cleared MemoryManager (the AI's context memory) and/or emptied
    // the on-screen view — the actual room_<id>.json message files on
    // disk were never touched, so history silently reappeared the next
    // time the screen was opened. This deletes every room's history
    // file and the room list itself, then leaves a single fresh
    // default room in place so the app isn't left with zero rooms.
    fun clearAllHistory() {
        val rooms = loadRooms()
        rooms.forEach { room ->
            val historyFile = File(context.filesDir, "room_${room.id}.json")
            if (historyFile.exists()) historyFile.delete()
        }
        saveRooms(emptyList())
        getOrCreateDefaultRoom()
    }

    // ─── RENAME ROOM ──────────────────────────────────────────────
    fun renameRoom(roomId: String, newName: String) {
        val rooms = loadRooms()
        rooms.find { it.id == roomId }?.name = newName
        saveRooms(rooms)
    }

    // ─── UPDATE LAST MESSAGE ──────────────────────────────────────
    fun updateLastMessage(roomId: String, message: String) {
        val rooms = loadRooms()
        rooms.find { it.id == roomId }?.apply {
            lastMessage = message.take(60)
            lastUpdated = System.currentTimeMillis()
        }
        saveRooms(rooms)
    }

    // ─── GET OR CREATE DEFAULT ROOM ───────────────────────────────
    fun getOrCreateDefaultRoom(): ChatRoom {
        val rooms = loadRooms()
        return if (rooms.isEmpty()) {
            createRoom("General")
        } else {
            rooms.first()
        }
    }

    // ─── ACTIVE ROOM ──────────────────────────────────────────────
    fun getActiveRoomId(): String {
        return prefs.getString(activeRoomKey, "") ?: ""
    }

    fun setActiveRoomId(roomId: String) {
        prefs.edit().putString(activeRoomKey, roomId).apply()
    }

    // ─── LOAD ROOM MESSAGES ───────────────────────────────────────
    fun loadRoomMessages(roomId: String): JSONArray {
        return try {
            val file = File(context.filesDir, "room_${roomId}.json")
            if (file.exists()) JSONArray(file.readText())
            else JSONArray()
        } catch (e: Exception) {
            JSONArray()
        }
    }

    // ─── SAVE ROOM MESSAGE ────────────────────────────────────────
    fun saveRoomMessage(
        roomId: String,
        userMessage: String,
        gideonReply: String
    ) {
        try {
            val messages = loadRoomMessages(roomId)

            val entry = JSONObject().apply {
                put("timestamp", System.currentTimeMillis())
                put("user", userMessage)
                put("gideon", gideonReply)
            }

            messages.put(entry)

            val file = File(context.filesDir, "room_${roomId}.json")
            file.writeText(messages.toString())

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}