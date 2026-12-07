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
import com.island.app.ui.island.content.DemoCompactContent
import com.island.app.ui.island.content.DemoExpandedContent
import com.island.app.ui.island.content.DemoMinimalBubbleContent
import kotlin.math.abs

/**
 * Root Compose tree rendered inside the WindowManager overlay.
 * Smoothly morphs width, height, corner radius, and detached minimal bubble using iOS-tuned springs.
 */
@Composable
fun IslandOverlayRoot(
    uiState: IslandUiState,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeHorizontal: (direction: Int) -> Unit,
    onDemoTogglePlayPause: () -> Unit,
    onSpringSettled: (IslandState) -> Unit,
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
    val latestOnSettled by rememberUpdatedState(onSpringSettled)

    val dpSpec = remember(settings.effectiveDampingRatio, settings.effectiveStiffness, isExpanding) {
        IslandSpringSpecs.dpMorphSpec(settings, isExpanding)
    }
    val floatSpec = remember(settings.effectiveDampingRatio, settings.effectiveStiffness, isExpanding) {
        IslandSpringSpecs.floatMorphSpec(settings, isExpanding)
    }

    val animatedMainWidth by animateDpAsState(
        targetValue = targetDims.mainWidthDp.dp,
        animationSpec = dpSpec,
        finishedListener = { latestOnSettled(latestState) },
        label = "island_main_width"
    )
    val animatedHeight by animateDpAsState(
        targetValue = targetDims.heightDp.dp,
        animationSpec = dpSpec,
        finishedListener = { latestOnSettled(latestState) },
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

    // Subtle press scale feedback (like iOS Dynamic Island touch squish)
    var isPressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = floatSpec,
        label = "press_scale"
    )

    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val latestOnSwipeUp by rememberUpdatedState(onSwipeUp)
    val latestOnSwipeHorizontal by rememberUpdatedState(onSwipeHorizontal)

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
                onTap = { latestOnTap() },
                onLongPress = { latestOnLongPress() }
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
                        latestOnSwipeUp()
                    } else if (abs(totalDragX) > threshold) {
                        val direction = if (totalDragX < 0f) 1 else -1
                        latestOnSwipeHorizontal(direction)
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
            // Main morphing pill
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
                            .graphicsLayer {
                                alpha = compactContentAlpha
                            }
                    ) {
                        when (primary) {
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
                            is IslandActivity.Demo -> DemoExpandedContent(
                                activity = primary,
                                onTogglePlayPause = onDemoTogglePlayPause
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
                                onTap = { latestOnSwipeHorizontal(1) }
                            )
                        }
                ) {
                    val secondary = uiState.secondaryActivity
                    if (secondary != null) {
                        when (secondary) {
                            is IslandActivity.Demo -> DemoMinimalBubbleContent(activity = secondary)
                        }
                    }
                }
            }
        }
    }
}
