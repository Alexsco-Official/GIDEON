package com.gideon.bridge

import android.content.Context
import kotlinx.coroutines.*

class ConversationController(
    private val context: Context,
    private val memoryManager: MemoryManager,
    private val personalityManager: PersonalityManager
) {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    var onReplyReceived: ((String) -> Unit)? = null
    var onThinking: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    

    // ─── SEND MESSAGE ─────────────────────────────────────────────
    fun sendMessage(input: String) {
        if (input.isBlank()) return

        scope.launch {
            withContext(Dispatchers.Main) {
                onThinking?.invoke()
            }

            try {
                val enrichedInput = personalityManager.enrichPrompt(input)

                GideonClient.sendCommand(
                    "process",
                    enrichedInput
                ) { reply ->
                    scope.launch {
                        memoryManager.save(input, reply)
                        withContext(Dispatchers.Main) {
                            onReplyReceived?.invoke(reply)
                        }
                    }
                }

            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onError?.invoke("Something went wrong. Try again.")
                }
            }
        }
    }

    // ─── SHUTDOWN ─────────────────────────────────────────────────
    fun shutdown() {
        scope.cancel()
    }
}