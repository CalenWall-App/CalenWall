package com.rishu.therishuapp.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rishu.therishuapp.data.PreferencesRepository
import com.rishu.therishuapp.model.CalDavAccountConfig
import com.rishu.therishuapp.model.CalendarEvent
import com.rishu.therishuapp.model.CalendarSourcesConfig
import com.rishu.therishuapp.model.IcalFeedConfig
import com.rishu.therishuapp.model.KgmaSourceConfig
import com.rishu.therishuapp.model.SyncStatus
import com.rishu.therishuapp.model.WallpaperConfig
import com.rishu.therishuapp.model.WallpaperLayoutMode
import com.rishu.therishuapp.renderer.ScheduleWallpaperRenderer
import com.rishu.therishuapp.renderer.WallpaperApplier
import com.rishu.therishuapp.sync.CalendarSyncRepository
import com.rishu.therishuapp.sync.DeviceCalendarInfo
import com.rishu.therishuapp.sync.KgmaDirectory
import com.rishu.therishuapp.sync.WallpaperSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PreferencesRepository(application)
    private val syncRepo = CalendarSyncRepository(application, prefs)

    private val _wallpaperConfig = MutableStateFlow(WallpaperConfig())
    val wallpaperConfig: StateFlow<WallpaperConfig> = _wallpaperConfig.asStateFlow()
    private var persistConfigJob: Job? = null

    val calendarSources: StateFlow<CalendarSourcesConfig> = prefs.calendarSourcesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CalendarSourcesConfig())

    val events: StateFlow<List<CalendarEvent>> = prefs.eventsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localEvents: StateFlow<List<CalendarEvent>> = prefs.localEventsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val syncStatus: StateFlow<SyncStatus> = prefs.syncStatusFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SyncStatus())

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    private val _deviceCalendars = MutableStateFlow<List<DeviceCalendarInfo>>(emptyList())
    val deviceCalendars: StateFlow<List<DeviceCalendarInfo>> = _deviceCalendars.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _kgmaDirectory = MutableStateFlow<KgmaDirectory?>(null)
    val kgmaDirectory: StateFlow<KgmaDirectory?> = _kgmaDirectory.asStateFlow()

    private val _isLoadingKgma = MutableStateFlow(false)
    val isLoadingKgma: StateFlow<Boolean> = _isLoadingKgma.asStateFlow()

    @OptIn(FlowPreview::class)
    private fun startPreviewRenderer() {
        viewModelScope.launch {
            combine(wallpaperConfig, events) { cfg, evs -> cfg to evs }
                .debounce(100)
                .collect { (cfg, evs) ->
                    val bmp = withContext(Dispatchers.Default) {
                        val (realW, realH) = ScheduleWallpaperRenderer.getRealScreenSize(getApplication())
                        ScheduleWallpaperRenderer.render(
                            context = getApplication(),
                            config = cfg,
                            events = evs,
                            targetWidth = (realW / 2).coerceAtLeast(540),
                            targetHeight = (realH / 2).coerceAtLeast(960)
                        )
                    }
                    _previewBitmap.value = bmp
                }
        }
    }

    init {
        viewModelScope.launch {
            _wallpaperConfig.value = prefs.wallpaperConfigFlow.first()
        }
        startPreviewRenderer()
        refreshDeviceCalendars()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun refreshDeviceCalendars() {
        viewModelScope.launch(Dispatchers.IO) {
            _deviceCalendars.value = syncRepo.deviceSource.listDeviceCalendars()
        }
    }

    fun updateConfig(transform: (WallpaperConfig) -> WallpaperConfig) {
        val next = transform(_wallpaperConfig.value)
        _wallpaperConfig.value = next
        persistConfigJob?.cancel()
        persistConfigJob = viewModelScope.launch {
            delay(250)
            prefs.updateWallpaperConfig { next }
        }
    }

    fun resetDesignToDefault() {
        val def = WallpaperConfig()
        _wallpaperConfig.value = def
        persistConfigJob?.cancel()
        viewModelScope.launch {
            prefs.updateWallpaperConfig { def }
            _statusMessage.value = "Reset wallpaper style to default"
        }
    }

    fun syncAndApply(applyWallpaper: Boolean = true) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = syncRepo.syncAndOptionallyApply(applyWallpaper)
            _isBusy.value = false
            _statusMessage.value = result.fold(
                onSuccess = { list ->
                    if (applyWallpaper) {
                        "Synced ${list.size} events & updated wallpaper!"
                    } else {
                        "Synced ${list.size} events."
                    }
                },
                onFailure = { err -> "Sync error: ${err.message}" }
            )
        }
    }

    fun applyCurrentWallpaper() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val cfg = wallpaperConfig.value
            val evs = events.value
            val result = withContext(Dispatchers.Default) {
                val fullBmp = ScheduleWallpaperRenderer.render(getApplication(), cfg, evs)
                WallpaperApplier.applyBitmap(getApplication(), fullBmp, cfg.targetScreen)
            }
            _isBusy.value = false
            _statusMessage.value = result.fold(
                onSuccess = { "Wallpaper applied (${cfg.targetScreen.label})!" },
                onFailure = { err -> "Failed to apply: ${err.message}" }
            )
        }
    }

    fun saveWallpaperToGallery() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val cfg = wallpaperConfig.value
            val evs = events.value
            val result = withContext(Dispatchers.Default) {
                val fullBmp = ScheduleWallpaperRenderer.render(getApplication(), cfg, evs)
                WallpaperApplier.saveToGallery(getApplication(), fullBmp)
            }
            _isBusy.value = false
            _statusMessage.value = result.fold(
                onSuccess = { name -> "Saved to Pictures/CalenWall/$name" },
                onFailure = { err -> "Save failed: ${err.message}" }
            )
        }
    }

    fun setOfflineMode(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateCalendarSources { src ->
                val updated = src.copy(offlineModeOnly = enabled)
                WallpaperSyncWorker.schedule(
                    getApplication(),
                    updated.autoSyncEnabled,
                    updated.syncIntervalMinutes,
                    enabled
                )
                updated
            }
        }
    }

    fun setUseLocalInAppCalendar(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateCalendarSources { it.copy(useLocalInAppCalendar = enabled) }
        }
    }

    fun addLocalEvent(
        title: String,
        location: String,
        dayOfWeek: Int,
        startMinuteOfDay: Int,
        endMinuteOfDay: Int,
        isBreak: Boolean
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val current = prefs.getLocalEvents()
            val newEvent = CalendarEvent(
                id = "local_${UUID.randomUUID().toString().take(8)}",
                title = title.trim(),
                location = location.trim(),
                dayOfWeek = dayOfWeek.coerceIn(1, 7),
                startMinuteOfDay = startMinuteOfDay,
                endMinuteOfDay = endMinuteOfDay.coerceAtLeast(startMinuteOfDay + 15),
                isBreak = isBreak,
                sourceId = "local",
                sourceName = "Local Calendar"
            )
            prefs.saveLocalEvents(current + newEvent)
        }
    }

    fun removeLocalEvent(id: String) {
        viewModelScope.launch {
            val current = prefs.getLocalEvents()
            prefs.saveLocalEvents(current.filterNot { it.id == id })
        }
    }

    fun loadSampleIntoLocalEvents() {
        viewModelScope.launch {
            val samples = com.rishu.therishuapp.model.SampleScheduleProvider.defaultSampleEvents()
                .map { it.copy(sourceId = "local", sourceName = "Local Calendar") }
            prefs.saveLocalEvents(samples)
            prefs.updateCalendarSources { it.copy(useLocalInAppCalendar = true) }
            _statusMessage.value = "Loaded sample schedule into Local Calendar"
        }
    }

    fun setDeviceCalendarEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateCalendarSources { it.copy(useDeviceCalendar = enabled) }
            refreshDeviceCalendars()
        }
    }

    fun toggleDeviceCalendarId(id: Long) {
        viewModelScope.launch {
            prefs.updateCalendarSources { src ->
                val next = src.selectedDeviceCalendarIds.toMutableSet()
                if (!next.add(id)) next.remove(id)
                src.copy(selectedDeviceCalendarIds = next)
            }
        }
    }

    fun setGoogleAccount(email: String?, useRestApi: Boolean) {
        viewModelScope.launch {
            prefs.updateCalendarSources {
                it.copy(googleAccountEmail = email, useGoogleRestApi = useRestApi)
            }
        }
    }

    fun addIcalFeed(name: String, url: String, colorHex: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            val feed = IcalFeedConfig(
                id = "ical_${UUID.randomUUID().toString().take(8)}",
                name = name.ifBlank { "iCal Feed" },
                url = url.trim(),
                enabled = true,
                colorHex = colorHex
            )
            prefs.updateCalendarSources { it.copy(icalFeeds = it.icalFeeds + feed) }
        }
    }

    fun toggleIcalFeed(id: String) {
        viewModelScope.launch {
            prefs.updateCalendarSources { src ->
                src.copy(icalFeeds = src.icalFeeds.map {
                    if (it.id == id) it.copy(enabled = !it.enabled) else it
                })
            }
        }
    }

    fun removeIcalFeed(id: String) {
        viewModelScope.launch {
            prefs.updateCalendarSources { src ->
                src.copy(icalFeeds = src.icalFeeds.filterNot { it.id == id })
            }
        }
    }

    fun addCalDavAccount(name: String, serverUrl: String, username: String, password: String, colorHex: String) {
        if (serverUrl.isBlank()) return
        viewModelScope.launch {
            val acc = CalDavAccountConfig(
                id = "caldav_${UUID.randomUUID().toString().take(8)}",
                name = name.ifBlank { "CalDAV" },
                serverUrl = serverUrl.trim(),
                username = username.trim(),
                password = password,
                enabled = true,
                colorHex = colorHex
            )
            prefs.updateCalendarSources { it.copy(calDavAccounts = it.calDavAccounts + acc) }
        }
    }

    fun toggleCalDavAccount(id: String) {
        viewModelScope.launch {
            prefs.updateCalendarSources { src ->
                src.copy(calDavAccounts = src.calDavAccounts.map {
                    if (it.id == id) it.copy(enabled = !it.enabled) else it
                })
            }
        }
    }

    fun removeCalDavAccount(id: String) {
        viewModelScope.launch {
            prefs.updateCalendarSources { src ->
                src.copy(calDavAccounts = src.calDavAccounts.filterNot { it.id == id })
            }
        }
    }

    fun setAutoSync(enabled: Boolean, intervalMinutes: Long) {
        viewModelScope.launch {
            val offline = calendarSources.value.offlineModeOnly
            prefs.updateCalendarSources {
                it.copy(autoSyncEnabled = enabled, syncIntervalMinutes = intervalMinutes)
            }
            WallpaperSyncWorker.schedule(getApplication(), enabled, intervalMinutes, offline)
        }
    }

    fun loadKgmaDirectory() {
        if (_isLoadingKgma.value) return
        viewModelScope.launch {
            _isLoadingKgma.value = true
            runCatching { syncRepo.kgmaSource.fetchDirectory() }
                .onSuccess { dir ->
                    _kgmaDirectory.value = dir
                    val cur = calendarSources.value.kgma
                    if (cur.facultyId.isBlank() && dir.faculties.isNotEmpty()) {
                        val firstFac = dir.faculties.first()
                        val firstCourse = dir.coursesByFaculty[firstFac.id]?.firstOrNull().orEmpty()
                        val firstGroup = dir.groupsByFacultyCourse[firstFac.id]?.get(firstCourse)?.firstOrNull()
                        updateKgmaConfig {
                            it.copy(
                                facultyId = firstFac.id,
                                facultyName = firstFac.name,
                                course = firstCourse,
                                groupId = firstGroup?.id.orEmpty(),
                                groupName = firstGroup?.name.orEmpty()
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = "Failed to load KGMA streams: ${err.message}"
                }
            _isLoadingKgma.value = false
        }
    }

    fun updateKgmaConfig(transform: (KgmaSourceConfig) -> KgmaSourceConfig) {
        viewModelScope.launch {
            prefs.updateCalendarSources { src ->
                src.copy(kgma = transform(src.kgma))
            }
        }
    }

    fun setKgmaEnabled(enabled: Boolean) {
        updateKgmaConfig { it.copy(enabled = enabled) }
        if (enabled && _kgmaDirectory.value == null) {
            loadKgmaDirectory()
        }
    }

    fun selectKgmaFaculty(facultyId: String, facultyName: String) {
        val dir = _kgmaDirectory.value
        val firstCourse = dir?.coursesByFaculty?.get(facultyId)?.firstOrNull().orEmpty()
        val firstGroup = dir?.groupsByFacultyCourse?.get(facultyId)?.get(firstCourse)?.firstOrNull()
        updateKgmaConfig {
            it.copy(
                facultyId = facultyId,
                facultyName = facultyName,
                course = firstCourse,
                groupId = firstGroup?.id.orEmpty(),
                groupName = firstGroup?.name.orEmpty()
            )
        }
    }

    fun selectKgmaCourse(course: String) {
        val facId = calendarSources.value.kgma.facultyId
        val firstGroup = _kgmaDirectory.value?.groupsByFacultyCourse?.get(facId)?.get(course)?.firstOrNull()
        updateKgmaConfig {
            it.copy(
                course = course,
                groupId = firstGroup?.id.orEmpty(),
                groupName = firstGroup?.name.orEmpty()
            )
        }
    }

    fun selectKgmaGroup(groupId: String, groupName: String) {
        updateKgmaConfig { it.copy(groupId = groupId, groupName = groupName) }
    }

    fun fetchKgmaAndSwitchLayout() {
        viewModelScope.launch {
            updateConfig { it.copy(layoutMode = WallpaperLayoutMode.THREE_DAY_CARDS) }
            syncAndApply(applyWallpaper = false)
        }
    }

    fun exportKgmaToDeviceCalendar(calendarId: Long) {
        val groupId = calendarSources.value.kgma.groupId
        if (groupId.isBlank()) {
            _statusMessage.value = "Select a KGMA group first"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val kgmaEvents = syncRepo.kgmaSource.fetchSchedule(groupId)
                    syncRepo.deviceSource.exportEventsToCalendar(calendarId, kgmaEvents)
                }
            }
            _isBusy.value = false
            _statusMessage.value = result.fold(
                onSuccess = { count -> "Added $count KGMA classes to your calendar!" },
                onFailure = { err -> "Export failed: ${err.message}" }
            )
        }
    }
}
