package com.rishu.therishuapp.renderer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.DisplayMetrics
import android.view.WindowManager
import com.rishu.therishuapp.model.BackgroundType
import com.rishu.therishuapp.model.CalendarEvent
import com.rishu.therishuapp.model.WallpaperConfig
import kotlin.math.max
import kotlin.math.min

object ScheduleWallpaperRenderer {

    private val dayLabels = listOf("MON", "TUE", "WED", "THUR", "FRI", "SAT", "SUN")

    fun getRealScreenSize(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            bounds.width().coerceAtLeast(540) to bounds.height().coerceAtLeast(960)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels.coerceAtLeast(540) to dm.heightPixels.coerceAtLeast(960)
        }
    }

    fun render(
        context: Context,
        config: WallpaperConfig,
        events: List<CalendarEvent>,
        targetWidth: Int? = null,
        targetHeight: Int? = null
    ): Bitmap {
        val (realW, realH) = getRealScreenSize(context)
        val width = (targetWidth ?: realW).coerceAtLeast(540)
        val height = (targetHeight ?: realH).coerceAtLeast(960)
        val scale = width / 1080f

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Background (solid or custom image + dim overlay) fills 100% edge-to-edge
        drawBackground(context, canvas, config, width, height)

        // Apply safe content scale around center so launcher zoom/parallax never crops schedule
        val contentScale = config.contentScaleRatio.coerceIn(0.70f, 1.0f)
        canvas.save()
        canvas.scale(contentScale, contentScale, width / 2f, height / 2f)

        val topMargin = height * config.topPaddingRatio.coerceIn(0.04f, 0.35f)
        val bottomMargin = height * config.bottomPaddingRatio.coerceIn(0.03f, 0.25f)
        val sidePadding = 56f * scale

        var cursorY = topMargin

        // 2. Title & Subtitle
        if (config.showTitle && config.title.isNotBlank()) {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorSafe(config.headerColorHex, "#4E6851")
                textSize = 96f * scale
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
                letterSpacing = -0.02f
            }
            val fm = titlePaint.fontMetrics
            cursorY += (-fm.ascent)
            canvas.drawText(config.title, width / 2f, cursorY, titlePaint)
            cursorY += fm.descent + 12f * scale
        }

        if (config.showSubtitle && config.subtitle.isNotBlank()) {
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorSafe(config.timeLabelColorHex, "#4A5568")
                textSize = 28f * scale
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.14f
            }
            val fm = subPaint.fontMetrics
            cursorY += (-fm.ascent)
            canvas.drawText(config.subtitle.uppercase(), width / 2f, cursorY, subPaint)
            cursorY += fm.descent + 36f * scale
        } else {
            cursorY += 20f * scale
        }

        // 3. Footer reservation
        val footerHeight = if (config.showFooter && config.footer.isNotBlank()) 56f * scale else 0f
        val gridBottom = height - bottomMargin - footerHeight

        // 4. Compute hour bounds
        val visibleDays = config.daysRange.dayCount
        val filteredEvents = events.filter { it.dayOfWeek in 1..visibleDays }

        var startHour = config.startHour.coerceIn(0, 22)
        var endHour = config.endHour.coerceIn(startHour + 1, 24)
        if (config.autoFitHours && filteredEvents.isNotEmpty()) {
            val minEventHour = filteredEvents.minOf { it.startMinuteOfDay / 60 }
            val maxEventHour = filteredEvents.maxOf { (it.endMinuteOfDay + 59) / 60 }
            startHour = min(startHour, minEventHour).coerceIn(0, 22)
            endHour = max(endHour, maxEventHour).coerceIn(startHour + 1, 24)
        }

        // 5. Day headers
        val timeColWidth = 112f * scale
        val gridLeft = sidePadding + timeColWidth
        val gridRight = width - sidePadding
        val dayColWidth = (gridRight - gridLeft) / visibleDays

        val dayHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(config.dayHeaderColorHex, "#64748B")
            textSize = 24f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        val dayHeaderY = cursorY + 28f * scale
        for (d in 0 until visibleDays) {
            val cx = gridLeft + (d + 0.5f) * dayColWidth
            canvas.drawText(dayLabels[d], cx, dayHeaderY, dayHeaderPaint)
        }

        val headerLineY = dayHeaderY + 18f * scale
        val headerLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(config.headerColorHex, "#4E6851")
            strokeWidth = 2.5f * scale
            alpha = 180
        }
        canvas.drawLine(sidePadding, headerLineY, gridRight, headerLineY, headerLinePaint)

        // 6. Hour grid & labels
        val gridTop = headerLineY + 28f * scale
        val totalHours = (endHour - startHour).coerceAtLeast(1)
        val hourHeight = ((gridBottom - gridTop) / totalHours).coerceAtLeast(24f * scale)

        val gridLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(config.gridLineColorHex, "#E0E0E0")
            strokeWidth = 1.5f * scale
        }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(config.timeLabelColorHex, "#4A5568")
            textSize = 24f * scale
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }

        for (h in startHour..endHour) {
            val y = gridTop + (h - startHour) * hourHeight
            if (config.showGridLines) {
                canvas.drawLine(sidePadding, y, gridRight, y, gridLinePaint)
            }
            val label = formatHour12(h)
            val fm = timePaint.fontMetrics
            val textY = y - (fm.ascent + fm.descent) / 2f
            canvas.drawText(label, gridLeft - 18f * scale, textY, timePaint)
        }

        // 7. Draw event boxes per day (with overlap column splitting)
        val boxGap = 6f * scale
        val cornerRadius = config.boxCornerRadiusDp * 2.5f * scale
        val boxAlphaInt = (config.boxAlpha.coerceIn(0.15f, 1.0f) * 255).toInt()

        for (day in 1..visibleDays) {
            val dayEvents = filteredEvents
                .filter { it.dayOfWeek == day }
                .sortedWith(compareBy({ it.startMinuteOfDay }, { it.endMinuteOfDay }))
            val laidOut = layoutOverlappingEvents(dayEvents)
            val dayLeft = gridLeft + (day - 1) * dayColWidth

            for (slot in laidOut) {
                val ev = slot.event
                val startOffsetHours = (ev.startMinuteOfDay / 60f) - startHour
                val endOffsetHours = (ev.endMinuteOfDay / 60f) - startHour

                val topY = gridTop + startOffsetHours * hourHeight + 2f * scale
                val bottomY = (gridTop + endOffsetHours * hourHeight - 2f * scale)
                    .coerceAtLeast(topY + 28f * scale)

                val subColWidth = dayColWidth / slot.totalColumns
                val leftX = dayLeft + slot.columnIndex * subColWidth + boxGap / 2f
                val rightX = dayLeft + (slot.columnIndex + 1) * subColWidth - boxGap / 2f

                val fillColor = when {
                    ev.isBreak -> parseColorSafe(config.breakBoxColorHex, "#E5E7EB")
                    config.useEventColors && !ev.colorHex.isNullOrBlank() ->
                        parseColorSafe(ev.colorHex, config.boxColorHex)
                    else -> parseColorSafe(config.boxColorHex, "#517A53")
                }

                val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = fillColor
                    alpha = boxAlphaInt
                    style = Paint.Style.FILL
                }
                val rect = RectF(leftX, topY, rightX, bottomY)
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, boxPaint)

                // Draw text inside box
                val textColor = if (ev.isBreak) {
                    parseColorSafe(config.breakTextColorHex, "#4B5563")
                } else {
                    parseColorSafe(config.boxTextColorHex, "#FFFFFF")
                }

                drawEventBoxText(
                    canvas = canvas,
                    rect = rect,
                    event = ev,
                    textColor = textColor,
                    scale = scale,
                    fontScale = config.boxFontSizeScale,
                    showLocation = config.showLocation,
                    showTime = config.showTimeInBox
                )
            }
        }

        // 8. Footer
        if (config.showFooter && config.footer.isNotBlank()) {
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorSafe(config.timeLabelColorHex, "#4A5568")
                textSize = 24f * scale
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.14f
            }
            canvas.drawText(
                config.footer.uppercase(),
                width / 2f,
                height - bottomMargin,
                footerPaint
            )
        }

        canvas.restore()
        return bitmap
    }

    private fun drawBackground(
        context: Context,
        canvas: Canvas,
        config: WallpaperConfig,
        width: Int,
        height: Int
    ) {
        val fallbackColor = parseColorSafe(config.backgroundColorHex, "#FAFAFA")
        canvas.drawColor(fallbackColor)

        if (config.backgroundType == BackgroundType.CUSTOM_IMAGE && !config.customImageUri.isNullOrBlank()) {
            val imgBitmap = loadScaledBitmap(context, Uri.parse(config.customImageUri), width, height)
            if (imgBitmap != null) {
                val srcRatio = imgBitmap.width.toFloat() / imgBitmap.height.toFloat()
                val dstRatio = width.toFloat() / height.toFloat()
                val srcRect = if (srcRatio > dstRatio) {
                    val cropW = (imgBitmap.height * dstRatio).toInt()
                    val xOff = (imgBitmap.width - cropW) / 2
                    Rect(xOff, 0, xOff + cropW, imgBitmap.height)
                } else {
                    val cropH = (imgBitmap.width / dstRatio).toInt()
                    val yOff = (imgBitmap.height - cropH) / 2
                    Rect(0, yOff, imgBitmap.width, yOff + cropH)
                }
                val dstRect = Rect(0, 0, width, height)
                canvas.drawBitmap(imgBitmap, srcRect, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
                imgBitmap.recycle()

                if (config.backgroundDimAlpha > 0f) {
                    val dimPaint = Paint().apply {
                        color = Color.BLACK
                        alpha = (config.backgroundDimAlpha.coerceIn(0f, 0.9f) * 255).toInt()
                    }
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
                }
            }
        }
    }

    private fun loadScaledBitmap(context: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
            var inSample = 1
            while (opts.outWidth / inSample > reqW * 2 && opts.outHeight / inSample > reqH * 2) {
                inSample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        }.getOrNull()
    }

    private fun drawEventBoxText(
        canvas: Canvas,
        rect: RectF,
        event: CalendarEvent,
        textColor: Int,
        scale: Float,
        fontScale: Float,
        showLocation: Boolean,
        showTime: Boolean
    ) {
        val padH = 8f * scale
        val availWidth = (rect.width() - padH * 2).toInt().coerceAtLeast(16)
        val availHeight = rect.height()

        val lines = buildList {
            add(event.title)
            if (showTime && !event.isBreak) {
                add("${formatTime12(event.startMinuteOfDay)}-${formatTime12(event.endMinuteOfDay)}")
            }
            if (showLocation && event.location.isNotBlank() && !event.isBreak) {
                add(event.location)
            }
        }
        val combinedText = lines.joinToString("\n")
        val baseSize = (if (event.isBreak) 21f else 20f) * scale * fontScale.coerceIn(0.65f, 1.5f)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = baseSize
            typeface = Typeface.create(Typeface.SANS_SERIF, if (event.isBreak) Typeface.BOLD else Typeface.NORMAL)
        }

        val layout = StaticLayout.Builder
            .obtain(combinedText, 0, combinedText.length, textPaint, availWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(2f * scale, 1.0f)
            .setMaxLines(6)
            .build()

        canvas.save()
        canvas.clipRect(rect)
        val yOffset = rect.top + ((availHeight - layout.height) / 2f).coerceAtLeast(4f * scale)
        canvas.translate(rect.left + padH, yOffset)
        layout.draw(canvas)
        canvas.restore()
    }

    private data class EventSlot(
        val event: CalendarEvent,
        val columnIndex: Int,
        val totalColumns: Int
    )

    private fun layoutOverlappingEvents(events: List<CalendarEvent>): List<EventSlot> {
        if (events.isEmpty()) return emptyList()
        val result = mutableListOf<EventSlot>()
        val groups = mutableListOf<MutableList<CalendarEvent>>()

        var currentGroup = mutableListOf<CalendarEvent>()
        var groupMaxEnd = -1
        for (ev in events) {
            if (currentGroup.isEmpty() || ev.startMinuteOfDay < groupMaxEnd) {
                currentGroup.add(ev)
                groupMaxEnd = max(groupMaxEnd, ev.endMinuteOfDay)
            } else {
                groups.add(currentGroup)
                currentGroup = mutableListOf(ev)
                groupMaxEnd = ev.endMinuteOfDay
            }
        }
        if (currentGroup.isNotEmpty()) groups.add(currentGroup)

        for (group in groups) {
            val colEndTimes = mutableListOf<Int>()
            val assignedCols = mutableListOf<Pair<CalendarEvent, Int>>()
            for (ev in group) {
                var placedCol = -1
                for (c in colEndTimes.indices) {
                    if (colEndTimes[c] <= ev.startMinuteOfDay) {
                        placedCol = c
                        colEndTimes[c] = ev.endMinuteOfDay
                        break
                    }
                }
                if (placedCol == -1) {
                    placedCol = colEndTimes.size
                    colEndTimes.add(ev.endMinuteOfDay)
                }
                assignedCols.add(ev to placedCol)
            }
            val totalCols = colEndTimes.size.coerceAtLeast(1)
            for ((ev, col) in assignedCols) {
                result.add(EventSlot(ev, col, totalCols))
            }
        }
        return result
    }

    private fun formatHour12(hour24: Int): String {
        val h = ((hour24 % 24) + 24) % 24
        val display = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return "$display:00"
    }

    private fun formatTime12(minuteOfDay: Int): String {
        val h24 = (minuteOfDay / 60) % 24
        val m = minuteOfDay % 60
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        val amPm = if (h24 < 12) "a" else "p"
        return if (m == 0) "$h12$amPm" else String.format("%d:%02d%s", h12, m, amPm)
    }

    fun parseColorSafe(hex: String, fallback: String): Int {
        return runCatching {
            val normalized = if (hex.startsWith("#")) hex else "#$hex"
            Color.parseColor(normalized)
        }.getOrElse { Color.parseColor(fallback) }
    }
}
