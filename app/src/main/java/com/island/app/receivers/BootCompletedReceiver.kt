package com.island.app.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.island.app.IslandApplication
import com.island.app.core.util.PermissionHelper
import com.island.app.overlay.IslandFallbackOverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Automatically restores the fallback overlay service after device reboot if the user
 * opted into fallback mode (AccessibilityService is auto-restarted by Android itself).
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? IslandApplication ?: return@launch
                val settings = app.settingsRepository.settingsFlow.first()
                val accessibilityActive = PermissionHelper.isAccessibilityServiceEnabled(context)
                if (settings.enabled &&
                    settings.fallbackEnabled &&
                    !accessibilityActive &&
                    PermissionHelper.canDrawOverlays(context)
                ) {
                    IslandFallbackOverlayService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
