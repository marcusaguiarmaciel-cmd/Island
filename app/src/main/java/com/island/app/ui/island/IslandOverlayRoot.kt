package com.island.app.ui.island

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.island.app.core.coordinator.IslandUiState
import com.island.app.core.model.IslandActivity
import com.island.app.core.model.IslandState
import com.island.app.ui.island.content.CallCompactContent
import com.island.app.ui.island.content.CallExpandedContent
import com.island.app.ui.island.content.CallMinimalBubbleContent
import com.island.app.ui.island.content.DemoCompactContent
import com.island.app.ui.island.content.DemoExpandedContent
import com.island.app.ui.island.content.DemoMinimalBubbleContent
import com.island.app.ui.island.content.MediaCompactContent
import com.island.app.ui.island.content.MediaExpandedContent
import com.island.app.ui.island.content.MediaMinimalBubbleContent
import kotlin.math.abs

@Immutable
data class IslandOverlayCallbacks(
    val onTap: () -> Unit,
    val onLongPress: () -> Unit,
    val onSwipeUp: () -> Unit,
    val onSwipeHorizontal: (direction: Int) -> Unit,
    val onDemoTogglePlayPause: () -> Unit,
    val onMediaPlayPause: () -> Unit,
    val onMediaSkipPrevious: () -> Unit,
    val onMediaSkipNext: () -> Unit,
    val onMediaSeekTo: (Long) -> Unit,
    val onMediaOpenApp: () -> Unit,
    val onCallAnswer: (IslandActivity.Call) -> Unit,
    val onCallDeclineOrHangup: (IslandActivity.Call) -> Unit,
    val onCallSecondaryAction: (IslandActivity.Call) -> Unit,
    val onCallOpenApp: (IslandActivity.Call) -> Unit,
    val onSpringSettled: (IslandState) -> Unit
)

/**
 * Root Compose tree rendered inside the WindowManager overlay.
 * Smoothly morphs width, height, corner radius, and detached minimal bubble using iOS-tuned springs.
 */
@Composable
fun IslandOverlayRoot(
    uiState: IslandUiState,
    callbacks: IslandOverlayCallbacks,
    modifier: Modifier = Modifier
) {
    val state = uiState.effectiveState
    val settings = uiState.settings
    val targetDims = remember(state, settings) {
        computeTargetDimensionsDp(state, settings)
    }

    var previousArea by remember { mutableFloatStateOf(targetDims.totalWidthDp * targetDims.heightDp) }
    val targetArea = targetDims.totalWidthDp * targetDims.heightDp
    val isExpanding = targetArea >= previousArea
    SideEffect {
        previousArea = targetArea
    }

    val latestState by rememberUpdatedState(state)
    val latestCallbacks by rememberUpdatedState(callbacks)

    val dpSpec = remember(settings.effectiveDampingRatio, settings.effectiveStiffness, isExpanding) {
        IslandSpringSpecs.dpMorphSpec(settings, isExpanding)
    }
    val floatSpec = remember(settings.effectiveDampingRatio, settings.effectiveStiffness, isExpanding) {
        IslandSpringSpecs.floatMorphSpec(settings, isExpanding)
    }

    val animatedMainWidth by animateDpAsState(
        targetValue = targetDims.mainWidthDp.dp,
        animationSpec = dpSpec,
        finishedListener = { latestCallbacks.onSpringSettled(latestState) },
        label = "island_main_width"
    )
    val animatedHeight by animateDpAsState(
        targetValue = targetDims.heightDp.dp,
        animationSpec = dpSpec,
        finishedListener = { latestCallbacks.onSpringSettled(latestState) },
        label = "island_height"
    )
    val animatedCornerRadius by animateDpAsState(
        targetValue = targetDims.cornerRadiusDp.dp,
        animationSpec = dpSpec,
        label = "island_corner_radius"
    )
    val animatedBubbleSize by animateDpAsState(
        targetValue = targetDims.bubbleSizeDp.dp,
        animationSpec = dpSpec,
        label = "island_bubble_size"
    )
    val animatedBubbleGap by animateDpAsState(
        targetValue = targetDims.bubbleGapDp.dp,
        animationSpec = dpSpec,
        label = "island_bubble_gap"
    )
    val animatedElevation by animateDpAsState(
        targetValue = if (state == IslandState.Expanded) 16.dp else 2.dp,
        animationSpec = dpSpec,
        label = "island_elevation"
    )

    val compactContentAlpha by animateFloatAsState(
        targetValue = if (state == IslandState.Compact || state == IslandState.Minimal) 1f else 0f,
        animationSpec = floatSpec,
        label = "compact_alpha"
    )
    val expandedContentAlpha by animateFloatAsState(
        targetValue = if (state == IslandState.Expanded) 1f else 0f,
        animationSpec = floatSpec,
        label = "expanded_alpha"
    )
    val expandedContentScale by animateFloatAsState(
        targetValue = if (state == IslandState.Expanded) 1f else 0.86f,
        animationSpec = floatSpec,
        label = "expanded_scale"
    )
    val bubbleAlpha by animateFloatAsState(
        targetValue = if (state == IslandState.Minimal) 1f else 0f,
        animationSpec = floatSpec,
        label = "bubble_alpha"
    )

    var isPressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = floatSpec,
        label = "press_scale"
    )

    val gestureModifier = Modifier
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    isPressed = true
                    try {
                        tryAwaitRelease()
                    } finally {
                        isPressed = false
                    }
                },
                onTap = { latestCallbacks.onTap() },
                onLongPress = { latestCallbacks.onLongPress() }
            )
        }
        .pointerInput(Unit) {
            var totalDragX = 0f
            var totalDragY = 0f
            detectDragGestures(
                onDragStart = {
                    totalDragX = 0f
                    totalDragY = 0f
                },
                onDragEnd = {
                    val threshold = 48f
                    if (abs(totalDragY) > abs(totalDragX) && totalDragY < -threshold) {
                        latestCallbacks.onSwipeUp()
                    } else if (abs(totalDragX) > threshold) {
                        val direction = if (totalDragX < 0f) 1 else -1
                        latestCallbacks.onSwipeHorizontal(direction)
                    }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    totalDragX += dragAmount.x
                    totalDragY += dragAmount.y
                }
            )
        }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Row(
            modifier = Modifier.graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            IslandPillSurface(
                width = animatedMainWidth,
                height = animatedHeight,
                cornerRadius = animatedCornerRadius,
                settings = settings,
                elevation = animatedElevation,
                modifier = gestureModifier
            ) {
                val primary = uiState.primaryActivity

                // Compact / Minimal content layer
                if (primary != null && compactContentAlpha > 0.02f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = compactContentAlpha }
                    ) {
                        when (primary) {
                            is IslandActivity.Media -> MediaCompactContent(activity = primary)
                            is IslandActivity.Call -> CallCompactContent(activity = primary)
                            is IslandActivity.Demo -> DemoCompactContent(activity = primary)
                        }
                    }
                }

                // Expanded card content layer
                if (primary != null && expandedContentAlpha > 0.02f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = expandedContentAlpha
                                scaleX = expandedContentScale
                                scaleY = expandedContentScale
                            }
                    ) {
                        when (primary) {
                            is IslandActivity.Media -> MediaExpandedContent(
                                activity = primary,
                                onPlayPause = latestCallbacks.onMediaPlayPause,
                                onSkipPrevious = latestCallbacks.onMediaSkipPrevious,
                                onSkipNext = latestCallbacks.onMediaSkipNext,
                                onSeekTo = latestCallbacks.onMediaSeekTo,
                                onOpenApp = latestCallbacks.onMediaOpenApp
                            )
                            is IslandActivity.Call -> CallExpandedContent(
                                activity = primary,
                                onAnswer = latestCallbacks.onCallAnswer,
                                onDeclineOrHangup = latestCallbacks.onCallDeclineOrHangup,
                                onSecondaryAction = latestCallbacks.onCallSecondaryAction,
                                onOpenCallApp = latestCallbacks.onCallOpenApp
                            )
                            is IslandActivity.Demo -> DemoExpandedContent(
                                activity = primary,
                                onTogglePlayPause = latestCallbacks.onDemoTogglePlayPause
                            )
                        }
                    }
                }
            }

            // Detached circular bubble in Minimal state (2 concurrent activities)
            if (animatedBubbleSize > 1.dp) {
                Spacer(modifier = Modifier.width(animatedBubbleGap.coerceAtLeast(0.dp)))
                IslandPillSurface(
                    width = animatedBubbleSize,
                    height = animatedBubbleSize,
                    cornerRadius = animatedBubbleSize / 2f,
                    settings = settings,
                    elevation = 2.dp,
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = bubbleAlpha
                            scaleX = 0.6f + 0.4f * bubbleAlpha
                            scaleY = 0.6f + 0.4f * bubbleAlpha
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { latestCallbacks.onSwipeHorizontal(1) }
                            )
                        }
                ) {
                    val secondary = uiState.secondaryActivity
                    if (secondary != null) {
                        when (secondary) {
                            is IslandActivity.Media -> MediaMinimalBubbleContent(activity = secondary)
                            is IslandActivity.Call -> CallMinimalBubbleContent(activity = secondary)
                            is IslandActivity.Demo -> DemoMinimalBubbleContent(activity = secondary)
                        }
                    }
                }
            }
        }
    }
}
