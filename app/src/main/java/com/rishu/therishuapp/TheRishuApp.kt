package com.rishu.therishuapp

import android.app.Application
import com.rishu.therishuapp.data.PreferencesRepository
import com.rishu.therishuapp.sync.WallpaperSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TheRishuApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            val prefs = PreferencesRepository(this@TheRishuApp)
            val sources = prefs.getCalendarSources()
            WallpaperSyncWorker.schedule(
                context = this@TheRishuApp,
                enabled = sources.autoSyncEnabled,
                intervalMinutes = sources.syncIntervalMinutes,
                offlineModeOnly = sources.offlineModeOnly
            )
        }
    }
}
