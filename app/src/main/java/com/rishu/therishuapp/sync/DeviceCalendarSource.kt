package com.rishu.therishuapp.sync

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.rishu.therishuapp.model.CalendarEvent
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class DeviceCalendarInfo(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val colorHex: String
)

class DeviceCalendarSource(private val context: Context) {

    fun hasCalendarPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasWriteCalendarPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun exportEventsToCalendar(calendarId: Long, events: List<CalendarEvent>): Int {
        if (!hasCalendarPermission() || !hasWriteCalendarPermission()) return 0
        val zone = ZoneId.systemDefault()
        val weekStart = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var inserted = 0

        for (ev in events) {
            val eventDate = ev.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: weekStart.plusDays((ev.dayOfWeek - 1).toLong())
            val startZdt = eventDate.atTime(ev.startMinuteOfDay / 60, ev.startMinuteOfDay % 60).atZone(zone)
            val endZdt = eventDate.atTime(ev.endMinuteOfDay / 60, ev.endMinuteOfDay % 60).atZone(zone)
            val startMs = startZdt.toInstant().toEpochMilli()
            val endMs = endZdt.toInstant().toEpochMilli()

            // Skip if an event with the same title and start time already exists in this calendar
            val exists = context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                arrayOf(CalendarContract.Events._ID),
                "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.DTSTART} = ? AND ${CalendarContract.Events.TITLE} = ?",
                arrayOf(calendarId.toString(), startMs.toString(), ev.title),
                null
            )?.use { it.moveToFirst() } ?: false

            if (!exists) {
                val values = android.content.ContentValues().apply {
                    put(CalendarContract.Events.CALENDAR_ID, calendarId)
                    put(CalendarContract.Events.TITLE, ev.title)
                    put(CalendarContract.Events.EVENT_LOCATION, ev.location)
                    put(CalendarContract.Events.DESCRIPTION, ev.lessonType.ifBlank { "KGMA Schedule (CalenWall)" })
                    put(CalendarContract.Events.DTSTART, startMs)
                    put(CalendarContract.Events.DTEND, endMs)
                    put(CalendarContract.Events.EVENT_TIMEZONE, zone.id)
                }
                if (context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values) != null) {
                    inserted++
                }
            }
        }
        return inserted
    }

    fun listDeviceCalendars(): List<DeviceCalendarInfo> {
        if (!hasCalendarPermission()) return emptyList()
        val result = mutableListOf<DeviceCalendarInfo>()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR
        )
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            "${CalendarContract.Calendars.VISIBLE} = 1",
            null,
            "${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val nameCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
            val accCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
            val colorCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
            while (cursor.moveToNext()) {
                val colorInt = cursor.getInt(colorCol)
                val colorHex = String.format("#%06X", 0xFFFFFF and colorInt)
                result += DeviceCalendarInfo(
                    id = cursor.getLong(idCol),
                    displayName = cursor.getString(nameCol) ?: "Calendar",
                    accountName = cursor.getString(accCol) ?: "",
                    colorHex = colorHex
                )
            }
        }
        return result
    }

    fun fetchCurrentWeekEvents(selectedCalendarIds: Set<Long>): List<CalendarEvent> {
        if (!hasCalendarPermission()) return emptyList()

        val zone = ZoneId.systemDefault()
        val weekStart = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(7)
        val startMillis = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = weekEnd.atStartOfDay(zone).toInstant().toEpochMilli()

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, startMillis)
        ContentUris.appendId(builder, endMillis)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME
        )

        val selection = if (selectedCalendarIds.isNotEmpty()) {
            val ids = selectedCalendarIds.joinToString(",")
            "${CalendarContract.Instances.CALENDAR_ID} IN ($ids)"
        } else {
            null
        }

        val events = mutableListOf<CalendarEvent>()
        context.contentResolver.query(
            builder.build(),
            projection,
            selection,
            null,
            "${CalendarContract.Instances.BEGIN} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
            val titleCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
            val locCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)
            val beginCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
            val endCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
            val allDayCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
            val colorCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DISPLAY_COLOR)
            val calNameCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)

            while (cursor.moveToNext()) {
                val allDay = cursor.getInt(allDayCol) == 1
                if (allDay) continue

                val title = cursor.getString(titleCol)?.trim().orEmpty()
                if (title.isBlank()) continue

                val beginMs = cursor.getLong(beginCol)
                val endMs = cursor.getLong(endCol)
                val startZdt = Instant.ofEpochMilli(beginMs).atZone(zone)
                val endZdt = Instant.ofEpochMilli(endMs).atZone(zone)

                val startMin = startZdt.hour * 60 + startZdt.minute
                var endMin = endZdt.hour * 60 + endZdt.minute
                if (endZdt.toLocalDate() != startZdt.toLocalDate() || endMin <= startMin) {
                    endMin = (startMin + 60).coerceAtMost(23 * 60 + 59)
                }

                val colorInt = cursor.getInt(colorCol)
                val colorHex = String.format("#%06X", 0xFFFFFF and colorInt)
                val calName = cursor.getString(calNameCol) ?: "Device Calendar"

                events += CalendarEvent(
                    id = "device_${cursor.getLong(idCol)}_$beginMs",
                    title = title,
                    location = cursor.getString(locCol)?.trim().orEmpty(),
                    dayOfWeek = startZdt.dayOfWeek.value,
                    startMinuteOfDay = startMin,
                    endMinuteOfDay = endMin,
                    isBreak = IcsParser.isBreakTitle(title),
                    colorHex = colorHex,
                    sourceId = "device",
                    sourceName = calName
                )
            }
        }
        return events
    }
}
