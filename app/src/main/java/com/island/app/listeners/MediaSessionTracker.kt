package com.island.app.listeners

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.island.app.core.coordinator.IslandCoordinator
import com.island.app.core.model.IslandActivity
import com.island.app.core.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Event-driven tracker for all active media sessions (Spotify, YouTube Music, Apple Music, etc.)
 * using MediaSessionManager + MediaController.Callback + Palette API.
 * Zero polling: reacts solely to system session/playback/metadata callbacks.
 */
class MediaSessionTracker(
    private val context: Context,
    private val coordinator: IslandCoordinator
) {
    private val mediaSessionManager =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val trackedControllers = LinkedHashMap<String, TrackedSession>()
    private var activeControllerKey: String? = null
    private var listenerComponent: ComponentName? = null
    private var isStarted = false
    private var pausedCleanupJob: Job? = null

    private var lastArtCacheKey: String? = null
    private var lastExtractedAccentArgb: Long = DEFAULT_ACCENT_ARGB

    private data class TrackedSession(
        val key: String,
        val controller: MediaController,
        val callback: MediaController.Callback
    )

    private val activeSessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            syncControllers(controllers.orEmpty())
        }

    fun start(component: ComponentName) {
        if (isStarted) return
        listenerComponent = component
        try {
            mediaSessionManager.addOnActiveSessionsChangedListener(
                activeSessionsListener,
                component,
                mainHandler
            )
            val current = mediaSessionManager.getActiveSessions(component)
            isStarted = true
            syncControllers(current)
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification listener permission missing for MediaSessionManager", se)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start MediaSessionTracker", t)
        }
    }

    fun stop() {
        if (!isStarted) return
        runCatching {
            mediaSessionManager.removeOnActiveSessionsChangedListener(activeSessionsListener)
        }
        trackedControllers.values.forEach { tracked ->
            runCatching { tracked.controller.unregisterCallback(tracked.callback) }
        }
        trackedControllers.clear()
        activeControllerKey = null
        pausedCleanupJob?.cancel()
        pausedCleanupJob = null
        coordinator.removeActivity(MEDIA_ACTIVITY_ID)
        isStarted = false
    }

    fun destroy() {
        stop()
        scope.cancel()
    }

    fun playPause() {
        val controller = getActiveController() ?: return
        val state = controller.playbackState?.state
        runCatching {
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
        }
    }

    fun skipToNext() {
        runCatching { getActiveController()?.transportControls?.skipToNext() }
    }

    fun skipToPrevious() {
        runCatching { getActiveController()?.transportControls?.skipToPrevious() }
    }

    fun seekTo(positionMs: Long) {
        val controller = getActiveController() ?: return
        runCatching {
            controller.transportControls.seekTo(positionMs.coerceAtLeast(0L))
        }
    }

    fun openActiveMediaApp() {
        val controller = getActiveController() ?: return
        val sessionActivity = controller.sessionActivity
        if (sessionActivity != null) {
            val sent = runCatching { sessionActivity.send() }.isSuccess
            if (sent) return
        }
        PermissionHelper.launchPackage(context, controller.packageName)
    }

    private fun getActiveController(): MediaController? {
        val key = activeControllerKey ?: return null
        return trackedControllers[key]?.controller
    }

    private fun syncControllers(controllers: List<MediaController>) {
        val incomingKeys = controllers.map { controllerKey(it) }.toSet()

        // Unregister removed sessions
        val toRemove = trackedControllers.keys.filterNot { it in incomingKeys }
        for (key in toRemove) {
            trackedControllers.remove(key)?.let { tracked ->
                runCatching { tracked.controller.unregisterCallback(tracked.callback) }
            }
        }

        // Register newly discovered sessions
        for (controller in controllers) {
            val key = controllerKey(controller)
            if (key in trackedControllers) continue

            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    refreshBestSession()
                }

                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    refreshBestSession()
                }

                override fun onSessionDestroyed() {
                    trackedControllers.remove(key)
                    refreshBestSession()
                }
            }

            runCatching {
                controller.registerCallback(callback, mainHandler)
                trackedControllers[key] = TrackedSession(key, controller, callback)
            }
        }

        refreshBestSession()
    }

    private fun refreshBestSession() {
        val sessions = trackedControllers.values.toList()
        if (sessions.isEmpty()) {
            activeControllerKey = null
            pausedCleanupJob?.cancel()
            coordinator.removeActivity(MEDIA_ACTIVITY_ID)
            return
        }

        // Pick playing/buffering session first; otherwise keep paused session if metadata exists
        val playing = sessions.firstOrNull { isActivelyPlaying(it.controller.playbackState) }
        val paused = sessions.firstOrNull {
            val st = it.controller.playbackState?.state
            (st == PlaybackState.STATE_PAUSED || st == PlaybackState.STATE_CONNECTING) &&
                it.controller.metadata != null
        }

        val chosen = playing ?: paused
        if (chosen == null) {
            activeControllerKey = null
            pausedCleanupJob?.cancel()
            coordinator.removeActivity(MEDIA_ACTIVITY_ID)
            return
        }

        activeControllerKey = chosen.key
        val controller = chosen.controller
        val playback = controller.playbackState
        val metadata = controller.metadata

        val title = metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
            ?: resolveAppLabel(controller.packageName)

        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?.takeIf { it.isNotBlank() }
            ?: resolveAppLabel(controller.packageName)

        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        val durationMs = (metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L)
            .coerceAtLeast(0L)
        val isPlaying = isActivelyPlaying(playback)
        val positionMs = (playback?.position ?: 0L).coerceAtLeast(0L)
        val updateTimeMs = playback?.lastPositionUpdateTime?.takeIf { it > 0L }
            ?: SystemClock.elapsedRealtime()
        val speed = playback?.playbackSpeed?.takeIf { it > 0f } ?: 1f
        val canSeek = playback == null ||
            (playback.actions and PlaybackState.ACTION_SEEK_TO) != 0L

        val rawArt = extractAlbumArt(metadata)
        val scaledArt = rawArt?.let { downscaleBitmap(it, MAX_ART_SIZE_PX) }

        val artKey = "${controller.packageName}|$title|$artist|$album|${scaledArt?.generationId ?: 0}"
        val initialAccent = if (artKey == lastArtCacheKey) {
            lastExtractedAccentArgb
        } else {
            DEFAULT_ACCENT_ARGB
        }

        val activity = IslandActivity.Media(
            id = MEDIA_ACTIVITY_ID,
            sessionTokenKey = chosen.key,
            title = title,
            artist = artist,
            album = album,
            albumArt = scaledArt,
            isPlaying = isPlaying,
            durationMs = durationMs,
            positionMs = positionMs,
            positionUpdateTimeMs = updateTimeMs,
            playbackSpeed = speed,
            canSeek = canSeek && durationMs > 0L,
            priority = if (isPlaying) 65 else 35,
            packageName = controller.packageName,
            accentColorArgb = initialAccent
        )

        coordinator.upsertActivity(activity)

        // Auto-clear paused media after 45s so the Island returns cleanly to Idle
        pausedCleanupJob?.cancel()
        if (!isPlaying) {
            pausedCleanupJob = scope.launch {
                delay(PAUSED_AUTO_REMOVE_DELAY_MS)
                val current = getActiveController()
                if (current == null || !isActivelyPlaying(current.playbackState)) {
                    coordinator.removeActivity(MEDIA_ACTIVITY_ID)
                }
            }
        }

        // Extract dominant/vibrant color via Palette API off the main thread
        if (scaledArt != null && artKey != lastArtCacheKey) {
            lastArtCacheKey = artKey
            scope.launch {
                val extractedArgb = extractReadablePaletteColor(scaledArt)
                lastExtractedAccentArgb = extractedArgb
                // Re-publish updated accent color if this track is still active
                val currentMedia = coordinator.uiState.value.activeActivities
                    .filterIsInstance<IslandActivity.Media>()
                    .firstOrNull { it.id == MEDIA_ACTIVITY_ID }
                if (currentMedia != null &&
                    currentMedia.title == title &&
                    currentMedia.artist == artist
                ) {
                    coordinator.upsertActivity(currentMedia.copy(accentColorArgb = extractedArgb))
                }
            }
        }
    }

    private suspend fun extractReadablePaletteColor(bitmap: Bitmap): Long =
        withContext(Dispatchers.Default) {
            runCatching {
                val palette = Palette.from(bitmap).maximumColorCount(12).generate()
                val rawColor = palette.vibrantSwatch?.rgb
                    ?: palette.lightVibrantSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                    ?: palette.mutedSwatch?.rgb
                    ?: return@withContext DEFAULT_ACCENT_ARGB

                // Boost lightness if too dark so waveform bars stay vivid against pure black #000000
                val hsl = FloatArray(3)
                ColorUtils.colorToHSL(rawColor, hsl)
                if (hsl[2] < 0.52f) {
                    hsl[2] = 0.58f
                }
                if (hsl[1] < 0.35f) {
                    hsl[1] = (hsl[1] + 0.25f).coerceAtMost(0.85f)
                }
                val boosted = ColorUtils.HSLToColor(hsl)
                (0xFF000000L or (boosted.toLong() and 0x00FFFFFFL))
            }.getOrDefault(DEFAULT_ACCENT_ARGB)
        }

    private fun extractAlbumArt(metadata: MediaMetadata?): Bitmap? {
        if (metadata == null) return null
        return metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    }

    private fun downscaleBitmap(source: Bitmap, maxSizePx: Int): Bitmap {
        if (source.width <= maxSizePx && source.height <= maxSizePx) return source
        val scale = maxSizePx.toFloat() / maxOf(source.width, source.height).toFloat()
        val targetW = (source.width * scale).toInt().coerceAtLeast(1)
        val targetH = (source.height * scale).toInt().coerceAtLeast(1)
        return runCatching {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }.getOrDefault(source)
    }

    private fun isActivelyPlaying(state: PlaybackState?): Boolean {
        val code = state?.state ?: return false
        return code == PlaybackState.STATE_PLAYING || code == PlaybackState.STATE_BUFFERING
    }

    private fun controllerKey(controller: MediaController): String =
        "${controller.packageName}:${controller.sessionToken.hashCode()}"

    private fun resolveAppLabel(packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        }.getOrDefault("Mídia")
    }

    companion object {
        private const val TAG = "MediaSessionTracker"
        const val MEDIA_ACTIVITY_ID = "active_media"
        private const val MAX_ART_SIZE_PX = 192
        private const val PAUSED_AUTO_REMOVE_DELAY_MS = 45_000L
        private const val DEFAULT_ACCENT_ARGB = 0xFF38BDF8L
    }
}
