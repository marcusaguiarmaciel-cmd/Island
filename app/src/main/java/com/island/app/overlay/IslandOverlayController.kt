package com.island.app.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.island.app.core.coordinator.IslandCoordinator
import com.island.app.core.coordinator.IslandUiState
import com.island.app.core.cutout.CutoutDetector
import com.island.app.core.model.IslandState
import com.island.app.ui.island.IslandOverlayCallbacks
import com.island.app.ui.island.IslandOverlayRoot
import com.island.app.ui.island.computeTargetDimensionsDp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Manages the WindowManager overlay window hosting ComposeView.
 *
 * Key design choices for butter-smooth 120Hz spring animations (e.g. Samsung Galaxy S26)
 * without ever blocking touches on the rest of the screen:
 * 1. Window uses FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS.
 * 2. On expansion, the window grows immediately (with overshoot headroom) BEFORE/AS the
 *    spring animates so nothing clips and updateViewLayout is not spammed every frame.
 * 3. On collapse, the window shrinks right after the spring settles so its touchable bounds
 *    tightly hug the resting pill.
 */
class IslandOverlayController(
    private val context: Context,
    private val coordinator: IslandCoordinator,
    private val windowType: Int,
    private val onAttachFailure: (() -> Unit)? = null
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var stateCollectorJob: Job? = null
    private var shrinkJob: Job? = null
    private var isAttached = false

    private var currentWindowWidthPx = 0
    private var currentWindowHeightPx = 0

    fun attach() {
        if (isAttached) return

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            owner.attachToView(this)
            setContent {
                val uiState by coordinator.uiState.collectAsState()
                val callbacks = IslandOverlayCallbacks(
                    onTap = coordinator::onTapGesture,
                    onLongPress = coordinator::onLongPressGesture,
                    onSwipeUp = coordinator::onSwipeUpGesture,
                    onSwipeHorizontal = coordinator::onSwipeHorizontalGesture,
                    onDemoTogglePlayPause = coordinator::onDemoTogglePlayPause,
                    onMediaPlayPause = coordinator::onMediaPlayPause,
                    onMediaSkipPrevious = coordinator::onMediaSkipPrevious,
                    onMediaSkipNext = coordinator::onMediaSkipNext,
                    onMediaSeekTo = coordinator::onMediaSeekTo,
                    onMediaOpenApp = coordinator::onMediaOpenApp,
                    onCallAnswer = coordinator::onCallAnswer,
                    onCallDeclineOrHangup = coordinator::onCallDeclineOrHangup,
                    onCallSecondaryAction = coordinator::onCallSecondaryAction,
                    onCallOpenApp = coordinator::onCallOpenApp,
                    onSpringSettled = { settledState ->
                        shrinkWindowToFitSettledState(settledState)
                    }
                )
                IslandOverlayRoot(
                    uiState = uiState,
                    callbacks = callbacks
                )
            }
        }

        val initialUi = coordinator.uiState.value
        val params = createBaseLayoutParams(initialUi)

        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                val refreshed = CutoutDetector.detect(context, v.rootWindowInsets)
                coordinator.updateCutoutInfo(refreshed)
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        })

        try {
            owner.performCreate()
            windowManager.addView(view, params)
            owner.performResume()
            composeView = view
            lifecycleOwner = owner
            layoutParams = params
            isAttached = true
            startObservingState()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to attach Island overlay window (type=$windowType)", t)
            owner.performDestroy()
            onAttachFailure?.invoke()
        }
    }

    fun detach() {
        stateCollectorJob?.cancel()
        stateCollectorJob = null
        shrinkJob?.cancel()
        shrinkJob = null

        val view = composeView
        val owner = lifecycleOwner
        if (isAttached && view != null) {
            runCatching { windowManager.removeViewImmediate(view) }
                .onFailure { runCatching { windowManager.removeView(view) } }
        }
        owner?.performDestroy()
        composeView = null
        lifecycleOwner = null
        layoutParams = null
        isAttached = false
    }

    fun destroy() {
        detach()
        scope.cancel()
    }

    fun refreshCutout() {
        val refreshed = CutoutDetector.detect(context, composeView?.rootWindowInsets)
        coordinator.updateCutoutInfo(refreshed)
    }

    private fun startObservingState() {
        stateCollectorJob?.cancel()
        stateCollectorJob = scope.launch {
            coordinator.uiState.collect { uiState ->
                applyWindowGeometry(uiState, allowImmediateShrink = false)
            }
        }
    }

    private fun createBaseLayoutParams(uiState: IslandUiState): WindowManager.LayoutParams {
        val density = uiState.cutoutInfo.density
        val dims = computeTargetDimensionsDp(uiState.effectiveState, uiState.settings)
        val widthPx = dpToPx(dims.totalWidthDp + SETTLED_PADDING_H_DP, density)
        val heightPx = dpToPx(dims.heightDp + SETTLED_PADDING_V_DP, density)

        val anchorTopYPx = uiState.cutoutInfo.computeAnchorTopYPx(uiState.settings.idleHeightDp)
        val offsetXPx = dpToPx(uiState.settings.offsetXDp, density)
        val offsetYPx = dpToPx(uiState.settings.offsetYDp, density)

        currentWindowWidthPx = widthPx
        currentWindowHeightPx = heightPx

        return WindowManager.LayoutParams(
            widthPx,
            heightPx,
            windowType,
            BASE_WINDOW_FLAGS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = uiState.cutoutInfo.centerXOffsetFromScreenCenterPx + offsetXPx
            y = anchorTopYPx + offsetYPx
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            title = "IslandOverlay"
        }
    }

    private fun applyWindowGeometry(uiState: IslandUiState, allowImmediateShrink: Boolean) {
        val view = composeView ?: return
        val params = layoutParams ?: return
        if (!isAttached) return

        val density = uiState.cutoutInfo.density

        if (uiState.effectiveState == IslandState.Hidden) {
            shrinkJob?.cancel()
            if (view.visibility != View.GONE || params.width != 0 || params.height != 0) {
                params.width = 0
                params.height = 0
                params.flags = BASE_WINDOW_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                view.visibility = View.GONE
                currentWindowWidthPx = 0
                currentWindowHeightPx = 0
                safeUpdateViewLayout(view, params)
            }
            return
        }

        if (view.visibility != View.VISIBLE) {
            view.visibility = View.VISIBLE
        }
        params.flags = BASE_WINDOW_FLAGS

        val targetDims = computeTargetDimensionsDp(uiState.effectiveState, uiState.settings)
        val settledWidthPx = dpToPx(targetDims.totalWidthDp + SETTLED_PADDING_H_DP, density)
        val settledHeightPx = dpToPx(targetDims.heightDp + SETTLED_PADDING_V_DP, density)

        // Include extra spring overshoot headroom while animating larger
        val animatingWidthPx = dpToPx(targetDims.totalWidthDp + OVERSHOOT_PADDING_H_DP, density)
        val animatingHeightPx = dpToPx(targetDims.heightDp + OVERSHOOT_PADDING_V_DP, density)

        val anchorTopYPx = uiState.cutoutInfo.computeAnchorTopYPx(uiState.settings.idleHeightDp)
        val targetX = uiState.cutoutInfo.centerXOffsetFromScreenCenterPx +
            dpToPx(uiState.settings.offsetXDp, density)
        val targetY = anchorTopYPx + dpToPx(uiState.settings.offsetYDp, density)

        val isGrowing = animatingWidthPx > currentWindowWidthPx ||
            animatingHeightPx > currentWindowHeightPx

        val desiredWidthPx: Int
        val desiredHeightPx: Int
        if (allowImmediateShrink) {
            desiredWidthPx = settledWidthPx
            desiredHeightPx = settledHeightPx
        } else if (isGrowing) {
            shrinkJob?.cancel()
            desiredWidthPx = max(animatingWidthPx, currentWindowWidthPx)
            desiredHeightPx = max(animatingHeightPx, currentWindowHeightPx)
            // Schedule a fallback settle trim so overshoot margin is reclaimed after spring finishes
            scheduleSettleTrim(uiState.effectiveState)
        } else {
            // Shrinking: keep current window bounds until the Compose spring finishes,
            // then shrinkWindowToFitSettledState() trims to exact pill dimensions.
            desiredWidthPx = currentWindowWidthPx.coerceAtLeast(settledWidthPx)
            desiredHeightPx = currentWindowHeightPx.coerceAtLeast(settledHeightPx)
            scheduleSettleTrim(uiState.effectiveState)
        }

        val changed = params.width != desiredWidthPx ||
            params.height != desiredHeightPx ||
            params.x != targetX ||
            params.y != targetY

        if (changed) {
            params.width = desiredWidthPx
            params.height = desiredHeightPx
            params.x = targetX
            params.y = targetY
            currentWindowWidthPx = desiredWidthPx
            currentWindowHeightPx = desiredHeightPx
            safeUpdateViewLayout(view, params)
        }
    }

    private fun shrinkWindowToFitSettledState(settledState: IslandState) {
        val current = coordinator.uiState.value
        if (current.effectiveState != settledState) return
        shrinkJob?.cancel()
        applyWindowGeometry(current, allowImmediateShrink = true)
    }

    private fun scheduleSettleTrim(expectedState: IslandState) {
        shrinkJob?.cancel()
        shrinkJob = scope.launch {
            delay(SETTLE_FALLBACK_DELAY_MS)
            val current = coordinator.uiState.value
            if (current.effectiveState == expectedState) {
                applyWindowGeometry(current, allowImmediateShrink = true)
            }
        }
    }

    private fun safeUpdateViewLayout(view: View, params: WindowManager.LayoutParams) {
        try {
            if (view.isAttachedToWindow) {
                windowManager.updateViewLayout(view, params)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "updateViewLayout failed (permission revoked or window detached)", t)
            onAttachFailure?.invoke()
        }
    }

    private fun dpToPx(dp: Float, density: Float): Int = (dp * density).roundToInt()

    companion object {
        private const val TAG = "IslandOverlayController"

        private const val SETTLED_PADDING_H_DP = 4f
        private const val SETTLED_PADDING_V_DP = 4f
        private const val OVERSHOOT_PADDING_H_DP = 28f
        private const val OVERSHOOT_PADDING_V_DP = 24f
        private const val SETTLE_FALLBACK_DELAY_MS = 550L

        @Suppress("DEPRECATION")
        private val BASE_WINDOW_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}
