package com.rishu.therishuapp

import com.rishu.therishuapp.sync.IcsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class IcsParserTest {

    @Test
    fun parsesSingleAndRecurringWeeklyEvents() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:evt-1
            SUMMARY:Math Lecture
            LOCATION:Room N4
            DTSTART:20261221T090000
            DTEND:20261221T103000
            RRULE:FREQ=WEEKLY;BYDAY=MO,WE,FR
            END:VEVENT
            BEGIN:VEVENT
            UID:evt-2
            SUMMARY:Lunch Break
            DTSTART:20261222T120000
            DTEND:20261222T130000
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val weekStart = LocalDate.of(2026, 12, 21) // Monday
        val events = IcsParser.parseCurrentWeekEvents(
            icsContent = ics,
            sourceId = "test",
            sourceName = "Test",
            defaultColorHex = "#517A53",
            weekStart = weekStart,
            zoneId = ZoneId.of("UTC")
        )

        assertEquals(4, events.size)
        val mathDays = events.filter { it.title == "Math Lecture" }.map { it.dayOfWeek }
        assertEquals(listOf(1, 3, 5), mathDays)
        assertEquals("Room N4", events.first().location)
        assertEquals(9 * 60, events.first().startMinuteOfDay)
        assertEquals(10 * 60 + 30, events.first().endMinuteOfDay)

        val lunch = events.first { it.title == "Lunch Break" }
        assertTrue(lunch.isBreak)
        assertEquals(2, lunch.dayOfWeek)
    }
}
