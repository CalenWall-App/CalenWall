package com.rishu.therishuapp.sync

import com.rishu.therishuapp.model.CalendarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class KgmaFaculty(val id: String, val name: String, val shortName: String)
data class KgmaGroup(val id: String, val name: String)
data class KgmaDirectory(
    val faculties: List<KgmaFaculty>,
    val coursesByFaculty: Map<String, List<String>>,
    val groupsByFacultyCourse: Map<String, Map<String, List<KgmaGroup>>>
)

class KgmaSource {

    private val json = Json { ignoreUnknownKeys = true }

    // kgma.kg serves an incomplete intermediate SSL chain; scope a permissive trust manager to this client only.
    private val client: OkHttpClient by lazy {
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, trustAll, SecureRandom())
        }
        OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, trustAll[0] as X509TrustManager)
            .hostnameVerifier { hostname, _ -> hostname.endsWith("kgma.kg") }
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchDirectory(): KgmaDirectory = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://kgma.kg/en/json/schedule/groups/get")
            .get()
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("KGMA groups error ${resp.code}")
            resp.body?.string().orEmpty()
        }

        val root = json.parseToJsonElement(body).jsonObject

        val faculties = root["faculty"]?.jsonArray?.mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["i"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val name = obj["n"]?.jsonPrimitive?.content ?: return@mapNotNull null
            if (id == "0") return@mapNotNull null
            KgmaFaculty(id = id, name = name, shortName = obj["s"]?.jsonPrimitive?.content.orEmpty())
        }.orEmpty()

        val coursesMap = mutableMapOf<String, List<String>>()
        root["course"]?.jsonObject?.forEach { (facId, el) ->
            val list = extractStringValues(el)
            coursesMap[facId] = list
        }

        val groupsMap = mutableMapOf<String, Map<String, List<KgmaGroup>>>()
        root["groups"]?.jsonObject?.forEach { (facId, courseObjEl) ->
            val byCourse = mutableMapOf<String, List<KgmaGroup>>()
            if (courseObjEl is JsonObject) {
                courseObjEl.forEach { (courseKey, groupListEl) ->
                    val list = extractGroupObjects(groupListEl)
                    byCourse[courseKey] = list
                }
            }
            groupsMap[facId] = byCourse
        }

        KgmaDirectory(
            faculties = faculties,
            coursesByFaculty = coursesMap,
            groupsByFacultyCourse = groupsMap
        )
    }

    suspend fun fetchSchedule(groupId: String): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (groupId.isBlank()) return@withContext emptyList()

        val today = LocalDate.now()
        val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val targetEnd = today.plusDays(2)
        val nextMonday = targetEnd.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        val mondays = if (nextMonday != thisMonday) listOf(thisMonday, nextMonday) else listOf(thisMonday)
        val allEvents = mutableListOf<CalendarEvent>()

        for (monday in mondays) {
            val url = "https://kgma.kg/en/json/schedule/$groupId/$monday/get"
            val req = Request.Builder().url(url).get().build()
            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("KGMA schedule error ${resp.code}")
                resp.body?.string().orEmpty()
            }
            allEvents += parseScheduleJson(body, groupId)
        }

        allEvents
            .distinctBy { "${it.dateIso}_${it.startMinuteOfDay}_${it.title}" }
            .sortedWith(compareBy({ it.dateIso ?: "" }, { it.dayOfWeek }, { it.startMinuteOfDay }))
    }

    private fun parseScheduleJson(raw: String, groupId: String): List<CalendarEvent> {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed == "[]" || trimmed == "{}") return emptyList()
        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() as? JsonObject
            ?: return emptyList()

        if (root.containsKey("error") || root.containsKey("message")) return emptyList()

        val events = mutableListOf<CalendarEvent>()
        for ((_, dayEl) in root) {
            val dayObj = dayEl as? JsonObject ?: continue
            val dateStr = dayObj["d"]?.jsonPrimitive?.content ?: continue
            val localDate = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: continue
            val lessonsEl = dayObj["l"] ?: continue

            val lessonObjects = when (lessonsEl) {
                is JsonObject -> lessonsEl.values.mapNotNull { it as? JsonObject }
                else -> runCatching { lessonsEl.jsonArray.mapNotNull { it as? JsonObject } }.getOrElse { emptyList() }
            }

            for (lesson in lessonObjects) {
                val timeRange = lesson["tm"]?.jsonPrimitive?.content?.trim().orEmpty()
                val (startMin, endMin) = parseTimeRange(timeRange) ?: continue

                val disc = lesson["d"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (disc.isBlank()) continue
                val module = lesson["m"]?.jsonPrimitive?.content?.trim().orEmpty()
                val isExam = lesson["e"]?.jsonPrimitive?.booleanOrNull == true
                val lessonType = lesson["t"]?.jsonPrimitive?.content?.trim().orEmpty()
                val room = lesson["r"]?.jsonPrimitive?.content?.trim().orEmpty()

                val fullTitle = buildString {
                    append(disc)
                    if (module.isNotBlank()) append(". ").append(module)
                    if (isExam) append(" (Exam)")
                }

                events += CalendarEvent(
                    id = "kgma_${groupId}_${dateStr}_${startMin}_${disc.hashCode()}",
                    title = fullTitle,
                    location = room,
                    dayOfWeek = localDate.dayOfWeek.value,
                    startMinuteOfDay = startMin,
                    endMinuteOfDay = endMin,
                    isBreak = IcsParser.isBreakTitle(fullTitle),
                    colorHex = null,
                    sourceId = "kgma",
                    sourceName = "KGMA",
                    dateIso = dateStr,
                    lessonType = lessonType
                )
            }
        }
        return events
    }

    private fun parseTimeRange(tm: String): Pair<Int, Int>? {
        val parts = tm.split("-", "–").map { it.trim() }
        if (parts.size < 2) return null
        val start = parseHm(parts[0]) ?: return null
        val end = parseHm(parts[1]) ?: (start + 90)
        return start to end.coerceAtLeast(start + 15)
    }

    private fun parseHm(hm: String): Int? {
        val p = hm.split(":")
        if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun extractStringValues(el: JsonElement): List<String> {
        return when (el) {
            is JsonObject -> el.values.mapNotNull { it.jsonPrimitive.content }
            else -> runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.content } }.getOrElse { emptyList() }
        }
    }

    private fun extractGroupObjects(el: JsonElement): List<KgmaGroup> {
        val objs = when (el) {
            is JsonObject -> el.values.mapNotNull { it as? JsonObject }
            else -> runCatching { el.jsonArray.mapNotNull { it as? JsonObject } }.getOrElse { emptyList() }
        }
        return objs.mapNotNull { obj ->
            val id = obj["i"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val name = obj["n"]?.jsonPrimitive?.content ?: return@mapNotNull null
            KgmaGroup(id = id, name = name)
        }
    }
}
