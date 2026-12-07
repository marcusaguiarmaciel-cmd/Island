package com.island.app.ui.island

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.island.app.core.model.IslandSettings

/**
 * Pure OLED-black pill surface with subtle hair-line contour matching iOS Dynamic Island.
 */
@Composable
fun IslandPillSurface(
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    settings: IslandSettings,
    elevation: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius.coerceAtLeast(0.dp))
    val backgroundColor = Color(settings.backgroundColorArgb)
    val borderColor = Color(settings.borderColorArgb)
    val borderWidth = settings.borderWidthDp.dp

    Box(
        modifier = modifier
            .size(width = width.coerceAtLeast(0.dp), height = height.coerceAtLeast(0.dp))
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.65f),
                spotColor = Color.Black.copy(alpha = 0.75f),
                clip = false
            )
            .clip(shape)
            .background(backgroundColor)
            .then(
                if (borderWidth > 0.dp) {
                    Modifier.border(width = borderWidth, color = borderColor, shape = shape)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}
