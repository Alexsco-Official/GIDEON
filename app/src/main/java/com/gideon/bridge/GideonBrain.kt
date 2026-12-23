package com.gideon.bridge

object GideonBrain {

    fun handle(input: String, onReply: ((String) -> Unit)? = null) {
        val msg = input.trim()

        if (msg.isEmpty()) return

        // Instead of processing logic here, we send everything to the 
        // Python server's 'command' handler.
        // This lets the Python 'Brain' do the heavy lifting.
        
        GideonClient.sendCommand("command", msg) { reply ->
            onReply?.invoke(reply)
        }
    }
}
