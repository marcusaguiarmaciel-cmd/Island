package com.island.app.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.island.app.IslandApplication
import com.island.app.core.cutout.CutoutDetector
import com.island.app.core.model.OverlayEngineMode

/**
 * Primary overlay host using TYPE_ACCESSIBILITY_OVERLAY.
 * Draws reliably over the status bar and camera cutout on Android 14/15/16 (Samsung One UI),
 * and receives event-driven window changes to auto-hide during fullscreen videos and games.
 */
class IslandAccessibilityService : AccessibilityService() {

    private var overlayController: IslandOverlayController? = null

    private val app: IslandApplication
        get() = application as IslandApplication

    override fun onServiceConnected() {
        super.onServiceConnected()

        // Ensure fallback service is stopped so two islands are never drawn simultaneously
        runCatching {
            stopService(Intent(this, IslandFallbackOverlayService::class.java))
        }

        val coordinator = app.islandCoordinator
        coordinator.updateCutoutInfo(CutoutDetector.detect(this))
        coordinator.setEngineMode(OverlayEngineMode.Accessibility)

        overlayController?.destroy()
        overlayController = IslandOverlayController(
            context = this,
            coordinator = coordinator,
            windowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            onAttachFailure = {
                coordinator.setEngineMode(OverlayEngineMode.None)
            }
        ).also { it.attach() }

        evaluateFullscreenFromWindows()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val type = event?.eventType ?: return
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            type == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            evaluateFullscreenFromWindows()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayController?.refreshCutout()
        evaluateFullscreenFromWindows()
    }

    override fun onInterrupt() {
        // Required override; no speech feedback to interrupt.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardownOverlay()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardownOverlay()
        super.onDestroy()
    }

    private fun teardownOverlay() {
        overlayController?.destroy()
        overlayController = null
        val coordinator = app.islandCoordinator
        if (coordinator.uiState.value.engineMode == OverlayEngineMode.Accessibility) {
            coordinator.setEngineMode(OverlayEngineMode.None)
        }
        coordinator.setFullscreenDetected(false)
    }

    /**
     * Event-driven fullscreen detection (no polling):
     * Inspects interactive system windows to determine whether the status bar has been hidden
     * by an immersive app (YouTube, Netflix, games, etc.).
     */
    private fun evaluateFullscreenFromWindows() {
        val activeWindows = runCatching { windows }.getOrNull()
        if (activeWindows.isNullOrEmpty()) return

        val cutoutInfo = app.islandCoordinator.uiState.value.cutoutInfo
        val statusBarLimit = (cutoutInfo.statusBarHeightPx.coerceAtLeast(60)) * 2
        val bounds = Rect()

        var hasVisibleStatusBar = false
        var hasFullHeightAppWindow = false

        for (window in activeWindows) {
            window.getBoundsInScreen(bounds)
            when (window.type) {
                AccessibilityWindowInfo.TYPE_SYSTEM -> {
                    val isTopBar = bounds.top <= 4 &&
                        bounds.height() in 1..statusBarLimit &&
                        bounds.width() >= (cutoutInfo.screenWidthPx * 0.6f)
                    if (isTopBar) {
                        hasVisibleStatusBar = true
                    }
                }
                AccessibilityWindowInfo.TYPE_APPLICATION -> {
                    val coversTopToBottom = bounds.top <= 4 &&
                        bounds.height() >= (cutoutInfo.screenHeightPx * 0.92f) &&
                        bounds.width() >= (cutoutInfo.screenWidthPx * 0.92f)
                    if (coversTopToBottom) {
                        hasFullHeightAppWindow = true
                    }
                }
            }
        }

        val isFullscreen = hasFullHeightAppWindow && !hasVisibleStatusBar
        app.islandCoordinator.setFullscreenDetected(isFullscreen)
    }
}
