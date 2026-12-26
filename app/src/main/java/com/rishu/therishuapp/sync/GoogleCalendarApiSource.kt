package com.rishu.therishuapp.sync

import android.accounts.Account
import android.content.Context
import com.google.android.gms.auth.GoogleAuthUtil
import com.rishu.therishuapp.model.CalendarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

class GoogleCalendarApiSource(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    companion object {
        const val CALENDAR_SCOPE = "oauth2:https://www.googleapis.com/auth/calendar.readonly"
    }

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchCurrentWeekEvents(
        accountEmail: String,
        calendarId: String = "primary"
    ): List<CalendarEvent> = withContext(Dispatchers.IO) {
        val account = Account(accountEmail, "com.google")
        val token = GoogleAuthUtil.getToken(context, account, CALENDAR_SCOPE)

        val zone = ZoneId.systemDefault()
        val weekStart = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(7)
        val timeMin = weekStart.atStartOfDay(zone).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val timeMax = weekEnd.atStartOfDay(zone).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        val encodedCalId = URLEncoder.encode(calendarId, "UTF-8")
        val url = "https://www.googleapis.com/calendar/v3/calendars/$encodedCalId/events" +
            "?singleEvents=true&orderBy=startTime" +
            "&timeMin=${URLEncoder.encode(timeMin, "UTF-8")}" +
            "&timeMax=${URLEncoder.encode(timeMax, "UTF-8")}"

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        val bodyStr = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Google Calendar API error ${response.code}: ${response.message}")
            }
            response.body?.string().orEmpty()
        }

        val root = json.parseToJsonElement(bodyStr).jsonObject
        val items = root["items"]?.jsonArray ?: return@withContext emptyList()
        val events = mutableListOf<CalendarEvent>()

        for (itemEl in items) {
            val item = itemEl.jsonObject
            val status = item["status"]?.jsonPrimitive?.content
            if (status == "cancelled") continue

            val id = item["id"]?.jsonPrimitive?.content ?: continue
            val summary = item["summary"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (summary.isBlank()) continue
            val location = item["location"]?.jsonPrimitive?.content?.trim().orEmpty()

            val startObj = item["start"]?.jsonObject ?: continue
            val endObj = item["end"]?.jsonObject ?: continue
            val startDtStr = startObj["dateTime"]?.jsonPrimitive?.content ?: continue
            val endDtStr = endObj["dateTime"]?.jsonPrimitive?.content ?: continue

            val startZdt = OffsetDateTime.parse(startDtStr).atZoneSameInstant(zone)
            val endZdt = OffsetDateTime.parse(endDtStr).atZoneSameInstant(zone)

            val startMin = startZdt.hour * 60 + startZdt.minute
            var endMin = endZdt.hour * 60 + endZdt.minute
            if (endZdt.toLocalDate() != startZdt.toLocalDate() || endMin <= startMin) {
                endMin = (startMin + 60).coerceAtMost(23 * 60 + 59)
            }

            events += CalendarEvent(
                id = "gcal_${id}_${startZdt.toLocalDate()}",
                title = summary,
                location = location,
                dayOfWeek = startZdt.dayOfWeek.value,
                startMinuteOfDay = startMin,
                endMinuteOfDay = endMin,
                isBreak = IcsParser.isBreakTitle(summary),
                colorHex = null,
                sourceId = "google_api",
                sourceName = "Google Calendar ($accountEmail)"
            )
        }
        events
    }
}
