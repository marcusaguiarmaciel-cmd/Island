package com.island.app.ui.island

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.island.app.core.model.IslandSettings
import com.island.app.core.model.IslandState

@Immutable
data class IslandTargetDimensions(
    val mainWidthDp: Float,
    val heightDp: Float,
    val cornerRadiusDp: Float,
    val bubbleSizeDp: Float = 0f,
    val bubbleGapDp: Float = 0f
) {
    val totalWidthDp: Float
        get() = mainWidthDp + bubbleGapDp + bubbleSizeDp
}

/**
 * Computes exact morph target geometry for each IslandState based on user settings.
 */
fun computeTargetDimensionsDp(
    state: IslandState,
    settings: IslandSettings
): IslandTargetDimensions = when (state) {
    IslandState.Hidden -> IslandTargetDimensions(
        mainWidthDp = settings.idleWidthDp * 0.6f,
        heightDp = settings.idleHeightDp * 0.6f,
        cornerRadiusDp = settings.idleHeightDp / 2f
    )
    IslandState.Idle -> IslandTargetDimensions(
        mainWidthDp = settings.idleWidthDp,
        heightDp = settings.idleHeightDp,
        cornerRadiusDp = settings.idleHeightDp / 2f
    )
    IslandState.Compact -> IslandTargetDimensions(
        mainWidthDp = settings.compactWidthDp,
        heightDp = settings.compactHeightDp,
        cornerRadiusDp = settings.compactHeightDp / 2f
    )
    IslandState.Minimal -> IslandTargetDimensions(
        mainWidthDp = settings.minimalMainWidthDp,
        heightDp = settings.compactHeightDp,
        cornerRadiusDp = settings.compactHeightDp / 2f,
        bubbleSizeDp = settings.minimalBubbleSizeDp,
        bubbleGapDp = settings.minimalGapDp
    )
    IslandState.Expanded -> IslandTargetDimensions(
        mainWidthDp = settings.expandedWidthDp,
        heightDp = settings.expandedHeightDp,
        cornerRadiusDp = settings.expandedCornerRadiusDp
    )
}

object IslandSpringSpecs {

    /**
     * Spring spec for morphing width, height, and corner radius.
     * Slightly higher damping when collapsing mimics iOS Dynamic Island's crisp snap-back
     * while preserving its signature organic bounce on expansion.
     */
    fun dpMorphSpec(
        settings: IslandSettings,
        isExpanding: Boolean
    ): SpringSpec<Dp> {
        val damping = if (isExpanding) {
            settings.effectiveDampingRatio
        } else {
            (settings.effectiveDampingRatio + 0.08f).coerceAtMost(0.95f)
        }
        return spring(
            dampingRatio = damping,
            stiffness = settings.effectiveStiffness,
            visibilityThreshold = 0.25.dp
        )
    }

    fun floatMorphSpec(
        settings: IslandSettings,
        isExpanding: Boolean
    ): SpringSpec<Float> {
        val damping = if (isExpanding) {
            settings.effectiveDampingRatio
        } else {
            (settings.effectiveDampingRatio + 0.10f).coerceAtMost(0.98f)
        }
        return spring(
            dampingRatio = damping,
            stiffness = settings.effectiveStiffness * 1.15f,
            visibilityThreshold = 0.005f
        )
    }
}
