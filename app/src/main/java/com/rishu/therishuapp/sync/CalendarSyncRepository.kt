package com.rishu.therishuapp.sync

import android.content.Context
import com.rishu.therishuapp.data.PreferencesRepository
import com.rishu.therishuapp.model.CalendarEvent
import com.rishu.therishuapp.model.SampleScheduleProvider
import com.rishu.therishuapp.model.SyncStatus
import com.rishu.therishuapp.renderer.ScheduleWallpaperRenderer
import com.rishu.therishuapp.renderer.WallpaperApplier
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class CalendarSyncRepository(
    private val context: Context,
    private val prefs: PreferencesRepository
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val deviceSource = DeviceCalendarSource(context)
    val kgmaSource = KgmaSource()
    private val googleApiSource = GoogleCalendarApiSource(context, httpClient)
    private val icalSource = IcalUrlSource(httpClient)
    private val calDavSource = CalDavSource(httpClient)

    suspend fun syncAndOptionallyApply(applyWallpaper: Boolean): Result<List<CalendarEvent>> {
        val sources = prefs.getCalendarSources()
        val collected = mutableListOf<CalendarEvent>()
        val errors = mutableListOf<String>()
        var anySourceEnabled = false

        if (sources.useLocalInAppCalendar) {
            anySourceEnabled = true
            collected += prefs.getLocalEvents()
        }

        if (sources.useDeviceCalendar) {
            anySourceEnabled = true
            runCatching {
                deviceSource.fetchCurrentWeekEvents(sources.selectedDeviceCalendarIds)
            }.onSuccess { collected += it }
                .onFailure { errors += "Device calendar: ${it.message}" }
        }

        if (!sources.offlineModeOnly) {
            if (sources.useGoogleRestApi && !sources.googleAccountEmail.isNullOrBlank()) {
                anySourceEnabled = true
                runCatching {
                    googleApiSource.fetchCurrentWeekEvents(
                        accountEmail = sources.googleAccountEmail,
                        calendarId = sources.googleCalendarId.ifBlank { "primary" }
                    )
                }.onSuccess { collected += it }
                    .onFailure { errors += "Google API: ${it.message}" }
            }

            for (feed in sources.icalFeeds.filter { it.enabled }) {
                anySourceEnabled = true
                runCatching {
                    icalSource.fetchEvents(feed)
                }.onSuccess { collected += it }
                    .onFailure { errors += "${feed.name}: ${it.message}" }
            }

            for (account in sources.calDavAccounts.filter { it.enabled }) {
                anySourceEnabled = true
                runCatching {
                    calDavSource.fetchEvents(account)
                }.onSuccess { collected += it }
                    .onFailure { errors += "${account.name}: ${it.message}" }
            }

            if (sources.kgma.enabled && sources.kgma.groupId.isNotBlank()) {
                anySourceEnabled = true
                runCatching {
                    kgmaSource.fetchSchedule(sources.kgma.groupId)
                }.onSuccess { collected += it }
                    .onFailure { errors += "KGMA: ${it.message}" }
            }
        }

        val finalEvents = if (!anySourceEnabled) {
            SampleScheduleProvider.defaultSampleEvents()
        } else {
            collected.distinctBy { "${it.dateIso ?: it.dayOfWeek}_${it.startMinuteOfDay}_${it.title}" }
                .sortedWith(compareBy({ it.dateIso ?: "" }, { it.dayOfWeek }, { it.startMinuteOfDay }))
        }

        prefs.saveCachedEvents(finalEvents)
        prefs.saveSyncStatus(
            SyncStatus(
                lastSyncEpochMillis = System.currentTimeMillis(),
                lastError = errors.takeIf { it.isNotEmpty() }?.joinToString("\n"),
                syncedEventCount = finalEvents.size
            )
        )

        if (applyWallpaper) {
            val config = prefs.getWallpaperConfig()
            val bitmap = ScheduleWallpaperRenderer.render(context, config, finalEvents)
            WallpaperApplier.applyBitmap(context, bitmap, config.targetScreen)
        }

        return if (errors.isNotEmpty() && collected.isEmpty() && anySourceEnabled) {
            Result.failure(IllegalStateException(errors.joinToString("\n")))
        } else {
            Result.success(finalEvents)
        }
    }
}
