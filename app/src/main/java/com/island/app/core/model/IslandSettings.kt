package com.island.app.core.model

import androidx.compose.runtime.Immutable

enum class SpringPreset(
    val label: String,
    val dampingRatio: Float,
    val stiffness: Float
) {
    IOS(label = "iOS", dampingRatio = 0.72f, stiffness = 380f),
    SMOOTH(label = "Suave", dampingRatio = 0.84f, stiffness = 260f),
    SNAPPY(label = "Rápido", dampingRatio = 0.76f, stiffness = 560f),
    CUSTOM(label = "Personalizado", dampingRatio = 0.72f, stiffness = 380f)
}

@Immutable
data class IslandSettings(
    val enabled: Boolean = true,
    val fallbackEnabled: Boolean = false,

    // Dimensions in dp (calibrated for Samsung Galaxy S26 centered punch-hole camera)
    val idleWidthDp: Float = 104f,
    val idleHeightDp: Float = 32f,
    val compactWidthDp: Float = 216f,
    val compactHeightDp: Float = 36f,
    val minimalMainWidthDp: Float = 164f,
    val minimalBubbleSizeDp: Float = 36f,
    val minimalGapDp: Float = 8f,
    val expandedWidthDp: Float = 356f,
    val expandedHeightDp: Float = 176f,
    val expandedCornerRadiusDp: Float = 42f,

    // Position
    val autoDetectCamera: Boolean = true,
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,

    // Behavior
    val hideInIdle: Boolean = false,
    val hideInLandscape: Boolean = true,
    val hideInFullscreen: Boolean = true,
    val autoCollapseDelayMs: Long = 5_000L,
    val hapticFeedbackEnabled: Boolean = true,

    // Appearance (expanded further in Phase 4)
    val backgroundColorArgb: Long = 0xFF000000,
    val borderColorArgb: Long = 0xFF232326,
    val borderWidthDp: Float = 0.6f,

    // Spring animation
    val springPreset: SpringPreset = SpringPreset.IOS,
    val springDampingRatio: Float = SpringPreset.IOS.dampingRatio,
    val springStiffness: Float = SpringPreset.IOS.stiffness,

    // Gestures (remappable in Phase 4)
    val tapAction: IslandGestureAction = IslandGestureAction.ToggleExpandCollapse,
    val longPressAction: IslandGestureAction = IslandGestureAction.Expand,
    val swipeUpAction: IslandGestureAction = IslandGestureAction.Collapse,
    val swipeHorizontalAction: IslandGestureAction = IslandGestureAction.CycleActivity
) {
    val effectiveDampingRatio: Float
        get() = if (springPreset == SpringPreset.CUSTOM) springDampingRatio else springPreset.dampingRatio

    val effectiveStiffness: Float
        get() = if (springPreset == SpringPreset.CUSTOM) springStiffness else springPreset.stiffness
}
