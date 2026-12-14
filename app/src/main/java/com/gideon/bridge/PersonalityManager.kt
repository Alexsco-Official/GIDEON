package com.gideon.bridge

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar

class PersonalityManager(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        "gideon_personality",
        Context.MODE_PRIVATE
    )

    companion object {
        const val KEY_NAME = "user_name"
        const val KEY_NICKNAME = "user_nickname"
        const val KEY_FIRST_LAUNCH = "first_launch"
        const val KEY_LAUNCH_COUNT = "launch_count"
        const val KEY_LAST_SEEN = "last_seen"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
    }

    fun getUserName(): String {
        return prefs.getString(KEY_NAME, "") ?: ""
    }

    fun getNickname(): String {
        val nick = prefs.getString(KEY_NICKNAME, "") ?: ""
        return if (nick.isNotEmpty()) nick else getUserName()
    }

    fun isFirstLaunch(): Boolean {
        return prefs.getBoolean(KEY_FIRST_LAUNCH, true)
    }

    fun isOnboardingDone(): Boolean {
        return prefs.getBoolean(KEY_ONBOARDING_DONE, false)
    }

    fun getLaunchCount(): Int {
        return prefs.getInt(KEY_LAUNCH_COUNT, 0)
    }

    fun setUserName(name: String) {
        prefs.edit().putString(KEY_NAME, name).apply()
    }

    fun setNickname(nickname: String) {
        prefs.edit().putString(KEY_NICKNAME, nickname).apply()
    }

    fun markLaunched() {
        val count = getLaunchCount() + 1
        prefs.edit()
            .putBoolean(KEY_FIRST_LAUNCH, false)
            .putBoolean(KEY_ONBOARDING_DONE, true)
            .putInt(KEY_LAUNCH_COUNT, count)
            .putString(KEY_LAST_SEEN, getCurrentTimestamp())
            .apply()
    }

    fun enrichPrompt(input: String): String {
        val name = getNickname()
        val launchCount = getLaunchCount()
        return if (launchCount <= 1 || name.isEmpty()) {
            input
        } else {
            "$input [User's name is $name]"
        }
    }

    fun buildWelcomeMessage(): String {
        val name = getNickname()
        val displayName = if (name.isNotEmpty()) ", $name" else ""
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val launchCount = getLaunchCount()

        val greeting = when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            hour < 21 -> "Good evening"
            else -> "Hey"
        }

        return when {
            launchCount < 5 -> {
                "$greeting$displayName. Good to see you again. What do you need?"
            }
            else -> {
                "$greeting$displayName. I'm here. What's on your mind?"
            }
        }
    }

    private fun getCurrentTimestamp(): String {
        return java.text.SimpleDateFormat(
            "yyyy-MM-dd HH:mm:ss",
            java.util.Locale.getDefault()
        ).format(java.util.Date())
    }
}