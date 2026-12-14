package com.gideon.bridge

class IntentDetector {

    // ─── INTENT TYPES ─────────────────────────────────────────────
    enum class Intent {
        OFFLINE_COMMAND,
        QUESTION,
        CONVERSATION,
        MEMORY_QUERY,
        TASK_REQUEST,
        UNKNOWN
    }

    data class DetectionResult(
        val intent: Intent,
        val confidence: Float,
        val keywords: List<String> = emptyList()
    )

    // ─── KEYWORD MAPS ─────────────────────────────────────────────
    private val offlineKeywords = listOf(
        "open", "launch", "start", "call", "search",
        "volume", "battery", "wifi", "bluetooth", "camera",
        "gallery", "settings", "time", "date", "mute",
        "brightness", "contacts", "whatsapp", "youtube",
        "instagram", "twitter", "facebook", "telegram",
        "tiktok", "spotify", "chrome", "maps", "calculator"
    )

    private val questionKeywords = listOf(
        "what", "who", "where", "when", "why", "how",
        "which", "can you", "could you", "do you know",
        "tell me", "explain", "define", "describe"
    )

    private val memoryKeywords = listOf(
        "remember", "recall", "last time", "did i",
        "have i", "we talked", "you said", "i told you",
        "what did", "do you remember", "earlier"
    )

    private val taskKeywords = listOf(
        "remind me", "schedule", "set alarm", "create",
        "add to", "make a", "write", "send", "book",
        "order", "buy", "find", "show me"
    )

    // ─── DETECT ───────────────────────────────────────────────────
    fun detect(input: String): DetectionResult {
        val lower = input.lowercase().trim()
        val words = lower.split(" ")

        // check offline first since it is fastest
        val offlineMatches = offlineKeywords.filter { lower.contains(it) }
        if (offlineMatches.isNotEmpty()) {
            return DetectionResult(
                Intent.OFFLINE_COMMAND,
                0.9f,
                offlineMatches
            )
        }

        val memoryMatches = memoryKeywords.filter { lower.contains(it) }
        if (memoryMatches.isNotEmpty()) {
            return DetectionResult(
                Intent.MEMORY_QUERY,
                0.85f,
                memoryMatches
            )
        }

        val taskMatches = taskKeywords.filter { lower.contains(it) }
        if (taskMatches.isNotEmpty()) {
            return DetectionResult(
                Intent.TASK_REQUEST,
                0.8f,
                taskMatches
            )
        }

        val questionMatches = questionKeywords.filter { lower.contains(it) }
        if (questionMatches.isNotEmpty()) {
            return DetectionResult(
                Intent.QUESTION,
                0.75f,
                questionMatches
            )
        }

        return DetectionResult(Intent.CONVERSATION, 0.5f)
    }
}