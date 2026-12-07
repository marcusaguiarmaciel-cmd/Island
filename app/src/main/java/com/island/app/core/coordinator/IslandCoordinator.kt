package com.island.app.core.coordinator

import android.app.PendingIntent
import android.content.Context
import androidx.compose.runtime.Immutable
import com.island.app.core.cutout.CutoutDetector
import com.island.app.core.cutout.CutoutInfo
import com.island.app.core.model.IslandActivity
import com.island.app.core.model.IslandGestureAction
import com.island.app.core.model.IslandSettings
import com.island.app.core.model.IslandState
import com.island.app.core.model.OverlayEngineMode
import com.island.app.core.preferences.SettingsRepository
import com.island.app.core.util.HapticHelper
import com.island.app.core.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class IslandUiState(
    val effectiveState: IslandState = IslandState.Idle,
    val primaryActivity: IslandActivity? = null,
    val secondaryActivity: IslandActivity? = null,
    val activeActivities: List<IslandActivity> = emptyList(),
    val settings: IslandSettings = IslandSettings(),
    val cutoutInfo: CutoutInfo = CutoutInfo(),
    val engineMode: OverlayEngineMode = OverlayEngineMode.None,
    val isNotificationListenerConnected: Boolean = false,
    val isFullscreenDetected: Boolean = false,
    val isLandscapeDetected: Boolean = false
)

/**
 * Central event-driven state machine for the Dynamic Island.
 * Shared across AccessibilityService, FallbackOverlayService, NotificationListenerService,
 * MediaSessionTracker, CallTracker, and MainActivity UI.
 */
class IslandCoordinator(
    private val appContext: Context,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val hapticHelper = HapticHelper(appContext)

    private var mediaPlayPauseDelegate: (() -> Unit)? = null
    private var mediaSkipNextDelegate: (() -> Unit)? = null
    private var mediaSkipPreviousDelegate: (() -> Unit)? = null
    private var mediaSeekToDelegate: ((Long) -> Unit)? = null
    private var mediaOpenAppDelegate: (() -> Unit)? = null

    private data class InternalState(
        val activities: List<IslandActivity> = emptyList(),
        val isExpanded: Boolean = false,
        val activeIndex: Int = 0,
        val isFullscreenDetected: Boolean = false,
        val isLandscapeDetected: Boolean = false,
        val cutoutInfo: CutoutInfo = CutoutInfo(),
        val engineMode: OverlayEngineMode = OverlayEngineMode.None,
        val isNotificationListenerConnected: Boolean = false
    )

    private val internalState = MutableStateFlow(
        InternalState(cutoutInfo = CutoutDetector.detect(appContext))
    )
    private var autoCollapseJob: Job? = null

    val uiState: StateFlow<IslandUiState> = combine(
        internalState,
        settingsRepository.settingsFlow
    ) { internal, settings ->
        val sorted = internal.activities.sortedByDescending { it.priority }
        val safeIndex = if (sorted.isEmpty()) 0 else internal.activeIndex.coerceIn(0, sorted.lastIndex)
        val primary = sorted.getOrNull(safeIndex)
        val secondary = if (sorted.size > 1) {
            sorted[(safeIndex + 1) % sorted.size]
        } else {
            null
        }

        val hiddenByContext = !settings.enabled ||
            (settings.hideInFullscreen && internal.isFullscreenDetected) ||
            (settings.hideInLandscape && internal.isLandscapeDetected)

        val effectiveState = when {
            hiddenByContext -> IslandState.Hidden
            internal.isExpanded && primary != null -> IslandState.Expanded
            primary != null && secondary != null -> IslandState.Minimal
            primary != null -> IslandState.Compact
            settings.hideInIdle -> IslandState.Hidden
            else -> IslandState.Idle
        }

        IslandUiState(
            effectiveState = effectiveState,
            primaryActivity = primary,
            secondaryActivity = secondary,
            activeActivities = sorted,
            settings = settings,
            cutoutInfo = internal.cutoutInfo,
            engineMode = internal.engineMode,
            isNotificationListenerConnected = internal.isNotificationListenerConnected,
            isFullscreenDetected = internal.isFullscreenDetected,
            isLandscapeDetected = internal.isLandscapeDetected
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = IslandUiState(cutoutInfo = CutoutDetector.detect(appContext))
    )

    fun attachMediaControls(
        onPlayPause: () -> Unit,
        onSkipNext: () -> Unit,
        onSkipPrevious: () -> Unit,
        onSeekTo: (Long) -> Unit,
        onOpenApp: () -> Unit
    ) {
        mediaPlayPauseDelegate = onPlayPause
        mediaSkipNextDelegate = onSkipNext
        mediaSkipPreviousDelegate = onSkipPrevious
        mediaSeekToDelegate = onSeekTo
        mediaOpenAppDelegate = onOpenApp
    }

    fun setEngineMode(mode: OverlayEngineMode) {
        internalState.update { it.copy(engineMode = mode) }
    }

    fun setNotificationListenerConnected(connected: Boolean) {
        internalState.update { it.copy(isNotificationListenerConnected = connected) }
    }

    fun updateCutoutInfo(cutoutInfo: CutoutInfo) {
        internalState.update {
            it.copy(
                cutoutInfo = cutoutInfo,
                isLandscapeDetected = cutoutInfo.isLandscape
            )
        }
    }

    fun setFullscreenDetected(isFullscreen: Boolean) {
        internalState.update { current ->
            if (current.isFullscreenDetected == isFullscreen) current
            else current.copy(
                isFullscreenDetected = isFullscreen,
                isExpanded = if (isFullscreen) false else current.isExpanded
            )
        }
    }

    fun upsertActivity(activity: IslandActivity) {
        internalState.update { current ->
            val filtered = current.activities.filterNot { it.id == activity.id }
            val updated = filtered + activity
            val sorted = updated.sortedByDescending { it.priority }
            // Keep highest priority activity in front if a higher-priority event arrives (e.g. Call)
            val newIndex = if (sorted.firstOrNull()?.id == activity.id &&
                activity.priority >= (current.activities.maxOfOrNull { it.priority } ?: 0)
            ) {
                0
            } else {
                current.activeIndex.coerceIn(0, sorted.lastIndex.coerceAtLeast(0))
            }
            current.copy(activities = updated, activeIndex = newIndex)
        }
    }

    fun removeActivity(activityId: String) {
        internalState.update { current ->
            val remaining = current.activities.filterNot { it.id == activityId }
            current.copy(
                activities = remaining,
                isExpanded = if (remaining.isEmpty()) false else current.isExpanded,
                activeIndex = 0
            )
        }
    }

    fun clearDemoActivities() {
        cancelAutoCollapse()
        internalState.update { current ->
            val realOnly = current.activities.filterNot {
                it is IslandActivity.Demo || (it is IslandActivity.Call && it.isSimulated)
            }
            current.copy(
                activities = realOnly,
                isExpanded = false,
                activeIndex = 0
            )
        }
    }

    fun expand() {
        if (uiState.value.primaryActivity == null) return
        triggerHaptic(HapticType.Expand)
        internalState.update { it.copy(isExpanded = true) }
        scheduleAutoCollapseIfAllowed()
    }

    fun expandForIncomingCall() {
        cancelAutoCollapse()
        triggerHaptic(HapticType.Expand)
        internalState.update { it.copy(isExpanded = true, activeIndex = 0) }
    }

    fun collapse() {
        cancelAutoCollapse()
        if (internalState.value.isExpanded) {
            triggerHaptic(HapticType.Tap)
        }
        internalState.update { it.copy(isExpanded = false) }
    }

    fun cycleActivity(direction: Int = 1) {
        val count = uiState.value.activeActivities.size
        if (count <= 1) return
        triggerHaptic(HapticType.Tap)
        internalState.update { current ->
            val next = (current.activeIndex + direction).mod(count)
            current.copy(activeIndex = next)
        }
        if (internalState.value.isExpanded) {
            scheduleAutoCollapseIfAllowed()
        }
    }

    // ---- Gestures ----

    fun onTapGesture() {
        val current = uiState.value
        if (current.primaryActivity == null) {
            triggerHaptic(HapticType.Tap)
            return
        }
        executeGestureAction(current.settings.tapAction)
    }

    fun onLongPressGesture() {
        val current = uiState.value
        if (current.primaryActivity == null) {
            triggerHaptic(HapticType.Expand)
            return
        }
        executeGestureAction(current.settings.longPressAction)
    }

    fun onSwipeUpGesture() {
        val current = uiState.value
        if (current.primaryActivity == null) return
        executeGestureAction(current.settings.swipeUpAction)
    }

    fun onSwipeHorizontalGesture(direction: Int) {
        val current = uiState.value
        if (current.activeActivities.size <= 1) return
        when (current.settings.swipeHorizontalAction) {
            IslandGestureAction.CycleActivity -> cycleActivity(direction)
            else -> executeGestureAction(current.settings.swipeHorizontalAction)
        }
    }

    // ---- Media Controls ----

    fun onMediaPlayPause() {
        triggerHaptic(HapticType.Tap)
        mediaPlayPauseDelegate?.invoke()
        if (internalState.value.isExpanded) scheduleAutoCollapseIfAllowed()
    }

    fun onMediaSkipNext() {
        triggerHaptic(HapticType.Tap)
        mediaSkipNextDelegate?.invoke()
        if (internalState.value.isExpanded) scheduleAutoCollapseIfAllowed()
    }

    fun onMediaSkipPrevious() {
        triggerHaptic(HapticType.Tap)
        mediaSkipPreviousDelegate?.invoke()
        if (internalState.value.isExpanded) scheduleAutoCollapseIfAllowed()
    }

    fun onMediaSeekTo(positionMs: Long) {
        triggerHaptic(HapticType.Tap)
        mediaSeekToDelegate?.invoke(positionMs)
        if (internalState.value.isExpanded) scheduleAutoCollapseIfAllowed()
    }

    fun onMediaOpenApp() {
        triggerHaptic(HapticType.Expand)
        collapse()
        mediaOpenAppDelegate?.invoke()
    }

    // ---- Call Controls ----

    fun onCallAnswer(call: IslandActivity.Call) {
        triggerHaptic(HapticType.Expand)
        if (call.isSimulated) {
            upsertActivity(
                call.copy(
                    isIncoming = false,
                    subtitle = "Em chamada • Simulação",
                    startTimeMs = System.currentTimeMillis(),
                    priority = 90
                )
            )
            collapse()
            return
        }
        sendPendingIntentSafely(call.answerIntent)
        collapse()
    }

    fun onCallDeclineOrHangup(call: IslandActivity.Call) {
        triggerHaptic(HapticType.Dismiss)
        if (call.isSimulated) {
            removeActivity(call.id)
            return
        }
        sendPendingIntentSafely(call.declineOrHangupIntent)
        collapse()
    }

    fun onCallSecondaryAction(call: IslandActivity.Call) {
        triggerHaptic(HapticType.Tap)
        sendPendingIntentSafely(call.secondaryActionIntent)
        if (internalState.value.isExpanded) scheduleAutoCollapseIfAllowed()
    }

    fun onCallOpenApp(call: IslandActivity.Call) {
        triggerHaptic(HapticType.Expand)
        collapse()
        if (!sendPendingIntentSafely(call.contentIntent)) {
            PermissionHelper.launchPackage(appContext, call.packageName)
        }
    }

    // ---- Demo / Test Helpers ----

    fun onDemoTogglePlayPause() {
        val primary = uiState.value.primaryActivity as? IslandActivity.Demo ?: return
        triggerHaptic(HapticType.Tap)
        upsertActivity(primary.copy(isPlaying = !primary.isPlaying))
        if (internalState.value.isExpanded) {
            scheduleAutoCollapseIfAllowed()
        }
    }

    fun applyPreviewState(targetState: IslandState) {
        when (targetState) {
            IslandState.Hidden, IslandState.Idle -> clearDemoActivities()
            IslandState.Compact -> {
                cancelAutoCollapse()
                upsertActivity(createDemoMusicActivity())
                internalState.update { it.copy(isExpanded = false) }
            }
            IslandState.Minimal -> {
                cancelAutoCollapse()
                upsertActivity(createDemoMusicActivity())
                upsertActivity(createDemoTimerActivity())
                internalState.update { it.copy(isExpanded = false) }
            }
            IslandState.Expanded -> {
                if (internalState.value.activities.isEmpty()) {
                    upsertActivity(createDemoMusicActivity())
                }
                internalState.update { it.copy(isExpanded = true) }
                scheduleAutoCollapseIfAllowed()
            }
        }
    }

    fun simulateIncomingCall() {
        val simulated = IslandActivity.Call(
            id = SIMULATED_CALL_ID,
            callerName = "Ana Carolina",
            subtitle = "Chamada recebida • WhatsApp",
            isIncoming = true,
            startTimeMs = System.currentTimeMillis(),
            isSimulated = true,
            priority = 100
        )
        upsertActivity(simulated)
        expandForIncomingCall()
    }

    fun simulateOngoingCall() {
        val simulated = IslandActivity.Call(
            id = SIMULATED_CALL_ID,
            callerName = "Ana Carolina",
            subtitle = "Em chamada • Telefone",
            isIncoming = false,
            startTimeMs = System.currentTimeMillis() - 42_000L,
            isSimulated = true,
            priority = 90
        )
        upsertActivity(simulated)
        collapse()
    }

    private fun executeGestureAction(action: IslandGestureAction) {
        val current = uiState.value
        when (action) {
            IslandGestureAction.ToggleExpandCollapse -> {
                if (current.effectiveState == IslandState.Expanded) collapse() else expand()
            }
            IslandGestureAction.Expand -> expand()
            IslandGestureAction.Collapse -> {
                if (current.effectiveState == IslandState.Expanded) {
                    collapse()
                } else {
                    current.primaryActivity?.let {
                        triggerHaptic(HapticType.Dismiss)
                        removeActivity(it.id)
                    }
                }
            }
            IslandGestureAction.OpenSourceApp -> {
                triggerHaptic(HapticType.Expand)
                collapse()
                when (val primary = current.primaryActivity) {
                    is IslandActivity.Media -> mediaOpenAppDelegate?.invoke()
                    is IslandActivity.Call -> onCallOpenApp(primary)
                    else -> PermissionHelper.launchPackage(appContext, primary?.packageName)
                }
            }
            IslandGestureAction.CycleActivity -> cycleActivity(1)
            IslandGestureAction.DismissActivity -> {
                current.primaryActivity?.let {
                    triggerHaptic(HapticType.Dismiss)
                    removeActivity(it.id)
                }
            }
            IslandGestureAction.None -> Unit
        }
    }

    private fun scheduleAutoCollapseIfAllowed() {
        cancelAutoCollapse()
        val primary = uiState.value.primaryActivity
        // Never auto-collapse an incoming ringing call
        if (primary is IslandActivity.Call && primary.isIncoming) return

        val delayMs = uiState.value.settings.autoCollapseDelayMs
        if (delayMs <= 0L) return
        autoCollapseJob = scope.launch {
            delay(delayMs)
            internalState.update { it.copy(isExpanded = false) }
        }
    }

    private fun cancelAutoCollapse() {
        autoCollapseJob?.cancel()
        autoCollapseJob = null
    }

    private fun sendPendingIntentSafely(pendingIntent: PendingIntent?): Boolean {
        if (pendingIntent == null) return false
        return runCatching {
            pendingIntent.send()
            true
        }.getOrDefault(false)
    }

    private enum class HapticType { Tap, Expand, Dismiss }

    private fun triggerHaptic(type: HapticType) {
        if (!uiState.value.settings.hapticFeedbackEnabled) return
        when (type) {
            HapticType.Tap -> hapticHelper.lightTap()
            HapticType.Expand -> hapticHelper.expandConfirm()
            HapticType.Dismiss -> hapticHelper.dismissPop()
        }
    }

    private fun createDemoMusicActivity(): IslandActivity.Demo = IslandActivity.Demo(
        id = "demo_music",
        title = "Midnight City",
        subtitle = "M83 • Hurry Up, We're Dreaming",
        badgeText = "♫",
        isPlaying = true,
        progress = 0.38f,
        priority = 45,
        accentColorArgb = 0xFF38BDF8
    )

    private fun createDemoTimerActivity(): IslandActivity.Demo = IslandActivity.Demo(
        id = "demo_timer",
        title = "Timer",
        subtitle = "04:32 restantes",
        badgeText = "⏱",
        isPlaying = true,
        progress = 0.65f,
        priority = 40,
        accentColorArgb = 0xFFFF9F0A
    )

    companion object {
        private const val SIMULATED_CALL_ID = "simulated_call"
    }
}
