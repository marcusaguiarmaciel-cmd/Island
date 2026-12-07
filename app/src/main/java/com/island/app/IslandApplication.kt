package com.island.app

import android.app.Application
import com.island.app.core.coordinator.IslandCoordinator
import com.island.app.core.preferences.SettingsRepository
import com.island.app.listeners.MediaSessionTracker

class IslandApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var islandCoordinator: IslandCoordinator
        private set

    lateinit var mediaSessionTracker: MediaSessionTracker
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        islandCoordinator = IslandCoordinator(
            appContext = applicationContext,
            settingsRepository = settingsRepository
        )
        mediaSessionTracker = MediaSessionTracker(
            context = applicationContext,
            coordinator = islandCoordinator
        )
        islandCoordinator.attachMediaControls(
            onPlayPause = mediaSessionTracker::playPause,
            onSkipNext = mediaSessionTracker::skipToNext,
            onSkipPrevious = mediaSessionTracker::skipToPrevious,
            onSeekTo = mediaSessionTracker::seekTo,
            onOpenApp = mediaSessionTracker::openActiveMediaApp
        )
    }
}
