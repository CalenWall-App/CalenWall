package com.rishu.therishuapp.sync

import com.rishu.therishuapp.model.CalendarEvent
import com.rishu.therishuapp.model.IcalFeedConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class IcalUrlSource(private val httpClient: OkHttpClient) {

    suspend fun fetchEvents(feed: IcalFeedConfig): List<CalendarEvent> = withContext(Dispatchers.IO) {
        val normalizedUrl = feed.url.trim()
            .replace(Regex("^webcal://", RegexOption.IGNORE_CASE), "https://")

        val request = Request.Builder()
            .url(normalizedUrl)
            .get()
            .build()

        val icsText = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("iCal feed '${feed.name}' failed (${response.code})")
            }
            response.body?.string().orEmpty()
        }

        IcsParser.parseCurrentWeekEvents(
            icsContent = icsText,
            sourceId = feed.id,
            sourceName = feed.name,
            defaultColorHex = feed.colorHex
        )
    }
}
