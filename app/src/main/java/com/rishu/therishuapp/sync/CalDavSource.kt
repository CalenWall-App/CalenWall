package com.rishu.therishuapp.sync

import com.rishu.therishuapp.model.CalDavAccountConfig
import com.rishu.therishuapp.model.CalendarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

class CalDavSource(private val httpClient: OkHttpClient) {

    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()
    private val calDavDateFmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

    suspend fun fetchEvents(account: CalDavAccountConfig): List<CalendarEvent> = withContext(Dispatchers.IO) {
        val weekStart = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(7)
        val startStr = weekStart.atStartOfDay(ZoneOffset.UTC).format(calDavDateFmt)
        val endStr = weekEnd.atStartOfDay(ZoneOffset.UTC).format(calDavDateFmt)

        val reportXml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <C:calendar-query xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
                <D:prop>
                    <D:getetag/>
                    <C:calendar-data/>
                </D:prop>
                <C:filter>
                    <C:comp-filter name="VCALENDAR">
                        <C:comp-filter name="VEVENT">
                            <C:time-range start="$startStr" end="$endStr"/>
                        </C:comp-filter>
                    </C:comp-filter>
                </C:filter>
            </C:calendar-query>
        """.trimIndent()

        val credential = Credentials.basic(account.username.trim(), account.password)
        val request = Request.Builder()
            .url(account.serverUrl.trim())
            .method("REPORT", reportXml.toRequestBody(xmlMediaType))
            .header("Authorization", credential)
            .header("Depth", "1")
            .build()

        val responseXml = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("CalDAV '${account.name}' failed (${response.code})")
            }
            response.body?.string().orEmpty()
        }

        val calDataRegex = Regex("<(?:[a-zA-Z0-9]+:)?calendar-data[^>]*>(.*?)</(?:[a-zA-Z0-9]+:)?calendar-data>", RegexOption.DOT_MATCHES_ALL)
        val allEvents = mutableListOf<CalendarEvent>()
        for (match in calDataRegex.findAll(responseXml)) {
            val icsBlock = match.groupValues[1]
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
                .trim()
            allEvents += IcsParser.parseCurrentWeekEvents(
                icsContent = icsBlock,
                sourceId = account.id,
                sourceName = account.name,
                defaultColorHex = account.colorHex
            )
        }
        allEvents
    }
}
