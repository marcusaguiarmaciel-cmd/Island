package com.island.app.core.model

import android.app.PendingIntent
import android.graphics.Bitmap
import androidx.compose.runtime.Immutable

/**
 * Base contract for every activity that can occupy the Island.
 */
@Immutable
sealed interface IslandActivity {
    val id: String
    val priority: Int
    val packageName: String?
    val accentColorArgb: Long
    val createdAtMs: Long

    /**
     * Live media playback activity tracked via MediaSessionManager + MediaController.Callback.
     */
    @Immutable
    data class Media(
        override val id: String,
        val sessionTokenKey: String,
        val title: String,
        val artist: String,
        val album: String = "",
        val albumArt: Bitmap? = null,
        val isPlaying: Boolean = false,
        val durationMs: Long = 0L,
        val positionMs: Long = 0L,
        val positionUpdateTimeMs: Long = 0L,
        val playbackSpeed: Float = 1f,
        val canSeek: Boolean = true,
        override val priority: Int = 60,
        override val packageName: String? = null,
        override val accentColorArgb: Long = 0xFF38BDF8,
        override val createdAtMs: Long = System.currentTimeMillis()
    ) : IslandActivity

    /**
     * Incoming or ongoing phone / VoIP call (Samsung Dialer, WhatsApp, Telegram, Meet, etc.).
     */
    @Immutable
    data class Call(
        override val id: String,
        val callerName: String,
        val subtitle: String,
        val avatar: Bitmap? = null,
        val isIncoming: Boolean,
        val startTimeMs: Long,
        val answerIntent: PendingIntent? = null,
        val declineOrHangupIntent: PendingIntent? = null,
        val secondaryActionIntent: PendingIntent? = null,
        val secondaryActionLabel: String? = null,
        val contentIntent: PendingIntent? = null,
        val isSimulated: Boolean = false,
        override val priority: Int = if (isIncoming) 100 else 90,
        override val packageName: String? = null,
        override val accentColorArgb: Long = 0xFF30D158,
        override val createdAtMs: Long = System.currentTimeMillis()
    ) : IslandActivity

    /**
     * Interactive demo activity for quick testing directly from the control screen.
     */
    @Immutable
    data class Demo(
        override val id: String,
        val title: String,
        val subtitle: String,
        val badgeText: String,
        val isPlaying: Boolean = true,
        val progress: Float = 0.42f,
        override val priority: Int = 40,
        override val packageName: String? = "com.island.app",
        override val accentColorArgb: Long = 0xFF38BDF8,
        override val createdAtMs: Long = System.currentTimeMillis()
    ) : IslandActivity
}
