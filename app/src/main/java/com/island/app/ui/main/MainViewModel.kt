package com.island.app.ui.main

import android.app.Application
import android.view.WindowInsets
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.island.app.IslandApplication
import com.island.app.core.coordinator.IslandUiState
import com.island.app.core.cutout.CutoutDetector
import com.island.app.core.model.IslandState
import com.island.app.core.model.SpringPreset
import com.island.app.core.util.PermissionHelper
import com.island.app.overlay.IslandFallbackOverlayService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PermissionSnapshot(
    val accessibilityEnabled: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationsGranted: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as IslandApplication
    private val settingsRepository = app.settingsRepository
    private val coordinator = app.islandCoordinator

    val islandUiState: StateFlow<IslandUiState> = coordinator.uiState

    private val _permissions = MutableStateFlow(readPermissions())
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    fun refreshPermissions() {
        _permissions.value = readPermissions()
    }

    fun refreshCutout(rootWindowInsets: WindowInsets? = null) {
        val info = CutoutDetector.detect(app, rootWindowInsets)
        coordinator.updateCutoutInfo(info)
    }

    fun setIslandEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setEnabled(enabled)
        }
    }

    fun toggleFallbackOverlay(enable: Boolean) {
        viewModelScope.launch {
            settingsRepository.setFallbackEnabled(enable)
            if (enable && PermissionHelper.canDrawOverlays(app)) {
                IslandFallbackOverlayService.start(app)
            } else {
                IslandFallbackOverlayService.stop(app)
            }
        }
    }

    fun previewState(state: IslandState) {
        coordinator.applyPreviewState(state)
    }

    fun simulateIncomingCall() {
        coordinator.simulateIncomingCall()
    }

    fun simulateOngoingCall() {
        coordinator.simulateOngoingCall()
    }

    fun updateOffset(xDp: Float, yDp: Float) {
        viewModelScope.launch {
            settingsRepository.setOffset(xDp, yDp)
        }
    }

    fun autoDetectCamera(rootWindowInsets: WindowInsets? = null) {
        refreshCutout(rootWindowInsets)
        viewModelScope.launch {
            settingsRepository.resetAutoCameraPosition()
        }
    }

    fun updateIdleDimensions(widthDp: Float, heightDp: Float) {
        viewModelScope.launch {
            settingsRepository.setIdleDimensions(widthDp, heightDp)
        }
    }

    fun setHideInIdle(hide: Boolean) {
        viewModelScope.launch { settingsRepository.setHideInIdle(hide) }
    }

    fun setHideInLandscape(hide: Boolean) {
        viewModelScope.launch { settingsRepository.setHideInLandscape(hide) }
    }

    fun setHideInFullscreen(hide: Boolean) {
        viewModelScope.launch { settingsRepository.setHideInFullscreen(hide) }
    }

    fun setSpringPreset(preset: SpringPreset) {
        viewModelScope.launch { settingsRepository.setSpringPreset(preset) }
    }

    private fun readPermissions(): PermissionSnapshot = PermissionSnapshot(
        accessibilityEnabled = PermissionHelper.isAccessibilityServiceEnabled(app),
        notificationListenerEnabled = PermissionHelper.isNotificationListenerEnabled(app),
        overlayGranted = PermissionHelper.canDrawOverlays(app),
        notificationsGranted = PermissionHelper.hasNotificationPermission(app)
    )
}
