package com.gideon.bridge

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ConcurrentLinkedQueue

object NetworkManager {

    // Bug fix: this used to store a single pending message/callback in
    // two plain vars. The UI (MainActivityChat.kt) tells the user
    // "I will send your message automatically when you reconnect" —
    // but if a second message was queued before reconnecting, it
    // silently overwrote the first one, which then never got sent and
    // never got a callback. No error, no indication — it just vanished.
    // This is now an actual FIFO queue so every queued message survives
    // and gets retried in order.
    private data class PendingRetry(val message: String, val callback: (String) -> Unit)
    private val pendingQueue = ConcurrentLinkedQueue<PendingRetry>()

    private var wasOffline  = false
    private val mainHandler = Handler(Looper.getMainLooper())

    fun init(context: Context) {
        val cm      = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as ConnectivityManager
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {

            override fun onAvailable(network: Network) {
                mainHandler.post {
                    if (wasOffline) {
                        wasOffline = false
                        // drain the whole queue, in the order messages
                        // were sent, instead of only firing the last one
                        while (true) {
                            val pending = pendingQueue.poll() ?: break
                            pending.callback(pending.message)
                        }
                    }
                }
            }

            override fun onLost(network: Network) {
                mainHandler.post { wasOffline = true }
            }
        })
    }

    fun isConnected(context: Context): Boolean {
        val cm  = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val cap = cm.getNetworkCapabilities(net) ?: return false
        return cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun queueRetry(message: String, onRetry: (String) -> Unit) {
        pendingQueue.add(PendingRetry(message, onRetry))
        wasOffline = true
    }

    fun clearPending() {
        pendingQueue.clear()
    }
}
