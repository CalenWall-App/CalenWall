package com.rishu.therishuapp.sync

import com.rishu.therishuapp.model.CalendarEvent
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

object IcsParser {

    private val dtBasicUtc = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
    private val dtBasicLocal = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val dBasic = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun parseCurrentWeekEvents(
        icsContent: String,
        sourceId: String,
        sourceName: String,
        defaultColorHex: String?,
        weekStart: LocalDate = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<CalendarEvent> {
        val unfolded = unfoldLines(icsContent)
        val lines = unfolded.lines()
        val weekEnd = weekStart.plusDays(6)

        val events = mutableListOf<CalendarEvent>()
        var inEvent = false
        var uid = ""
        var summary = ""
        var location = ""
        var dtStartRaw = ""
        var dtStartParams = ""
        var dtEndRaw = ""
        var dtEndParams = ""
        var rrule = ""

        fun reset() {
            uid = ""
            summary = ""
            location = ""
            dtStartRaw = ""
            dtStartParams = ""
            dtEndRaw = ""
            dtEndParams = ""
            rrule = ""
        }

        for (line in lines) {
            when {
                line == "BEGIN:VEVENT" -> {
                    inEvent = true
                    reset()
                }
                line == "END:VEVENT" -> {
                    if (inEvent && summary.isNotBlank() && dtStartRaw.isNotBlank()) {
                        val startZdt = parseIcsDateTime(dtStartRaw, dtStartParams, zoneId)
                        val endZdt = if (dtEndRaw.isNotBlank()) {
                            parseIcsDateTime(dtEndRaw, dtEndParams, zoneId)
                        } else {
                            startZdt?.plusHours(1)
                        }

                        if (startZdt != null && endZdt != null) {
                            val durationMinutes = java.time.Duration.between(startZdt, endZdt)
                                .toMinutes().coerceIn(15L, 16 * 60L).toInt()

                            val occurrenceDates = expandOccurrences(
                                startDate = startZdt.toLocalDate(),
                                rrule = rrule,
                                weekStart = weekStart,
                                weekEnd = weekEnd
                            )

                            for (occDate in occurrenceDates) {
                                val startMin = startZdt.hour * 60 + startZdt.minute
                                val endMin = (startMin + durationMinutes).coerceAtMost(23 * 60 + 59)
                                val cleanTitle = unescapeIcsText(summary)
                                val cleanLoc = unescapeIcsText(location)
                                val isBreak = isBreakTitle(cleanTitle)
                                events += CalendarEvent(
                                    id = "${sourceId}_${uid.ifBlank { cleanTitle }}_${occDate}",
                                    title = cleanTitle,
                                    location = cleanLoc,
                                    dayOfWeek = occDate.dayOfWeek.value,
                                    startMinuteOfDay = startMin,
                                    endMinuteOfDay = endMin,
                                    isBreak = isBreak,
                                    colorHex = defaultColorHex,
                                    sourceId = sourceId,
                                    sourceName = sourceName
                                )
                            }
                        }
                    }
                    inEvent = false
                }
                inEvent -> {
                    val colonIdx = line.indexOf(':')
                    if (colonIdx > 0) {
                        val propPart = line.substring(0, colonIdx)
                        val valuePart = line.substring(colonIdx + 1)
                        val semiIdx = propPart.indexOf(';')
                        val propName = if (semiIdx > 0) propPart.substring(0, semiIdx).uppercase() else propPart.uppercase()
                        val params = if (semiIdx > 0) propPart.substring(semiIdx + 1) else ""

                        when (propName) {
                            "UID" -> uid = valuePart.trim()
                            "SUMMARY" -> summary = valuePart.trim()
                            "LOCATION" -> location = valuePart.trim()
                            "DTSTART" -> {
                                dtStartRaw = valuePart.trim()
                                dtStartParams = params
                            }
                            "DTEND" -> {
                                dtEndRaw = valuePart.trim()
                                dtEndParams = params
                            }
                            "RRULE" -> rrule = valuePart.trim()
                        }
                    }
                }
            }
        }
        return events
    }

    private fun unfoldLines(raw: String): String {
        return raw.replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("\n[ \t]"), "")
    }

    private fun unescapeIcsText(text: String): String {
        return text.replace("\\n", " ")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")
            .trim()
    }

    private fun parseIcsDateTime(raw: String, params: String, defaultZone: ZoneId): ZonedDateTime? {
        return runCatching {
            when {
                raw.endsWith("Z") -> {
                    val ldt = LocalDateTime.parse(raw, dtBasicUtc)
                    ldt.atZone(ZoneId.of("UTC")).withZoneSameInstant(defaultZone)
                }
                raw.contains("T") -> {
                    val ldt = LocalDateTime.parse(raw, dtBasicLocal)
                    val tzid = params.split(";")
                        .firstOrNull { it.startsWith("TZID=", ignoreCase = true) }
                        ?.substringAfter("=")
                    val zone = tzid?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: defaultZone
                    ldt.atZone(zone).withZoneSameInstant(defaultZone)
                }
                else -> {
                    val ld = LocalDate.parse(raw, dBasic)
                    ZonedDateTime.of(ld, LocalTime.of(9, 0), defaultZone)
                }
            }
        }.getOrNull()
    }

    private fun expandOccurrences(
        startDate: LocalDate,
        rrule: String,
        weekStart: LocalDate,
        weekEnd: LocalDate
    ): List<LocalDate> {
        if (rrule.isBlank()) {
            return if (!startDate.isBefore(weekStart) && !startDate.isAfter(weekEnd)) {
                listOf(startDate)
            } else {
                emptyList()
            }
        }

        val parts = rrule.split(";").mapNotNull {
            val idx = it.indexOf('=')
            if (idx > 0) it.substring(0, idx).uppercase() to it.substring(idx + 1).uppercase() else null
        }.toMap()

        val freq = parts["FREQ"] ?: return emptyList()
        val untilDate = parts["UNTIL"]?.let { raw ->
            runCatching {
                when {
                    raw.endsWith("Z") -> LocalDateTime.parse(raw, dtBasicUtc)
                        .atZone(ZoneId.of("UTC")).withZoneSameInstant(ZoneId.systemDefault()).toLocalDate()
                    raw.contains("T") -> LocalDateTime.parse(raw, dtBasicLocal).toLocalDate()
                    else -> LocalDate.parse(raw, dBasic)
                }
            }.getOrNull()
        }

        val results = mutableListOf<LocalDate>()
        var cursor = weekStart
        while (!cursor.isAfter(weekEnd)) {
            val afterStart = !cursor.isBefore(startDate)
            val beforeUntil = untilDate == null || !cursor.isAfter(untilDate)
            if (afterStart && beforeUntil) {
                when (freq) {
                    "DAILY" -> results += cursor
                    "WEEKLY" -> {
                        val byDay = parts["BYDAY"]?.split(",")?.mapNotNull { icsDayToIso(it) }
                        if (byDay != null) {
                            if (cursor.dayOfWeek.value in byDay) results += cursor
                        } else if (cursor.dayOfWeek == startDate.dayOfWeek) {
                            results += cursor
                        }
                    }
                    "MONTHLY" -> {
                        if (cursor.dayOfMonth == startDate.dayOfMonth) results += cursor
                    }
                    "YEARLY" -> {
                        if (cursor.month == startDate.month && cursor.dayOfMonth == startDate.dayOfMonth) {
                            results += cursor
                        }
                    }
                }
            }
            cursor = cursor.plusDays(1)
        }
        return results
    }

    private fun icsDayToIso(code: String): Int? = when (code.takeLast(2)) {
        "MO" -> 1
        "TU" -> 2
        "WE" -> 3
        "TH" -> 4
        "FR" -> 5
        "SA" -> 6
        "SU" -> 7
        else -> null
    }

    fun isBreakTitle(title: String): Boolean {
        val lower = title.lowercase()
        return lower.contains("lunch") || lower.contains("break") || lower.contains("recess")
    }
}
