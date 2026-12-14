package com.gideon.bridge

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MemoryManager(private val context: Context) {

    private val memoryFile = File(context.filesDir, "gideon_memory.json")

    // ─── SAVE ─────────────────────────────────────────────────────
    fun save(userMessage: String, gideonReply: String) {
        try {
            val history = load()

            val entry = JSONObject().apply {
                put("timestamp", getCurrentTimestamp())
                put("user", userMessage)
                put("gideon", gideonReply)
            }

            history.put(entry)

            // keep last 200 entries
            val trimmed = trimHistory(history)

            memoryFile.writeText(trimmed.toString())

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // ─── LOAD ─────────────────────────────────────────────────────
    fun load(): JSONArray {
        return try {
            if (memoryFile.exists()) {
                JSONArray(memoryFile.readText())
            } else {
                JSONArray()
            }
        } catch (e: Exception) {
            JSONArray()
        }
    }

    // ─── GET RECENT ───────────────────────────────────────────────
    fun getRecent(count: Int = 5): List<Pair<String, String>> {
        val history = load()
        val result = mutableListOf<Pair<String, String>>()

        val start = maxOf(0, history.length() - count)
        for (i in start until history.length()) {
            val entry = history.getJSONObject(i)
            result.add(
                Pair(
                    entry.getString("user"),
                    entry.getString("gideon")
                )
            )
        }

        return result
    }

    // ─── CLEAR ────────────────────────────────────────────────────
    fun clear() {
        try {
            memoryFile.writeText(JSONArray().toString())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // ─── TRIM ─────────────────────────────────────────────────────
    private fun trimHistory(history: JSONArray): JSONArray {
        if (history.length() <= 200) return history

        val trimmed = JSONArray()
        val start = history.length() - 200

        for (i in start until history.length()) {
            trimmed.put(history.get(i))
        }

        return trimmed
    }

    // ─── TIMESTAMP ────────────────────────────────────────────────
    private fun getCurrentTimestamp(): String {
        val sdf = SimpleDateFormat(
            "yyyy-MM-dd HH:mm:ss",
            Locale.getDefault()
        )
        return sdf.format(Date())
    }
}