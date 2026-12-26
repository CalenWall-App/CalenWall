package com.rishu.therishuapp.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rishu.therishuapp.model.CalendarEvent
import com.rishu.therishuapp.model.CalendarSourcesConfig
import com.rishu.therishuapp.model.SampleScheduleProvider
import com.rishu.therishuapp.model.SyncStatus
import com.rishu.therishuapp.model.WallpaperConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "the_rishu_app_prefs")

class PreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val WALLPAPER_CONFIG = stringPreferencesKey("wallpaper_config")
        val CALENDAR_SOURCES = stringPreferencesKey("calendar_sources")
        val CACHED_EVENTS = stringPreferencesKey("cached_events")
        val LOCAL_EVENTS = stringPreferencesKey("local_events")
        val SYNC_STATUS = stringPreferencesKey("sync_status")
    }

    val wallpaperConfigFlow: Flow<WallpaperConfig> = context.dataStore.data.map { prefs ->
        prefs[Keys.WALLPAPER_CONFIG]?.let { raw ->
            runCatching { json.decodeFromString<WallpaperConfig>(raw) }.getOrNull()
        } ?: WallpaperConfig()
    }

    val calendarSourcesFlow: Flow<CalendarSourcesConfig> = context.dataStore.data.map { prefs ->
        prefs[Keys.CALENDAR_SOURCES]?.let { raw ->
            runCatching { json.decodeFromString<CalendarSourcesConfig>(raw) }.getOrNull()
        } ?: CalendarSourcesConfig()
    }

    val eventsFlow: Flow<List<CalendarEvent>> = context.dataStore.data.map { prefs ->
        prefs[Keys.CACHED_EVENTS]?.let { raw ->
            runCatching { json.decodeFromString<List<CalendarEvent>>(raw) }.getOrNull()
        } ?: SampleScheduleProvider.defaultSampleEvents()
    }

    val localEventsFlow: Flow<List<CalendarEvent>> = context.dataStore.data.map { prefs ->
        prefs[Keys.LOCAL_EVENTS]?.let { raw ->
            runCatching { json.decodeFromString<List<CalendarEvent>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    val syncStatusFlow: Flow<SyncStatus> = context.dataStore.data.map { prefs ->
        prefs[Keys.SYNC_STATUS]?.let { raw ->
            runCatching { json.decodeFromString<SyncStatus>(raw) }.getOrNull()
        } ?: SyncStatus()
    }

    suspend fun getWallpaperConfig(): WallpaperConfig = wallpaperConfigFlow.first()
    suspend fun getCalendarSources(): CalendarSourcesConfig = calendarSourcesFlow.first()
    suspend fun getCachedEvents(): List<CalendarEvent> = eventsFlow.first()
    suspend fun getLocalEvents(): List<CalendarEvent> = localEventsFlow.first()

    suspend fun updateWallpaperConfig(transform: (WallpaperConfig) -> WallpaperConfig) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.WALLPAPER_CONFIG]?.let {
                runCatching { json.decodeFromString<WallpaperConfig>(it) }.getOrNull()
            } ?: WallpaperConfig()
            prefs[Keys.WALLPAPER_CONFIG] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateCalendarSources(transform: (CalendarSourcesConfig) -> CalendarSourcesConfig) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CALENDAR_SOURCES]?.let {
                runCatching { json.decodeFromString<CalendarSourcesConfig>(it) }.getOrNull()
            } ?: CalendarSourcesConfig()
            prefs[Keys.CALENDAR_SOURCES] = json.encodeToString(transform(current))
        }
    }

    suspend fun saveCachedEvents(events: List<CalendarEvent>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CACHED_EVENTS] = json.encodeToString(events)
        }
    }

    suspend fun saveLocalEvents(events: List<CalendarEvent>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOCAL_EVENTS] = json.encodeToString(events)
        }
    }

    suspend fun saveSyncStatus(status: SyncStatus) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SYNC_STATUS] = json.encodeToString(status)
        }
    }
}
