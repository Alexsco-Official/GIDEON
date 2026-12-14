package com.gideon.bridge

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class GideonNotificationService : NotificationListenerService() {

    companion object {
        var instance: GideonNotificationService? = null
        var onNotification: ((NotificationController.AppNotification) -> Unit)? = null
    }

    private lateinit var controller: NotificationController

    override fun onCreate() {
        super.onCreate()
        instance = this
        controller = NotificationController(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (!controller.shouldProcess(sbn)) return

        val notification = controller.parse(sbn)
        onNotification?.invoke(notification)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }
}