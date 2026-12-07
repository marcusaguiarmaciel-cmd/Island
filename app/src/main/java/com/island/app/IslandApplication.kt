package com.island.app

import android.app.Application
import com.island.app.core.coordinator.IslandCoordinator
import com.island.app.core.preferences.SettingsRepository

class IslandApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var islandCoordinator: IslandCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        islandCoordinator = IslandCoordinator(
            appContext = applicationContext,
            settingsRepository = settingsRepository
        )
    }
}
