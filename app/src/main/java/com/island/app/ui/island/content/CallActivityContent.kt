package com.island.app.ui.island.content

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.app.core.model.IslandActivity
import kotlinx.coroutines.delay

private val IosCallGreen = Color(0xFF30D158)
private val IosCallRed = Color(0xFFFF3B30)

@Composable
fun CallCompactContent(
    activity: IslandActivity.Call,
    modifier: Modifier = Modifier
) {
    val durationSec = rememberCallDurationSeconds(
        startTimeMs = activity.startTimeMs,
        tickEnabled = !activity.isIncoming
    )
    val pulse = rememberPulseScale(enabled = activity.isIncoming)

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (activity.isIncoming) Icons.Rounded.Call else Icons.Rounded.PhoneInTalk,
                contentDescription = null,
                tint = IosCallGreen,
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                    }
            )
            if (!activity.isIncoming) {
                Text(
                    text = formatCallDuration(durationSec),
                    color = IosCallGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        // Open center gap over the Galaxy S26 punch-hole camera
        Spacer(modifier = Modifier.weight(1f))

        if (activity.isIncoming) {
            Text(
                text = "Chamada",
                color = IosCallGreen,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        } else {
            // Subtle iOS-like green call wave dot on the right
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(IosCallGreen.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(IosCallGreen)
                )
            }
        }
    }
}

@Composable
fun CallMinimalBubbleContent(
    activity: IslandActivity.Call,
    modifier: Modifier = Modifier
) {
    val pulse = rememberPulseScale(enabled = true)
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (activity.isIncoming) Icons.Rounded.Call else Icons.Rounded.PhoneInTalk,
            contentDescription = "Chamada",
            tint = IosCallGreen,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = pulse
                    scaleY = pulse
                }
        )
    }
}

@Composable
fun CallExpandedContent(
    activity: IslandActivity.Call,
    onAnswer: (IslandActivity.Call) -> Unit,
    onDeclineOrHangup: (IslandActivity.Call) -> Unit,
    onSecondaryAction: (IslandActivity.Call) -> Unit,
    onOpenCallApp: (IslandActivity.Call) -> Unit,
    modifier: Modifier = Modifier
) {
    val durationSec = rememberCallDurationSeconds(
        startTimeMs = activity.startTimeMs,
        tickEnabled = !activity.isIncoming
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top: Caller avatar + name + status/duration
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenCallApp(activity) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            CallerAvatar(activity = activity, size = 54.dp)

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (activity.isIncoming) {
                        activity.subtitle
                    } else {
                        "${formatCallDuration(durationSec)} • ${activity.subtitle}"
                    },
                    color = IosCallGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = activity.callerName,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Bottom: Call action buttons (iOS circular pills)
        if (activity.isIncoming) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallPillActionButton(
                    label = "Recusar",
                    icon = Icons.Rounded.CallEnd,
                    containerColor = IosCallRed,
                    onClick = { onDeclineOrHangup(activity) },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                CallPillActionButton(
                    label = "Atender",
                    icon = Icons.Rounded.Call,
                    containerColor = IosCallGreen,
                    onClick = { onAnswer(activity) },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activity.secondaryActionIntent != null) {
                    CallPillActionButton(
                        label = activity.secondaryActionLabel ?: "Áudio",
                        icon = Icons.Rounded.VolumeUp,
                        containerColor = Color.White.copy(alpha = 0.16f),
                        onClick = { onSecondaryAction(activity) },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    CallPillActionButton(
                        label = "Abrir",
                        icon = Icons.Rounded.OpenInNew,
                        containerColor = Color.White.copy(alpha = 0.16f),
                        onClick = { onOpenCallApp(activity) },
                        modifier = Modifier.weight(1f)
                    )
                }

                CallPillActionButton(
                    label = "Desligar",
                    icon = Icons.Rounded.CallEnd,
                    containerColor = IosCallRed,
                    onClick = { onDeclineOrHangup(activity) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CallPillActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CallerAvatar(
    activity: IslandActivity.Call,
    size: Dp
) {
    val bitmap = activity.avatar
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }

    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = activity.callerName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
        )
    } else {
        val initials = remember(activity.callerName) {
            activity.callerName
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "?" }
        }
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(0xFF2C2C32)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun rememberCallDurationSeconds(startTimeMs: Long, tickEnabled: Boolean): Long {
    var elapsedSec by remember(startTimeMs) {
        mutableLongStateOf(((System.currentTimeMillis() - startTimeMs) / 1000L).coerceAtLeast(0L))
    }
    LaunchedEffect(startTimeMs, tickEnabled) {
        if (!tickEnabled) return@LaunchedEffect
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }
    return elapsedSec
}

@Composable
private fun rememberPulseScale(enabled: Boolean): Float {
    if (!enabled) return 1f
    val transition = rememberInfiniteTransition(label = "call_pulse")
    val scale by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    return scale
}

private fun formatCallDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val minutes = (safe % 3600L) / 60L
    val seconds = safe % 60L
    return if (hours > 0L) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
