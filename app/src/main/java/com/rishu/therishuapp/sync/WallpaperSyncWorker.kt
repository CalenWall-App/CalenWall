package com.rishu.therishuapp.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rishu.therishuapp.data.PreferencesRepository
import java.util.concurrent.TimeUnit

class WallpaperSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = PreferencesRepository(applicationContext)
        val repo = CalendarSyncRepository(applicationContext, prefs)
        val result = repo.syncAndOptionallyApply(applyWallpaper = true)
        return if (result.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        private const val WORK_NAME = "therishuapp_periodic_wallpaper_sync"

        fun schedule(
            context: Context,
            enabled: Boolean,
            intervalMinutes: Long,
            offlineModeOnly: Boolean = false
        ) {
            val manager = WorkManager.getInstance(context)
            if (!enabled) {
                manager.cancelUniqueWork(WORK_NAME)
                return
            }

            val safeInterval = intervalMinutes.coerceAtLeast(15L)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    if (offlineModeOnly) NetworkType.NOT_REQUIRED else NetworkType.CONNECTED
                )
                .build()

            val request = PeriodicWorkRequestBuilder<WallpaperSyncWorker>(
                safeInterval,
                TimeUnit.MINUTES
            )
                .setInitialDelay(safeInterval, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            manager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
