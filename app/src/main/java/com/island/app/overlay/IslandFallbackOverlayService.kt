package com.island.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.island.app.IslandApplication
import com.island.app.R
import com.island.app.core.cutout.CutoutDetector
import com.island.app.core.model.OverlayEngineMode
import com.island.app.core.util.PermissionHelper
import com.island.app.ui.main.MainActivity

/**
 * Fallback overlay host using SYSTEM_ALERT_WINDOW (TYPE_APPLICATION_OVERLAY) inside a
 * specialUse Foreground Service when AccessibilityService is not enabled.
 */
class IslandFallbackOverlayService : Service() {

    private var overlayController: IslandOverlayController? = null

    private val app: IslandApplication
        get() = application as IslandApplication

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        // If AccessibilityService is already running, let it remain the sole overlay host
        if (PermissionHelper.isAccessibilityServiceEnabled(this) &&
            app.islandCoordinator.uiState.value.engineMode == OverlayEngineMode.Accessibility
        ) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!PermissionHelper.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsSpecialUseForeground()
        attachFallbackOverlay()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayController?.refreshCutout()
    }

    override fun onDestroy() {
        overlayController?.destroy()
        overlayController = null
        val coordinator = app.islandCoordinator
        if (coordinator.uiState.value.engineMode == OverlayEngineMode.FallbackOverlay) {
            coordinator.setEngineMode(OverlayEngineMode.None)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun attachFallbackOverlay() {
        if (overlayController != null) return

        val coordinator = app.islandCoordinator
        coordinator.updateCutoutInfo(CutoutDetector.detect(this))
        coordinator.setEngineMode(OverlayEngineMode.FallbackOverlay)

        overlayController = IslandOverlayController(
            context = this,
            coordinator = coordinator,
            windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            onAttachFailure = {
                coordinator.setEngineMode(OverlayEngineMode.None)
                stopSelf()
            }
        ).also { it.attach() }
    }

    private fun startAsSpecialUseForeground() {
        val notification = buildSilentNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }.onFailure {
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.fallback_channel_name),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = getString(R.string.fallback_channel_description)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildSilentNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.fallback_notification_title))
            .setContentText(getString(R.string.fallback_notification_text))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "island_fallback_overlay"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.island.app.action.STOP_FALLBACK"

        fun start(context: Context) {
            val intent = Intent(context, IslandFallbackOverlayService::class.java)
            runCatching {
                context.startForegroundService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, IslandFallbackOverlayService::class.java))
            }
        }
    }
}
