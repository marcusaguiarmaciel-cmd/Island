package com.island.app.core.model

import androidx.compose.runtime.Immutable

/**
 * Base contract for every activity that can occupy the Island.
 * Phase 2 and Phase 3 will add Media, Call, Timer, Charging, Bluetooth, Notification,
 * Navigation, Progress, ScreenRecording, and Hotspot subtypes.
 */
@Immutable
sealed interface IslandActivity {
    val id: String
    val priority: Int
    val packageName: String?
    val accentColorArgb: Long
    val createdAtMs: Long

    /**
     * Interactive demo activities used in Phase 1 to test Compact, Minimal (2 concurrent),
     * and Expanded spring animations directly on the device before real listeners are added.
     */
    @Immutable
    data class Demo(
        override val id: String,
        val title: String,
        val subtitle: String,
        val badgeText: String,
        val isPlaying: Boolean = true,
        val progress: Float = 0.42f,
        override val priority: Int = 50,
        override val packageName: String? = "com.island.app",
        override val accentColorArgb: Long = 0xFF38BDF8,
        override val createdAtMs: Long = System.currentTimeMillis()
    ) : IslandActivity
}
