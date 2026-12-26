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
import com.rishu.therishuapp.model.WallpaperLayoutMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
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

    fun computeMaxTopRatio(
        context: Context,
        config: WallpaperConfig,
        events: List<CalendarEvent>
    ): Float {
        val (width, height) = getRealScreenSize(context)
        val scale = width / 1080f
        val contentScale = config.contentScaleRatio.coerceIn(0.70f, 1.0f)
        val bottomMargin = height * config.bottomPaddingRatio.coerceIn(0.02f, 0.35f)
        val sidePadding = 56f * scale
        val headerScale = config.headerFontSizeScale.coerceIn(0.6f, 1.8f)

        var titleBlockHeight = 0f
        if (config.showTitle && config.title.isNotBlank()) {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 96f * scale * headerScale }
            val fm = p.fontMetrics
            titleBlockHeight += (-fm.ascent) + fm.descent + 12f * scale
        }
        if (config.showSubtitle && config.subtitle.isNotBlank()) {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 28f * scale * headerScale }
            val fm = p.fontMetrics
            titleBlockHeight += (-fm.ascent) + fm.descent + 36f * scale
        } else {
            titleBlockHeight += 20f * scale
        }

        val footerHeight = if (config.showFooter && config.footer.isNotBlank()) 56f * scale else 0f
        val gridBottom = height - bottomMargin - footerHeight

        val maxTopPx = if (config.layoutMode == WallpaperLayoutMode.THREE_DAY_CARDS) {
            val maxBlockHeight = (gridBottom - height * 0.03f).coerceAtLeast(160f * scale)
            val barsAvail = (maxBlockHeight - titleBlockHeight).coerceAtLeast(120f * scale)
            val measuredBarsH = measureThreeDayBarsHeight(
                config = config,
                events = events,
                left = sidePadding,
                right = width - sidePadding,
                maxAvailable = barsAvail,
                scale = scale
            )
            (gridBottom - (titleBlockHeight + measuredBarsH)).coerceAtLeast(height * 0.03f)
        } else {
            val visibleDays = config.daysRange.dayCount
            val filteredEvents = events.filter { it.dayOfWeek in 1..visibleDays }
            var startHour = config.startHour.coerceIn(0, 22)
            var endHour = config.endHour.coerceIn(startHour + 1, 24)
            if (config.autoFitHours && filteredEvents.isNotEmpty()) {
                startHour = min(startHour, filteredEvents.minOf { it.startMinuteOfDay / 60 }).coerceIn(0, 22)
                endHour = max(endHour, filteredEvents.maxOf { (it.endMinuteOfDay + 59) / 60 }).coerceIn(startHour + 1, 24)
            }
            val totalHours = (endHour - startHour).coerceAtLeast(1)
            val dayHeaderBlockH = (28f + 18f + 28f) * scale
            val minGridH = (totalHours * 38f * scale).coerceAtMost((gridBottom - titleBlockHeight - dayHeaderBlockH).coerceAtLeast(140f * scale))
            (gridBottom - titleBlockHeight - dayHeaderBlockH - minGridH).coerceAtLeast(height * 0.03f)
        }
        return (maxTopPx / height.toFloat()).coerceIn(0.05f, 0.85f)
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

        val topMargin = height * config.topPaddingRatio.coerceIn(0.03f, 0.85f)
        val bottomMargin = height * config.bottomPaddingRatio.coerceIn(0.02f, 0.35f)
        val sidePadding = 56f * scale
        val headerScale = config.headerFontSizeScale.coerceIn(0.6f, 1.8f)

        // Pre-measure Title & Subtitle height so we can clamp topMargin cleanly at the bottom
        val titlePaint = if (config.showTitle && config.title.isNotBlank()) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorSafe(config.headerColorHex, "#4E6851")
                textSize = 96f * scale * headerScale
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
                letterSpacing = -0.02f
            }
        } else null
        val subPaint = if (config.showSubtitle && config.subtitle.isNotBlank()) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorSafe(config.timeLabelColorHex, "#4A5568")
                textSize = 28f * scale * headerScale
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.14f
            }
        } else null

        var titleBlockHeight = 0f
        if (titlePaint != null) {
            val fm = titlePaint.fontMetrics
            titleBlockHeight += (-fm.ascent) + fm.descent + 12f * scale
        }
        if (subPaint != null) {
            val fm = subPaint.fontMetrics
            titleBlockHeight += (-fm.ascent) + fm.descent + 36f * scale
        } else {
            titleBlockHeight += 20f * scale
        }

        val footerHeight = if (config.showFooter && config.footer.isNotBlank()) 56f * scale else 0f
        val gridBottom = height - bottomMargin - footerHeight

        if (config.layoutMode == WallpaperLayoutMode.THREE_DAY_CARDS) {
            val maxBlockHeight = (gridBottom - height * 0.03f).coerceAtLeast(160f * scale)
            val barsAvail = (maxBlockHeight - titleBlockHeight).coerceAtLeast(120f * scale)
            val measuredBarsH = measureThreeDayBarsHeight(
                config = config,
                events = events,
                left = sidePadding,
                right = width - sidePadding,
                maxAvailable = barsAvail,
                scale = scale
            )
            val totalBlockH = titleBlockHeight + measuredBarsH
            val maxTop = (gridBottom - totalBlockH).coerceAtLeast(height * 0.03f)
            val clampedTop = topMargin.coerceAtMost(maxTop)

            val barsTopY = drawTitleAndSubtitle(canvas, config, width, clampedTop, scale, titlePaint, subPaint)
            drawThreeDayBars(
                canvas = canvas,
                config = config,
                events = events,
                left = sidePadding,
                right = width - sidePadding,
                top = barsTopY,
                bottom = gridBottom,
                scale = scale
            )
            drawFooter(canvas, config, width, height, bottomMargin, scale)
            canvas.restore()
            return bitmap
        }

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

        // Clamp topMargin for Weekly Grid so the schedule stops cleanly at gridBottom
        val totalHours = (endHour - startHour).coerceAtLeast(1)
        val dayHeaderBlockH = (28f + 18f + 28f) * scale
        val minGridH = (totalHours * 38f * scale).coerceAtMost((gridBottom - titleBlockHeight - dayHeaderBlockH).coerceAtLeast(140f * scale))
        val maxGridTopMargin = (gridBottom - titleBlockHeight - dayHeaderBlockH - minGridH).coerceAtLeast(height * 0.03f)
        val clampedGridTopMargin = topMargin.coerceAtMost(maxGridTopMargin)
        var cursorY = drawTitleAndSubtitle(canvas, config, width, clampedGridTopMargin, scale, titlePaint, subPaint)

        // 5. Day headers
        val timeColWidth = 112f * scale
        val gridLeft = sidePadding + timeColWidth
        val gridRight = width - sidePadding
        val dayColWidth = (gridRight - gridLeft) / visibleDays

        val dayHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(config.dayHeaderColorHex, "#64748B")
            textSize = 24f * scale * headerScale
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
        val hourHeight = ((gridBottom - gridTop) / totalHours).coerceAtLeast(24f * scale)

        val gridLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(config.gridLineColorHex, "#E0E0E0")
            strokeWidth = 1.5f * scale
        }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(config.timeLabelColorHex, "#4A5568")
            textSize = 24f * scale * headerScale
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

                val subColWidth = dayColWidth / slot.totalColumns
                val leftX = dayLeft + slot.columnIndex * subColWidth + boxGap / 2f
                val rightX = dayLeft + (slot.columnIndex + 1) * subColWidth - boxGap / 2f

                val textLayout = buildEventBoxLayout(
                    boxWidth = rightX - leftX,
                    event = ev,
                    textColor = if (ev.isBreak) {
                        parseColorSafe(config.breakTextColorHex, "#4B5563")
                    } else {
                        parseColorSafe(config.boxTextColorHex, "#FFFFFF")
                    },
                    scale = scale,
                    fontScale = config.boxFontSizeScale,
                    showLocation = config.showLocation,
                    showTime = config.showTimeInBox
                )

                val minHeightForText = textLayout.height + 14f * scale
                val topY = gridTop + startOffsetHours * hourHeight + 2f * scale
                val bottomY = (gridTop + endOffsetHours * hourHeight - 2f * scale)
                    .coerceAtLeast(topY + minHeightForText)
                    .coerceAtMost(gridBottom)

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

                drawPrebuiltEventBoxText(
                    canvas = canvas,
                    rect = rect,
                    layout = textLayout,
                    scale = scale
                )
            }
        }

        drawFooter(canvas, config, width, height, bottomMargin, scale)

        canvas.restore()
        return bitmap
    }

    private fun drawTitleAndSubtitle(
        canvas: Canvas,
        config: WallpaperConfig,
        width: Int,
        startY: Float,
        scale: Float,
        titlePaint: TextPaint?,
        subPaint: TextPaint?
    ): Float {
        var cursorY = startY
        if (titlePaint != null) {
            val fm = titlePaint.fontMetrics
            cursorY += (-fm.ascent)
            canvas.drawText(config.title, width / 2f, cursorY, titlePaint)
            cursorY += fm.descent + 12f * scale
        }
        if (subPaint != null) {
            val fm = subPaint.fontMetrics
            cursorY += (-fm.ascent)
            canvas.drawText(config.subtitle.uppercase(), width / 2f, cursorY, subPaint)
            cursorY += fm.descent + 36f * scale
        } else {
            cursorY += 20f * scale
        }
        return cursorY
    }

    private fun measureThreeDayBarsHeight(
        config: WallpaperConfig,
        events: List<CalendarEvent>,
        left: Float,
        right: Float,
        maxAvailable: Float,
        scale: Float
    ): Float {
        val today = LocalDate.now()
        val fontScale = config.boxFontSizeScale.coerceIn(0.60f, 1.8f)
        val timeColW = 146f * scale * fontScale.coerceIn(0.85f, 1.35f)
        val detailsWidth = ((right - left) - timeColW - 36f * scale).toInt().coerceAtLeast(40)
        val barGap = 10f * scale
        val dayGap = 18f * scale

        val dayBuckets = (0L..2L).map { offset ->
            val date = today.plusDays(offset)
            val dateIso = date.toString()
            events.filter { ev ->
                if (ev.dateIso != null) ev.dateIso == dateIso
                else ev.dayOfWeek == date.dayOfWeek.value
            }
        }
        val totalSlots = dayBuckets.sumOf { it.size.coerceAtLeast(1) }
        val dayHeadersHeight = dayBuckets.size * (46f * scale)
        val baseBarHeight = ((maxAvailable - dayHeadersHeight).coerceAtLeast(180f * scale) / totalSlots - barGap)
            .coerceIn(58f * scale, 118f * scale)

        var totalH = 0f
        for (dayEvents in dayBuckets) {
            totalH += 44f * scale
            if (dayEvents.isEmpty()) {
                totalH += baseBarHeight * 0.72f + dayGap
            } else {
                for (ev in dayEvents) {
                    val subLine = buildList {
                        if (ev.lessonType.isNotBlank()) add(ev.lessonType)
                        if (config.showLocation && ev.location.isNotBlank()) add(ev.location)
                    }.joinToString(" • ")
                    val bodyText = if (subLine.isNotBlank()) "${ev.title}\n$subLine" else ev.title
                    val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 23f * scale * fontScale
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    }
                    val bodyLayout = StaticLayout.Builder
                        .obtain(bodyText, 0, bodyText.length, bodyPaint, detailsWidth)
                        .setMaxLines(4)
                        .build()
                    val neededH = max(baseBarHeight, bodyLayout.height + 24f * scale)
                    totalH += neededH + barGap
                }
                totalH += (dayGap - barGap).coerceAtLeast(4f * scale)
            }
        }
        return totalH.coerceAtMost(maxAvailable)
    }

    private fun drawFooter(
        canvas: Canvas,
        config: WallpaperConfig,
        width: Int,
        height: Int,
        bottomMargin: Float,
        scale: Float
    ) {
        if (config.showFooter && config.footer.isNotBlank()) {
            val headerScale = config.headerFontSizeScale.coerceIn(0.6f, 1.8f)
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorSafe(config.timeLabelColorHex, "#4A5568")
                textSize = 24f * scale * headerScale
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
    }

    private fun drawThreeDayBars(
        canvas: Canvas,
        config: WallpaperConfig,
        events: List<CalendarEvent>,
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        scale: Float
    ) {
        val today = LocalDate.now()
        val dateFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)

        val dayBuckets = (0L..2L).map { offset ->
            val date = today.plusDays(offset)
            val dateIso = date.toString()
            val prefix = when (offset) {
                0L -> "TODAY"
                1L -> "TOMORROW"
                else -> date.dayOfWeek.name.take(3)
            }
            val label = if (offset <= 1L) "$prefix • ${date.format(dateFmt).uppercase()}"
            else date.format(dateFmt).uppercase()

            val dayEvents = events.filter { ev ->
                if (ev.dateIso != null) ev.dateIso == dateIso
                else ev.dayOfWeek == date.dayOfWeek.value
            }.sortedBy { it.startMinuteOfDay }

            label to dayEvents
        }

        val totalSlots = dayBuckets.sumOf { (_, list) -> list.size.coerceAtLeast(1) }
        val dayHeadersHeight = dayBuckets.size * (46f * scale)
        val availableForBars = (bottom - top - dayHeadersHeight).coerceAtLeast(180f * scale)
        val barHeight = (availableForBars / totalSlots - 10f * scale)
            .coerceIn(58f * scale, 118f * scale)
        val barGap = 10f * scale
        val dayGap = 18f * scale

        val cornerRadius = config.boxCornerRadiusDp * 2.5f * scale
        val boxAlphaInt = (config.boxAlpha.coerceIn(0.15f, 1.0f) * 255).toInt()
        val headerScale = config.headerFontSizeScale.coerceIn(0.6f, 1.8f)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(config.headerColorHex, "#4E6851")
            textSize = 24f * scale * headerScale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(config.gridLineColorHex, "#E0E0E0")
            strokeWidth = 1.5f * scale
        }

        var y = top
        for ((dayLabel, dayEvents) in dayBuckets) {
            if (y + 36f * scale > bottom) break

            canvas.drawText(dayLabel, left, y + 24f * scale, headerPaint)
            canvas.drawLine(left, y + 34f * scale, right, y + 34f * scale, rulePaint)
            y += 44f * scale

            if (dayEvents.isEmpty()) {
                val emptyRect = RectF(left, y, right, (y + barHeight * 0.72f).coerceAtMost(bottom))
                val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = parseColorSafe(config.breakBoxColorHex, "#E5E7EB")
                    alpha = (boxAlphaInt * 0.65f).toInt()
                }
                canvas.drawRoundRect(emptyRect, cornerRadius, cornerRadius, emptyPaint)
                val emptyTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = parseColorSafe(config.breakTextColorHex, "#4B5563")
                    textSize = 23f * scale * config.boxFontSizeScale.coerceIn(0.75f, 1.35f)
                }
                val fm = emptyTextPaint.fontMetrics
                canvas.drawText(
                    "No classes scheduled",
                    left + 22f * scale,
                    emptyRect.centerY() - (fm.ascent + fm.descent) / 2f,
                    emptyTextPaint
                )
                y = emptyRect.bottom + dayGap
                continue
            }

            for (ev in dayEvents) {
                if (y + 36f * scale > bottom) break

                val fillColor = when {
                    ev.isBreak -> parseColorSafe(config.breakBoxColorHex, "#E5E7EB")
                    config.useEventColors && !ev.colorHex.isNullOrBlank() ->
                        parseColorSafe(ev.colorHex, config.boxColorHex)
                    else -> parseColorSafe(config.boxColorHex, "#517A53")
                }
                val textColor = if (ev.isBreak) {
                    parseColorSafe(config.breakTextColorHex, "#4B5563")
                } else {
                    parseColorSafe(config.boxTextColorHex, "#FFFFFF")
                }

                val fontScale = config.boxFontSizeScale.coerceIn(0.60f, 1.8f)
                val timeColW = (146f * scale * fontScale.coerceIn(0.85f, 1.35f))
                val timeText = "${formatTime24(ev.startMinuteOfDay)}\n${formatTime24(ev.endMinuteOfDay)}"
                val timeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = textColor
                    alpha = 220
                    textSize = 21f * scale * fontScale
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                val timeLayout = StaticLayout.Builder
                    .obtain(timeText, 0, timeText.length, timeTextPaint, (timeColW - 20f * scale).toInt().coerceAtLeast(24))
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .build()

                val detailsWidth = ((right - left) - timeColW - 36f * scale).toInt().coerceAtLeast(40)
                val subLine = buildList {
                    if (ev.lessonType.isNotBlank()) add(ev.lessonType)
                    if (config.showLocation && ev.location.isNotBlank()) add(ev.location)
                }.joinToString(" • ")

                val bodyText = if (subLine.isNotBlank()) "${ev.title}\n$subLine" else ev.title
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = textColor
                    textSize = 23f * scale * fontScale
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val bodyLayout = StaticLayout.Builder
                    .obtain(bodyText, 0, bodyText.length, bodyPaint, detailsWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(4)
                    .build()

                val neededBarHeight = max(timeLayout.height, bodyLayout.height) + 24f * scale
                val actualBarHeight = max(barHeight, neededBarHeight)
                val barBottom = (y + actualBarHeight).coerceAtMost(bottom)
                val rect = RectF(left, y, right, barBottom)

                val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = fillColor
                    alpha = boxAlphaInt
                }
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, boxPaint)

                canvas.save()
                canvas.clipRect(rect)
                canvas.translate(rect.left + 12f * scale, rect.centerY() - timeLayout.height / 2f)
                timeLayout.draw(canvas)
                canvas.restore()

                val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = textColor
                    alpha = 70
                    strokeWidth = 2f * scale
                }
                canvas.drawLine(
                    rect.left + timeColW,
                    rect.top + 12f * scale,
                    rect.left + timeColW,
                    rect.bottom - 12f * scale,
                    divPaint
                )

                val detailsLeft = rect.left + timeColW + 18f * scale
                canvas.save()
                canvas.clipRect(rect)
                canvas.translate(detailsLeft, rect.centerY() - bodyLayout.height / 2f)
                bodyLayout.draw(canvas)
                canvas.restore()

                y = barBottom + barGap
            }
            y += (dayGap - barGap).coerceAtLeast(4f * scale)
        }
    }

    private fun formatTime24(minuteOfDay: Int): String {
        val h = (minuteOfDay / 60) % 24
        val m = minuteOfDay % 60
        return String.format("%02d:%02d", h, m)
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

    private fun buildEventBoxLayout(
        boxWidth: Float,
        event: CalendarEvent,
        textColor: Int,
        scale: Float,
        fontScale: Float,
        showLocation: Boolean,
        showTime: Boolean
    ): StaticLayout {
        val padH = 8f * scale
        val availWidth = (boxWidth - padH * 2).toInt().coerceAtLeast(16)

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
        val baseSize = (if (event.isBreak) 21f else 20f) * scale * fontScale.coerceIn(0.60f, 1.8f)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = baseSize
            typeface = Typeface.create(Typeface.SANS_SERIF, if (event.isBreak) Typeface.BOLD else Typeface.NORMAL)
        }

        return StaticLayout.Builder
            .obtain(combinedText, 0, combinedText.length, textPaint, availWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(2f * scale, 1.0f)
            .setMaxLines(6)
            .build()
    }

    private fun drawPrebuiltEventBoxText(
        canvas: Canvas,
        rect: RectF,
        layout: StaticLayout,
        scale: Float
    ) {
        val padH = 8f * scale
        canvas.save()
        canvas.clipRect(rect)
        val yOffset = rect.top + ((rect.height() - layout.height) / 2f).coerceAtLeast(4f * scale)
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
