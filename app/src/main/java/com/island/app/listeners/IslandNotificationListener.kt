package com.island.app.listeners

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.island.app.IslandApplication

/**
 * Event-driven NotificationListenerService that powers:
 * - Phase 2: MediaSessionManager tracking + incoming/ongoing calls (Dialer, WhatsApp, etc.)
 * - Phase 3: Timers, navigation (Maps/Waze), downloads/Live Updates, and general notifications.
 */
class IslandNotificationListener : NotificationListenerService() {

    private var callTracker: CallTracker? = null

    private val app: IslandApplication
        get() = application as IslandApplication

    override fun onListenerConnected() {
        super.onListenerConnected()
        val coordinator = app.islandCoordinator
        coordinator.setNotificationListenerConnected(true)

        val component = ComponentName(this, IslandNotificationListener::class.java)
        app.mediaSessionTracker.start(component)

        val tracker = callTracker ?: CallTracker(applicationContext, coordinator).also {
            callTracker = it
        }

        // Inspect notifications already present when the listener connects
        runCatching { activeNotifications }.getOrNull().orEmpty().forEach { sbn ->
            tracker.onNotificationPosted(sbn)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        callTracker?.onNotificationPosted(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        callTracker?.onNotificationRemoved(sbn)
    }

    override fun onListenerDisconnected() {
        cleanup()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        callTracker?.clearAll()
        callTracker = null
        app.mediaSessionTracker.stop()
        app.islandCoordinator.setNotificationListenerConnected(false)
    }
}
