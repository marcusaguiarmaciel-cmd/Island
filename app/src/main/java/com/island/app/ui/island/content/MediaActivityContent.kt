package com.island.app.ui.island.content

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.app.core.model.IslandActivity
import com.island.app.ui.island.components.AudioVisualizerBars
import kotlinx.coroutines.delay

@Composable
fun MediaCompactContent(
    activity: IslandActivity.Media,
    modifier: Modifier = Modifier
) {
    val accent = Color(activity.accentColorArgb)

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AlbumArtThumbnail(
            activity = activity,
            size = 22.dp,
            cornerRadius = 6.dp
        )

        // Open center gap over the Galaxy S26 punch-hole camera
        Spacer(modifier = Modifier.weight(1f))

        AudioVisualizerBars(
            color = accent,
            isPlaying = activity.isPlaying,
            barCount = 5,
            maxHeight = 14.dp,
            barWidth = 2.2.dp,
            spacing = 1.8.dp
        )
    }
}

@Composable
fun MediaMinimalBubbleContent(
    activity: IslandActivity.Media,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        AlbumArtThumbnail(
            activity = activity,
            size = 24.dp,
            cornerRadius = 12.dp
        )
    }
}

@Composable
fun MediaExpandedContent(
    activity: IslandActivity.Media,
    onPlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(activity.accentColorArgb)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(activity.positionMs) }
    var livePositionMs by remember(
        activity.sessionTokenKey,
        activity.positionMs,
        activity.positionUpdateTimeMs,
        activity.isPlaying
    ) {
        mutableLongStateOf(computeCurrentPositionMs(activity))
    }

    // Smooth UI clock ONLY while Expanded card is visible and media is playing (zero idle polling)
    LaunchedEffect(
        activity.sessionTokenKey,
        activity.positionMs,
        activity.positionUpdateTimeMs,
        activity.isPlaying,
        activity.durationMs
    ) {
        livePositionMs = computeCurrentPositionMs(activity)
        while (activity.isPlaying && activity.durationMs > 0L) {
            delay(500L)
            if (!isScrubbing) {
                livePositionMs = computeCurrentPositionMs(activity)
            }
        }
    }

    val displayedPosMs = if (isScrubbing) scrubPositionMs else livePositionMs
    val safeDuration = activity.durationMs.coerceAtLeast(1L)
    val sliderFraction = (displayedPosMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top row: album art + title/artist + live waveform
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenApp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArtThumbnail(
                activity = activity,
                size = 54.dp,
                cornerRadius = 13.dp
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activity.title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = activity.artist,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            AudioVisualizerBars(
                color = accent,
                isPlaying = activity.isPlaying,
                barCount = 6,
                maxHeight = 18.dp,
                barWidth = 2.5.dp,
                spacing = 2.dp
            )
        }

        // Middle: interactive progress & timestamps
        if (activity.durationMs > 0L) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatMediaTime(displayedPosMs),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Slider(
                        value = sliderFraction,
                        onValueChange = { fraction ->
                            if (activity.canSeek) {
                                isScrubbing = true
                                scrubPositionMs = (fraction * activity.durationMs).toLong()
                            }
                        },
                        onValueChangeFinished = {
                            if (activity.canSeek && isScrubbing) {
                                livePositionMs = scrubPositionMs
                                onSeekTo(scrubPositionMs)
                                isScrubbing = false
                            }
                        },
                        enabled = activity.canSeek,
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.20f),
                            disabledThumbColor = Color.Transparent,
                            disabledActiveTrackColor = accent,
                            disabledInactiveTrackColor = Color.White.copy(alpha = 0.18f)
                        )
                    )

                    val remainingMs = (activity.durationMs - displayedPosMs).coerceAtLeast(0L)
                    Text(
                        text = "-${formatMediaTime(remainingMs)}",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Bottom: iOS-style playback controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onSkipPrevious),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Anterior",
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(30.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (activity.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (activity.isPlaying) "Pausar" else "Reproduzir",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onSkipNext),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Próxima",
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
private fun AlbumArtThumbnail(
    activity: IslandActivity.Media,
    size: Dp,
    cornerRadius: Dp
) {
    val accent = Color(activity.accentColorArgb)
    val bitmap = activity.albumArt
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }

    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = activity.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(
                    Brush.linearGradient(
                        listOf(accent, accent.copy(alpha = 0.45f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.56f)
            )
        }
    }
}

private fun computeCurrentPositionMs(activity: IslandActivity.Media): Long {
    val base = activity.positionMs.coerceAtLeast(0L)
    if (!activity.isPlaying) {
        return if (activity.durationMs > 0L) base.coerceAtMost(activity.durationMs) else base
    }
    val elapsed = (SystemClock.elapsedRealtime() - activity.positionUpdateTimeMs).coerceAtLeast(0L)
    val estimated = base + (elapsed * activity.playbackSpeed).toLong()
    return if (activity.durationMs > 0L) estimated.coerceIn(0L, activity.durationMs) else estimated
}

private fun formatMediaTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%d:%02d", minutes, seconds)
    }
}
