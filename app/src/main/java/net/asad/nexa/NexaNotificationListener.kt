package net.asad.nexa

import android.service.notification.NotificationListenerService

class NexaNotificationListener : NotificationListenerService() {

    companion object {
        @Volatile
        var instance: NexaNotificationListener? = null
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        instance = null
        super.onListenerDisconnected()
    }
}
