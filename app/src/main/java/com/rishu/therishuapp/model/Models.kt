package com.rishu.therishuapp.model

import kotlinx.serialization.Serializable

@Serializable
data class CalendarEvent(
    val id: String,
    val title: String,
    val location: String = "",
    /** 1 = Monday .. 7 = Sunday (ISO-8601) */
    val dayOfWeek: Int,
    /** Minutes since midnight, e.g. 9:00 -> 540 */
    val startMinuteOfDay: Int,
    /** Minutes since midnight, e.g. 10:30 -> 630 */
    val endMinuteOfDay: Int,
    val isBreak: Boolean = false,
    val colorHex: String? = null,
    val sourceId: String = "sample",
    val sourceName: String = "Sample",
    val dateIso: String? = null,
    val lessonType: String = ""
)

@Serializable
enum class WallpaperLayoutMode(val label: String) {
    WEEKLY_GRID("Weekly Grid"),
    THREE_DAY_CARDS("Today + 2 Days (Bars)")
}

@Serializable
enum class BackgroundType {
    SOLID,
    CUSTOM_IMAGE
}

@Serializable
enum class DaysRange(val label: String, val dayCount: Int) {
    MON_FRI("Mon – Fri", 5),
    MON_SAT("Mon – Sat", 6),
    MON_SUN("Mon – Sun", 7)
}

@Serializable
enum class WallpaperTarget(val label: String) {
    BOTH("Home & Lock"),
    HOME("Home Screen"),
    LOCK("Lock Screen")
}

@Serializable
data class WallpaperConfig(
    val title: String = "class schedule",
    val subtitle: String = "WEEKLY TIMETABLE",
    val footer: String = "CalenWall",
    val showTitle: Boolean = true,
    val showSubtitle: Boolean = true,
    val showFooter: Boolean = true,

    val backgroundType: BackgroundType = BackgroundType.SOLID,
    val backgroundColorHex: String = "#FAFAFA",
    val customImageUri: String? = null,
    val backgroundDimAlpha: Float = 0.25f,

    val daysRange: DaysRange = DaysRange.MON_FRI,
    val layoutMode: WallpaperLayoutMode = WallpaperLayoutMode.WEEKLY_GRID,
    val startHour: Int = 8,
    val endHour: Int = 17,
    val autoFitHours: Boolean = true,

    val showGridLines: Boolean = true,
    val gridLineColorHex: String = "#E0E0E0",
    val headerColorHex: String = "#4E6851",
    val timeLabelColorHex: String = "#4A5568",
    val dayHeaderColorHex: String = "#64748B",

    val boxColorHex: String = "#517A53",
    val breakBoxColorHex: String = "#E5E7EB",
    val boxTextColorHex: String = "#FFFFFF",
    val breakTextColorHex: String = "#4B5563",
    val boxAlpha: Float = 0.96f,
    val boxCornerRadiusDp: Float = 12f,
    val boxFontSizeScale: Float = 1.0f,
    val headerFontSizeScale: Float = 1.0f,
    val showLocation: Boolean = true,
    val showTimeInBox: Boolean = false,
    val useEventColors: Boolean = false,

    val topPaddingRatio: Float = 0.16f,
    val bottomPaddingRatio: Float = 0.09f,
    val contentScaleRatio: Float = 0.92f,
    val targetScreen: WallpaperTarget = WallpaperTarget.BOTH
)

@Serializable
data class IcalFeedConfig(
    val id: String,
    val name: String,
    val url: String,
    val enabled: Boolean = true,
    val colorHex: String = "#517A53"
)

@Serializable
data class CalDavAccountConfig(
    val id: String,
    val name: String,
    val serverUrl: String,
    val username: String,
    val password: String,
    val enabled: Boolean = true,
    val colorHex: String = "#3B6E8C"
)

@Serializable
data class KgmaSourceConfig(
    val enabled: Boolean = false,
    val facultyId: String = "",
    val facultyName: String = "",
    val course: String = "",
    val groupId: String = "",
    val groupName: String = ""
)

@Serializable
data class CalendarSourcesConfig(
    val offlineModeOnly: Boolean = false,
    val useLocalInAppCalendar: Boolean = false,
    val useDeviceCalendar: Boolean = false,
    val selectedDeviceCalendarIds: Set<Long> = emptySet(),
    val googleAccountEmail: String? = null,
    val googleCalendarId: String = "primary",
    val useGoogleRestApi: Boolean = false,
    val icalFeeds: List<IcalFeedConfig> = emptyList(),
    val calDavAccounts: List<CalDavAccountConfig> = emptyList(),
    val kgma: KgmaSourceConfig = KgmaSourceConfig(),
    val autoSyncEnabled: Boolean = false,
    val syncIntervalMinutes: Long = 60L
)

@Serializable
data class SyncStatus(
    val lastSyncEpochMillis: Long = 0L,
    val lastError: String? = null,
    val syncedEventCount: Int = 0
)

object SampleScheduleProvider {
    fun defaultSampleEvents(): List<CalendarEvent> = listOf(
        CalendarEvent("s1", "NSTP 1", "", 1, 13 * 60, 16 * 60),
        CalendarEvent("s2", "LUNCH BREAK", "", 1, 11 * 60 + 45, 12 * 60 + 45, isBreak = true),

        CalendarEvent("s3", "UNDERSTANDING THE SELF (GE2)", "N10", 2, 9 * 60, 10 * 60 + 30),
        CalendarEvent("s4", "MATH IN THE MODERN WORLD (GE4)", "N4", 2, 10 * 60 + 45, 13 * 60),
        CalendarEvent("s5", "LUNCH BREAK", "", 2, 13 * 60 + 15, 14 * 60 + 15, isBreak = true),

        CalendarEvent("s6", "INTRO TO PUBLIC ADMIN (PA1)", "N7", 3, 9 * 60, 10 * 60 + 30),
        CalendarEvent("s7", "PURPOSIVE COMMUNICATION (GE3)", "N9", 3, 10 * 60 + 45, 11 * 60 + 45),
        CalendarEvent("s8", "LUNCH BREAK", "", 3, 12 * 60, 12 * 60 + 45, isBreak = true),
        CalendarEvent("s9", "MOVEMENT COMPETENCY (PATHF1)", "NB", 3, 13 * 60 + 15, 14 * 60 + 30),
        CalendarEvent("s10", "PARLIAMENTARY PRACTICE (SC2)", "N3", 3, 15 * 60, 16 * 60 + 30),

        CalendarEvent("s11", "UNDERSTANDING THE SELF (GE2)", "N10", 4, 9 * 60, 10 * 60 + 30),
        CalendarEvent("s12", "MATH IN THE MODERN WORLD (GE4)", "N4", 4, 10 * 60 + 45, 13 * 60),
        CalendarEvent("s13", "LUNCH BREAK", "", 4, 13 * 60 + 15, 14 * 60 + 15, isBreak = true),

        CalendarEvent("s14", "INTRO TO PUBLIC ADMIN (PA1)", "N7", 5, 9 * 60, 10 * 60 + 30),
        CalendarEvent("s15", "PURPOSIVE COMMUNICATION (GE3)", "N9", 5, 10 * 60 + 45, 11 * 60 + 45),
        CalendarEvent("s16", "LUNCH BREAK", "", 5, 12 * 60, 12 * 60 + 45, isBreak = true),
        CalendarEvent("s17", "MOVEMENT COMPETENCY (PATHF1)", "NB", 5, 13 * 60 + 15, 14 * 60 + 30),
        CalendarEvent("s18", "PARLIAMENTARY PRACTICE (SC2)", "N3", 5, 15 * 60, 16 * 60 + 30)
    )
}
