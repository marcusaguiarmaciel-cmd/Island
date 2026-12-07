package com.island.app.ui.island.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 6-bar organic audio waveform inspired by iOS Dynamic Island, tinted with the album art's
 * Palette dominant/vibrant color. Freezes smoothly to low dots when paused to save battery.
 */
@Composable
fun AudioVisualizerBars(
    color: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 6,
    maxHeight: Dp = 16.dp,
    barWidth: Dp = 2.4.dp,
    spacing: Dp = 2.dp
) {
    val activeFactor by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "visualizer_active_factor"
    )

    val levels = if (activeFactor > 0.01f) {
        val transition = rememberInfiniteTransition(label = "island_audio_bars")
        val durations = intArrayOf(380, 520, 310, 460, 340, 580)
        val mins = floatArrayOf(0.22f, 0.30f, 0.18f, 0.28f, 0.20f, 0.25f)
        val maxs = floatArrayOf(0.85f, 1.00f, 0.78f, 0.96f, 0.90f, 0.72f)

        List(barCount) { idx ->
            val i = idx % durations.size
            val animated by transition.animateFloat(
                initialValue = mins[i],
                targetValue = maxs[i],
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = durations[i],
                        easing = FastOutSlowInEasing
                    ),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "bar_$idx"
            )
            val restLevel = 0.22f
            restLevel + (animated - restLevel) * activeFactor
        }
    } else {
        List(barCount) { 0.22f }
    }

    Row(
        modifier = modifier.height(maxHeight),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        levels.forEachIndexed { idx, level ->
            val tint = if (idx % 2 == 0) color else color.copy(alpha = 0.78f)
            val heightDp = (maxHeight.value * level).dp.coerceAtLeast(3.dp)
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(heightDp)
                    .clip(CircleShape)
                    .background(tint)
            )
        }
    }
}
