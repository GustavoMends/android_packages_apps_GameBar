/*
 * SPDX-FileCopyrightText: 2026 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.gamebar

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

object FpsRecordImageGenerator {

    private const val WIDTH = 1080
    private const val PADDING = 40f
    private const val CARD_PADDING = 30f
    private const val CARD_SPACING = 40f
    private const val CHART_HEIGHT = 400f
    private const val CHART_CARD_HEIGHT = CHART_HEIGHT + 300f

    private data class Palette(
        val bg: Int,
        val card: Int,
        val text: Int,
        val sub: Int,
        val grid: Int,
        val label: Int,
        val blue: Int,
        val orange: Int,
        val cyan: Int,
        val fpsGreen: Int,
        val cpuTempCyan: Int,
        val gpuTempPink: Int,
        val ramUsageYellow: Int,
    )

    private data class Series(
        val label: String,
        val color: Int,
        val values: List<Float?>,
    )

    private val renderMutex = Mutex()

    suspend fun generateAndShareImage(context: Context, appName: String, analytics: LogAnalytics) =
        generateAndShareChartsImage(context, appName, analytics)

    suspend fun generateAndShareChartsImage(context: Context, appName: String, analytics: LogAnalytics) =
        shareGraphics(context, appName, analytics, false)

    suspend fun generateAndShareStatsImage(context: Context, appName: String, analytics: LogAnalytics) =
        shareGraphics(context, appName, analytics, true)

    private suspend fun shareGraphics(
        context: Context, appName: String, analytics: LogAnalytics, stats: Boolean
    ) = renderMutex.withLock {
        val uri = withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = if (stats) generateStatsImage(context, appName, analytics)
                    else generateChartsImage(context, appName, analytics)
                try {
                    val file = File(context.externalCacheDir ?: context.cacheDir,
                        "fps_record_${System.nanoTime()}.png")
                    FileOutputStream(file).use { out ->
                        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
                    }
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                } finally { bitmap.recycle() }
            }.getOrNull()
        }
        withContext(Dispatchers.Main) {
            if (uri == null) {
                android.widget.Toast.makeText(context, context.getString(R.string.gamebar_could_not_generate_graphics),
                    android.widget.Toast.LENGTH_SHORT).show()
            } else {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.gamebar_fps_graphics_share_subject, appName))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, context.getString(R.string.gamebar_share_fps_graphics)))
            }
        }
    }

    suspend fun saveGraphics(context: Context, appName: String, analytics: LogAnalytics): Boolean =
        saveChartsGraphics(context, appName, analytics)

    suspend fun saveChartsGraphics(context: Context, appName: String, analytics: LogAnalytics): Boolean =
        saveGraphicsFile(context, appName, analytics, false)

    suspend fun saveStatsGraphics(context: Context, appName: String, analytics: LogAnalytics): Boolean =
        saveGraphicsFile(context, appName, analytics, true)

    private suspend fun saveGraphicsFile(
        context: Context, appName: String, analytics: LogAnalytics, stats: Boolean
    ): Boolean = renderMutex.withLock {
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            var pendingUri: android.net.Uri? = null
            runCatching {
                val bitmap = if (stats) generateStatsImage(context, appName, analytics)
                    else generateChartsImage(context, appName, analytics)
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, buildImageName(if (stats) "${appName}_stats" else appName))
                        put(MediaStore.Downloads.MIME_TYPE, "image/png")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("Unable to create image")
                    pendingUri = uri
                    resolver.openOutputStream(uri)?.use { out ->
                        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
                    } ?: error("Unable to open image")
                    resolver.update(uri, ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }, null, null)
                    pendingUri = null
                    true
                } finally { bitmap.recycle() }
            }.getOrElse {
                pendingUri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
                false
            }
        }
    }

    private fun generateChartsImage(context: Context, appName: String, analytics: LogAnalytics): Bitmap {
        val dark = isSystemDark(context)
        val p = palette(dark)
        val notice = createFpsLowNotice(context, analytics, p)
        val noticeHeight = notice?.let { it.height + 24f } ?: 0f
        val chartCount = 12
        val headerHeight = 220f + noticeHeight
        val summaryHeight = 300f
        val totalHeight = (headerHeight + summaryHeight + (chartCount * (CHART_CARD_HEIGHT + CARD_SPACING)) + 120f).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(p.bg)
        var y = PADDING + 20f

        y = drawHeader(context, canvas, appName, analytics, y, p)
        y = drawFpsLowNotice(canvas, notice, y)
        drawSummary(context, canvas, analytics, y, p)
        y += summaryHeight + CARD_SPACING

        val fpsValues = analytics.fpsTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val batteryTemp = analytics.batteryTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val frameTime = analytics.frameTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val cpuUsage = analytics.cpuUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val cpuTemp = analytics.cpuTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val gpuFreq = analytics.gpuClockTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val gpuUsage = analytics.gpuUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val gpuTemp = analytics.gpuTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val ramUsage = analytics.ramUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val ramFreq = analytics.ramSpeedTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val ramTemp = analytics.ramTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val power = analytics.powerTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val capacity = analytics.batteryLevelTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val cpuFreqSeries = buildCpuClusterSeries(context, analytics.cpuClockTimeData, dark, analytics.durationMs())

        drawFixedAxisLineChartCard(
            context,
            canvas, context.getString(R.string.gamebar_fps), listOf(Series(context.getString(R.string.gamebar_fps), p.fpsGreen, fpsValues)),
            y, 0f, (((fpsValues.maxOrNull() ?: 0f) / 30f).toInt() + 1).coerceAtLeast(2) * 30f, 30f, "", p,
            fillUnderFirstSeries = true, fillGradientColors = intArrayOf(0x804CAF50.toInt(), 0x104CAF50.toInt())
        )
        y += CHART_CARD_HEIGHT + CARD_SPACING

        drawFixedAxisLineChartCard(
            context,
            canvas, context.getString(R.string.gamebar_battery_temp_degrees_c), listOf(Series(context.getString(R.string.gamebar_battery_temp), p.orange, batteryTemp)),
            y, 0f, (((batteryTemp.maxOrNull() ?: 0f) / 10f).toInt() + 1).coerceAtLeast(4) * 10f, 10f, "°C", p,
            fillUnderFirstSeries = true
        )
        y += CHART_CARD_HEIGHT + CARD_SPACING

        drawAreaChartCard(context, canvas, context.getString(R.string.gamebar_estimated_frame_interval_ms), frameTime, y, p)
        y += CHART_CARD_HEIGHT + CARD_SPACING

        drawFixedAxisLineChartCard(
            context,
            canvas, context.getString(R.string.gamebar_cpu_usage_percent), listOf(Series(context.getString(R.string.gamebar_total), p.blue, cpuUsage)),
            y, 0f, 100f, 10f, "%", p,
            fillUnderFirstSeries = true
        )
        y += CHART_CARD_HEIGHT + CARD_SPACING

        drawFixedAxisLineChartCard(
            context,
            canvas, context.getString(R.string.gamebar_cpu_freq_mhz), cpuFreqSeries,
            y, 0f, (((cpuFreqSeries.flatMap { it.values }.filterNotNull().maxOrNull() ?: 0f) / 300f).toInt() + 1).coerceAtLeast(4) * 300f, 300f, "MHz", p
        )
        y += CHART_CARD_HEIGHT + CARD_SPACING

        drawFixedAxisLineChartCard(
            context,
            canvas, context.getString(R.string.gamebar_cpu_temp_degrees_c), listOf(Series(context.getString(R.string.gamebar_temp), p.cpuTempCyan, cpuTemp)),
            y, 0f, (((cpuTemp.maxOrNull() ?: 0f) / 10f).toInt() + 1).coerceAtLeast(4) * 10f, 10f, "°C", p,
            fillUnderFirstSeries = true
        )
        y += CHART_CARD_HEIGHT + CARD_SPACING

        drawGpuDualAxisChartCard(context, canvas, context.getString(R.string.gamebar_gpu_frequency_mhz), context.getString(R.string.gamebar_usage_percent), gpuFreq, gpuUsage, y, p)
        y += CHART_CARD_HEIGHT + CARD_SPACING

        drawFixedAxisLineChartCard(
            context,
            canvas, context.getString(R.string.gamebar_gpu_temp_degrees_c), listOf(Series(context.getString(R.string.gamebar_temp), p.gpuTempPink, gpuTemp)),
            y, 0f, (((gpuTemp.maxOrNull() ?: 0f) / 10f).toInt() + 1).coerceAtLeast(4) * 10f, 10f, "°C", p,
            fillUnderFirstSeries = true
        )
        y += CHART_CARD_HEIGHT + CARD_SPACING

        drawFixedAxisLineChartCard(
            context,
            canvas, context.getString(R.string.gamebar_ram_usage_mb), listOf(Series(context.getString(R.string.gamebar_ram_usage), p.ramUsageYellow, ramUsage)),
            y, 0f, (((ramUsage.maxOrNull() ?: 0f) / 512f).toInt() + 1).coerceAtLeast(4) * 512f, 512f, "MB", p,
            fillUnderFirstSeries = true, fillGradientColors = intArrayOf(0x80FFC107.toInt(), 0x10FFC107.toInt())
        )
        y += CHART_CARD_HEIGHT + CARD_SPACING

        drawFixedAxisLineChartCard(
            context,
            canvas, context.getString(R.string.gamebar_ram_frequency_mhz), listOf(Series(context.getString(R.string.gamebar_ram_freq), p.cyan, ramFreq)),
            y, 0f, (((ramFreq.maxOrNull() ?: 0f) / 200f).toInt() + 1).coerceAtLeast(4) * 200f, 200f, "MHz", p
        )
        y += CHART_CARD_HEIGHT + CARD_SPACING

        drawFixedAxisLineChartCard(
            context,
            canvas, context.getString(R.string.gamebar_ram_temp_degrees_c), listOf(Series(context.getString(R.string.gamebar_ram_temp), p.orange, ramTemp)),
            y, 0f, (((ramTemp.maxOrNull() ?: 0f) / 10f).toInt() + 1).coerceAtLeast(4) * 10f, 10f, "°C", p,
            fillUnderFirstSeries = true
        )
        y += CHART_CARD_HEIGHT + CARD_SPACING

        if (power.isNotEmpty()) {
            drawPowerCapacityChartCard(context, canvas, context.getString(R.string.gamebar_power_w), context.getString(R.string.gamebar_capacity_percent_axis), power, capacity, y, p)
        } else {
            drawFixedAxisLineChartCard(
            context,
                canvas, context.getString(R.string.gamebar_battery_level_percent), listOf(Series(context.getString(R.string.gamebar_capacity_percent_legend), p.orange, capacity)),
                y, 0f, 100f, 10f, "%", p,
                fillUnderFirstSeries = true
            )
        }
        return bitmap
    }

    private data class StatEntry(
        val label: String,
        val value: String,
        val color: Int,
    )

    private data class StatSection(
        val title: String,
        val rows: List<StatEntry>,
    )

    private fun generateStatsImage(context: Context, appName: String, analytics: LogAnalytics): Bitmap {
        val dark = isSystemDark(context)
        val p = palette(dark)
        val notice = createFpsLowNotice(context, analytics, p)
        val noticeHeight = notice?.let { it.height + 24f } ?: 0f
        val sections = buildDetailedStatsSections(context, analytics, p)
        val sectionHeight = 56f
        val titleHeight = 36f
        val sectionPadding = 20f
        val totalRows = sections.sumOf { it.rows.size }
        val totalHeight = (PADDING + 200f + noticeHeight + (sections.size * (titleHeight + sectionPadding)) + (totalRows * sectionHeight) + 120f).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(p.bg)

        var y = PADDING + 20f
        y = drawHeader(context, canvas, appName, analytics, y, p)
        y = drawFpsLowNotice(canvas, notice, y)

        val cardRect = RectF(PADDING, y, WIDTH - PADDING, totalHeight - PADDING)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.card }
        canvas.drawRoundRect(cardRect, 30f, 30f, cardPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.sub
            textSize = 23f
            typeface = Typeface.DEFAULT
            textAlign = Paint.Align.LEFT
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.sub
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }

        var rowY = y + 46f
        sections.forEach { section ->
            canvas.drawText(section.title, PADDING + 24f, rowY, sectionPaint)
            rowY += 30f
            section.rows.forEach { row ->
                canvas.drawText(row.label, PADDING + 24f, rowY + 18f, labelPaint)
                valuePaint.color = row.color
                canvas.drawText(row.value, WIDTH - PADDING - 24f, rowY + 18f, valuePaint)
                rowY += sectionHeight
            }
            rowY += sectionPadding
        }

        return bitmap
    }

    private fun buildDetailedStatsSections(context: Context, analytics: LogAnalytics, p: Palette): List<StatSection> {
        val fps = analytics.fpsTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val fpsSorted = fps.sorted()
        val low5 = averageSlowestPercent(fpsSorted, 0.05f)
        val frame = analytics.frameTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val frameSortedDesc = frame.sortedDescending()
        val frameVariance = variance(frame)
        val frameStd = sqrt(frameVariance.toDouble()).toFloat()

        val cpuUsage = analytics.cpuUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val cpuTemp = analytics.cpuTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val batteryTemp = analytics.batteryTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val gpuUsage = analytics.gpuUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val gpuFreq = analytics.gpuClockTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val gpuTemp = analytics.gpuTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val ram = analytics.ramUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val power = analytics.powerTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
        val battery = analytics.batteryLevelTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }

        val gpuMax = gpuFreq.maxOrNull() ?: 0f
        val gpuMaxHit = if (gpuFreq.isNotEmpty() && gpuMax > 0f) (gpuFreq.count { it >= gpuMax }.toFloat() / gpuFreq.size) * 100f else 0f
        val hours = sessionHours(analytics)
        val drop = batteryDropPercent(battery)
        val drainRate = if (hours > 0f) drop / hours else 0f
        val totalWh = totalPowerWh(analytics)
        val clusterRows = buildClusterFreqRows(context, analytics.cpuClockTimeData)

        return listOf(
            StatSection(
                context.getString(R.string.gamebar_fps_metrics),
                listOf(
                    StatEntry(context.getString(R.string.gamebar_avg_fps), formatValue(analytics.fpsStats.avgFps.toFloat()), toneFps(analytics.fpsStats.avgFps.toFloat())),
                    StatEntry(context.getString(R.string.gamebar_min_fps), formatValue(analytics.fpsStats.minFps.toFloat()), toneFps(analytics.fpsStats.minFps.toFloat())),
                    StatEntry(context.getString(R.string.gamebar_max_fps), formatValue(analytics.fpsStats.maxFps.toFloat()), p.blue),
                    StatEntry(context.getString(R.string.gamebar_sample_1_percent_low_fps), formatValue(analytics.fpsStats.fps1PercentLow.toFloat()), toneFps(analytics.fpsStats.fps1PercentLow.toFloat())),
                    StatEntry(context.getString(R.string.gamebar_sample_0_1_percent_low_fps), formatValue(analytics.fpsStats.fps0_1PercentLow.toFloat()), toneFps(analytics.fpsStats.fps0_1PercentLow.toFloat())),
                    StatEntry(context.getString(R.string.gamebar_5_percent_low_fps), formatValue(low5), toneFps(low5)),
                    StatEntry(context.getString(R.string.gamebar_fps_variance), formatValue(analytics.fpsStats.variance.toFloat()), p.blue),
                    StatEntry(context.getString(R.string.gamebar_fps_std_deviation), formatValue(analytics.fpsStats.standardDeviation.toFloat()), p.blue),
                    StatEntry(context.getString(R.string.gamebar_smoothness), "${formatValue(analytics.fpsStats.smoothnessPercentage.toFloat())}%", toneSmooth(analytics.fpsStats.smoothnessPercentage.toFloat())),
                )
            ),
            StatSection(
                context.getString(R.string.gamebar_frame_interval_section),
                listOf(
                    StatEntry(context.getString(R.string.gamebar_avg_sample_interval), formatValue(avg(frame)), toneFrame(avg(frame))),
                    StatEntry(context.getString(R.string.gamebar_1_percent_high_sample_interval), formatValue(topPercent(frameSortedDesc, 0.01f)), toneFrame(topPercent(frameSortedDesc, 0.01f))),
                    StatEntry(context.getString(R.string.gamebar_0_1_percent_high_sample_interval), formatValue(topPercent(frameSortedDesc, 0.001f)), toneFrame(topPercent(frameSortedDesc, 0.001f))),
                    StatEntry(context.getString(R.string.gamebar_sample_interval_variance), formatValue(frameVariance), p.blue),
                    StatEntry(context.getString(R.string.gamebar_sample_interval_std_deviation), formatValue(frameStd), p.blue),
                )
            ),
            StatSection(
                context.getString(R.string.gamebar_cpu_metrics),
                buildList {
                    add(StatEntry(context.getString(R.string.gamebar_total_cpu_usage_percent), rangeTriple(context, cpuUsage), toneCpu(avg(cpuUsage))))
                    addAll(clusterRows)
                    add(StatEntry(context.getString(R.string.gamebar_cpu_temperature_degrees_c), rangeTriple(context, cpuTemp), toneTemp(avg(cpuTemp))))
                    add(StatEntry(context.getString(R.string.gamebar_device_temp_battery_degrees_c), rangeTriple(context, batteryTemp), toneTemp(avg(batteryTemp))))
                }
            ),
            StatSection(
                context.getString(R.string.gamebar_gpu_metrics),
                listOf(
                    StatEntry(context.getString(R.string.gamebar_gpu_usage_percent), rangeTriple(context, gpuUsage), toneCpu(avg(gpuUsage))),
                    StatEntry(context.getString(R.string.gamebar_gpu_frequency_mhz), rangeTriple(context, gpuFreq), p.blue),
                    StatEntry(context.getString(R.string.gamebar_samples_at_session_peak), "${formatValue(gpuMaxHit)}%", p.blue),
                    StatEntry(context.getString(R.string.gamebar_gpu_temperature_degrees_c), rangeTriple(context, gpuTemp), toneTemp(avg(gpuTemp))),
                )
            ),
            StatSection(
                context.getString(R.string.gamebar_ram_memory_metrics),
                listOf(
                    StatEntry(context.getString(R.string.gamebar_ram_usage_mb), rangeTriple(context, ram), p.blue),
                )
            ),
            StatSection(
                context.getString(R.string.gamebar_power_metrics),
                listOf(
                    StatEntry(context.getString(R.string.gamebar_total_power_consumption), "${formatValue(totalWh)} Wh", p.blue),
                    StatEntry(context.getString(R.string.gamebar_total_battery_percent_dropped), "${formatValue(drop)}%", if (drop < 3f) Color.parseColor("#3FB950") else if (drop < 8f) Color.parseColor("#FFB347") else Color.parseColor("#FF6B6B")),
                    StatEntry(context.getString(R.string.gamebar_average_power_consumption), "${formatValue(analytics.powerStats.avgPower.toFloat())} W", if (analytics.powerStats.avgPower < 3.0) Color.parseColor("#3FB950") else if (analytics.powerStats.avgPower < 6.0) Color.parseColor("#FFB347") else Color.parseColor("#FF6B6B")),
                    StatEntry(context.getString(R.string.gamebar_battery_drain_rate), "${formatValue(drainRate)} %/h", if (drainRate < 5f) Color.parseColor("#3FB950") else if (drainRate < 12f) Color.parseColor("#FFB347") else Color.parseColor("#FF6B6B")),
                )
            )
        )
    }

    private fun createFpsLowNotice(
        context: Context, analytics: LogAnalytics, p: Palette
    ): StaticLayout? {
        val text = fpsLowSampleNotice(context, analytics) ?: return null
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.text
            textSize = 24f
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint,
            (WIDTH - PADDING * 2).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()
    }

    private fun drawFpsLowNotice(
        canvas: Canvas, notice: StaticLayout?, startY: Float
    ): Float {
        if (notice == null) return startY
        canvas.save()
        canvas.translate(PADDING, startY)
        notice.draw(canvas)
        canvas.restore()
        return startY + notice.height + 24f
    }

    private fun drawHeader(context: Context, canvas: Canvas, appName: String, analytics: LogAnalytics, startY: Float, p: Palette): Float {
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.text
            textSize = 50f
            typeface = Typeface.DEFAULT_BOLD
        }
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.sub
            textSize = 30f
            typeface = Typeface.DEFAULT
        }
        var y = startY + 36f
        canvas.drawText(appName, PADDING, y, title)
        y += 50f
        if (analytics.resolution != "Unknown") {
            val resText = context.getString(R.string.gamebar_res, analytics.resolution)
            val resWidth = sub.measureText(resText)
            canvas.drawText(resText, WIDTH - PADDING - resWidth, y, sub)
        }
        canvas.drawText("${analytics.sessionDate} • ${analytics.sessionDuration}", PADDING, y, sub)
        return y + 40f
    }

    private fun drawSummary(context: Context, canvas: Canvas, analytics: LogAnalytics, startY: Float, p: Palette) {
        val rect = RectF(PADDING, startY, WIDTH - PADDING, startY + 300f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.card }
        canvas.drawRoundRect(rect, 30f, 30f, paint)

        val maxTemp = max(analytics.cpuStats.maxTemp.toFloat(), analytics.gpuStats.maxTemp.toFloat())
        val fpsValues = analytics.fpsTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }.sorted()
        val low5 = averageSlowestPercent(fpsValues, 0.05f)
        val items = listOf(
            Triple(context.getString(R.string.gamebar_max), formatValue(analytics.fpsStats.maxFps.toFloat()), context.getString(R.string.gamebar_fps)),
            Triple(context.getString(R.string.gamebar_min), formatValue(analytics.fpsStats.minFps.toFloat()), context.getString(R.string.gamebar_fps)),
            Triple(context.getString(R.string.gamebar_average), formatValue(analytics.fpsStats.avgFps.toFloat()), context.getString(R.string.gamebar_fps)),
            Triple(context.getString(R.string.gamebar_sample_1_percent_low), formatValue(analytics.fpsStats.fps1PercentLow.toFloat()), context.getString(R.string.gamebar_fps)),
            Triple(context.getString(R.string.gamebar_sample_0_1_percent_low), formatValue(analytics.fpsStats.fps0_1PercentLow.toFloat()), context.getString(R.string.gamebar_fps)),
            Triple(context.getString(R.string.gamebar_5_percent_low), formatValue(low5), context.getString(R.string.gamebar_fps)),
            Triple(context.getString(R.string.gamebar_max), formatValue(maxTemp), context.getString(R.string.gamebar_temperature)),
            Triple(context.getString(R.string.gamebar_average), formatValue(analytics.powerStats.avgPower.toFloat()), context.getString(R.string.gamebar_power_watt)),
        )
        val colW = rect.width() / 4f
        var rowY = rect.top + 56f
        items.chunked(4).forEach { row ->
            row.forEachIndexed { index, (label, value, unit) ->
                val x = rect.left + (index * colW) + colW / 2f
                paint.color = p.sub
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = 24f
                paint.typeface = Typeface.DEFAULT
                canvas.drawText(label, x, rowY, paint)
                paint.color = p.text
                paint.textSize = 42f
                paint.typeface = Typeface.DEFAULT_BOLD
                canvas.drawText(value, x, rowY + 48f, paint)
                paint.color = p.sub
                paint.textSize = 22f
                paint.typeface = Typeface.DEFAULT
                canvas.drawText(unit, x, rowY + 84f, paint)
            }
            rowY += 138f
        }
    }

    private fun drawCardBackground(canvas: Canvas, title: String, rightTitle: String?, startY: Float, p: Palette) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.card }
        val rect = RectF(PADDING, startY, WIDTH - PADDING, startY + CHART_CARD_HEIGHT)
        canvas.drawRoundRect(rect, 30f, 30f, paint)

        paint.color = p.sub
        paint.textSize = 32f
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(title, PADDING + CARD_PADDING, startY + 50f, paint)
        if (!rightTitle.isNullOrBlank()) {
            paint.textSize = 24f
            paint.typeface = Typeface.DEFAULT
            val w = paint.measureText(rightTitle)
            canvas.drawText(rightTitle, WIDTH - PADDING - CARD_PADDING - w, startY + 45f, paint)
        }
    }

    private fun drawLegend(canvas: Canvas, series: List<Series>, startY: Float, p: Palette) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var x = PADDING + CARD_PADDING
        val y = startY + CHART_HEIGHT + 220f
        series.forEach { s ->
            paint.color = s.color
            paint.style = Paint.Style.FILL
            canvas.drawCircle(x + 10f, y - 8f, 8f, paint)
            paint.color = p.sub
            paint.textSize = 24f
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText(s.label, x + 30f, y, paint)
            x += paint.measureText(s.label) + 60f
        }
    }

    private fun drawFooter(context: Context, canvas: Canvas, series: List<Series>, startY: Float, unit: String, p: Palette) {
        val values = series.flatMap { it.values }.filterNotNull()
        val maxText = if (values.isEmpty()) "--" else formatValue(values.maxOrNull() ?: 0f) + unit
        val minText = if (values.isEmpty()) "--" else formatValue(values.minOrNull() ?: 0f) + unit
        val avgText = if (values.isEmpty()) "--" else formatValue(values.average().toFloat()) + unit
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.sub
            textSize = 28f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }
        val colW = (WIDTH - 2 * PADDING) / 3f
        val y = startY + CHART_HEIGHT + 280f
        canvas.drawText(context.getString(R.string.gamebar_chart_max_value, maxText), PADDING + colW / 2f, y, paint)
        canvas.drawText(context.getString(R.string.gamebar_chart_min_value, minText), PADDING + colW * 1.5f, y, paint)
        canvas.drawText(context.getString(R.string.gamebar_chart_avg_value, avgText), PADDING + colW * 2.5f, y, paint)
    }

    private fun drawFixedAxisLineChartCard(
        context: Context,
        canvas: Canvas,
        title: String,
        series: List<Series>,
        startY: Float,
        yMin: Float,
        yMax: Float,
        yStep: Float,
        unit: String,
        p: Palette,
        fillUnderFirstSeries: Boolean = false,
        fillGradientColors: IntArray? = null,
    ) {
        drawCardBackground(canvas, title, null, startY, p)
        val plotLeft = PADDING + CARD_PADDING + 44f
        val plotRight = WIDTH - PADDING - CARD_PADDING - 16f
        val plotTop = startY + 130f
        val plotBottom = plotTop + CHART_HEIGHT
        val plotWidth = plotRight - plotLeft
        val range = (yMax - yMin).coerceAtLeast(1f)
        val dash = DashPathEffect(floatArrayOf(8f, 8f), 0f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        val steps = ((yMax - yMin) / yStep).toInt().coerceAtLeast(1)
        for (i in 0..steps) {
            val y = plotTop + CHART_HEIGHT * i / steps
            paint.color = p.grid
            paint.pathEffect = dash
            canvas.drawLine(plotLeft, y, plotRight, y, paint)
            paint.pathEffect = null
            paint.color = p.label
            paint.style = Paint.Style.FILL
            paint.textSize = 22f
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(formatAxis(yMax - yStep * i), plotLeft - 10f, y - 6f, paint)
            paint.style = Paint.Style.STROKE
        }

        val samples = series.maxOfOrNull { it.values.size } ?: 0
        val xSteps = 4
        for (i in 0..xSteps) {
            val x = plotLeft + plotWidth * i / xSteps
            paint.color = p.grid
            paint.pathEffect = dash
            canvas.drawLine(x, plotTop, x, plotBottom, paint)
            paint.pathEffect = null
            paint.color = p.label
            paint.style = Paint.Style.FILL
            paint.textSize = 22f
            paint.textAlign = when (i) {
                0 -> Paint.Align.LEFT
                xSteps -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            canvas.drawText(formatTimeLabel(i, xSteps, series.maxOfOrNull { ChartTimeline.duration(it.values) } ?: 0L), x, plotBottom + 30f, paint)
            paint.style = Paint.Style.STROKE
        }

        series.forEachIndexed { seriesIndex, s ->
            val values = s.values
            if (values.size <= 1) return@forEachIndexed
            val path = Path()
            val fillPath = Path()
            var started = false
            values.forEachIndexed { index, value ->
                val v = value ?: return@forEachIndexed
                val x = plotLeft + plotWidth * ChartTimeline.fraction(values, index)
                val y = plotBottom - ((v.coerceIn(yMin, yMax) - yMin) / range) * CHART_HEIGHT
                if (!started) {
                    path.moveTo(x, y)
                    if (fillUnderFirstSeries && seriesIndex == 0) {
                        fillPath.moveTo(x, plotBottom)
                        fillPath.lineTo(x, y)
                    }
                    started = true
                } else {
                    path.lineTo(x, y)
                    if (fillUnderFirstSeries && seriesIndex == 0) {
                        fillPath.lineTo(x, y)
                    }
                }
            }
            if (started) {
                if (fillUnderFirstSeries && seriesIndex == 0) {
                    fillPath.lineTo(plotLeft + plotWidth, plotBottom)
                    fillPath.close()
                    val gradientColors = fillGradientColors ?: intArrayOf(
                        (s.color and 0x00FFFFFF) or (115 shl 24),
                        (s.color and 0x00FFFFFF) or (20 shl 24)
                    )
                    paint.style = Paint.Style.FILL
                    paint.shader = android.graphics.LinearGradient(
                        0f, plotTop, 0f, plotBottom,
                        gradientColors, null, android.graphics.Shader.TileMode.CLAMP
                    )
                    canvas.drawPath(fillPath, paint)
                    paint.shader = null
                }
                paint.color = s.color
                paint.strokeWidth = 3f
                paint.style = Paint.Style.STROKE
                canvas.drawPath(path, paint)
            }
        }
        drawLegend(canvas, series, startY, p)
        drawFooter(context, canvas, series, startY, unit, p)
    }

    private fun drawAreaChartCard(
        context: Context,
        canvas: Canvas,
        title: String,
        values: List<Float>,
        startY: Float,
        p: Palette,
    ) {
        drawCardBackground(canvas, title, null, startY, p)
        val plotLeft = PADDING + CARD_PADDING + 44f
        val plotRight = WIDTH - PADDING - CARD_PADDING - 16f
        val plotTop = startY + 130f
        val plotBottom = plotTop + CHART_HEIGHT
        val plotWidth = plotRight - plotLeft
        val v = if (values.isEmpty()) listOf(0f) else values
        val maxY = (v.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val dash = DashPathEffect(floatArrayOf(8f, 8f), 0f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        val steps = 6
        for (i in 0..steps) {
            val y = plotTop + CHART_HEIGHT * i / steps
            paint.color = p.grid
            paint.pathEffect = dash
            canvas.drawLine(plotLeft, y, plotRight, y, paint)
            paint.pathEffect = null
            paint.color = p.label
            paint.style = Paint.Style.FILL
            paint.textSize = 22f
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(formatAxis(maxY - (maxY * i / steps)), plotLeft - 10f, y - 6f, paint)
            paint.style = Paint.Style.STROKE
        }

        val xSteps = 4
        for (i in 0..xSteps) {
            val x = plotLeft + plotWidth * i / xSteps
            paint.color = p.grid
            paint.pathEffect = dash
            canvas.drawLine(x, plotTop, x, plotBottom, paint)
            paint.pathEffect = null
            paint.color = p.label
            paint.style = Paint.Style.FILL
            paint.textSize = 22f
            paint.textAlign = when (i) {
                0 -> Paint.Align.LEFT
                xSteps -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            canvas.drawText(formatTimeLabel(i, xSteps, ChartTimeline.duration(v)), x, plotBottom + 30f, paint)
            paint.style = Paint.Style.STROKE
        }

        val line = Path()
        val fill = Path()
        v.forEachIndexed { index, value ->
            val x = plotLeft + plotWidth * ChartTimeline.fraction(v, index)
            val y = plotBottom - (value / maxY) * CHART_HEIGHT
            if (index == 0) {
                line.moveTo(x, y)
                fill.moveTo(x, plotBottom)
                fill.lineTo(x, y)
            } else {
                line.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(plotLeft + plotWidth, plotBottom)
        fill.close()
        paint.style = Paint.Style.FILL
        paint.color = p.blue
        paint.alpha = 90
        canvas.drawPath(fill, paint)
        paint.style = Paint.Style.STROKE
        paint.color = p.blue
        paint.alpha = 255
        paint.strokeWidth = 3f
        canvas.drawPath(line, paint)

        drawFooter(context, canvas, listOf(Series(context.getString(R.string.gamebar_frame_time), p.blue, values)), startY, "ms", p)
    }

    private fun drawGpuDualAxisChartCard(
        context: Context,
        canvas: Canvas,
        title: String,
        rightTitle: String,
        freq: List<Float>,
        usage: List<Float>,
        startY: Float,
        p: Palette,
    ) {
        drawCardBackground(canvas, title, rightTitle, startY, p)
        val plotLeft = PADDING + CARD_PADDING + 70f
        val plotRight = WIDTH - PADDING - CARD_PADDING - 58f
        val plotTop = startY + 130f
        val plotBottom = plotTop + CHART_HEIGHT
        val plotWidth = plotRight - plotLeft
        val dash = DashPathEffect(floatArrayOf(8f, 8f), 0f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val f = if (freq.isEmpty()) listOf(0f) else freq
        val u = if (usage.isEmpty()) listOf(0f) else usage
        val freqUpper = ((f.maxOrNull() ?: 0f) / 100f).toInt().plus(1).coerceAtLeast(1) * 100f
        val usageSteps = listOf(0f, 50f, 75f, 90f, 100f)
        val steps = 5

        for (i in 0..steps) {
            val y = plotTop + CHART_HEIGHT * i / steps
            paint.color = p.grid
            paint.pathEffect = dash
            canvas.drawLine(plotLeft, y, plotRight, y, paint)
            paint.pathEffect = null
            paint.color = p.blue
            paint.style = Paint.Style.FILL
            paint.textSize = 22f
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(formatAxis(freqUpper - (freqUpper * i / steps)), plotLeft - 10f, y - 6f, paint)
            paint.style = Paint.Style.STROKE
        }

        usageSteps.forEach { value ->
            val y = plotBottom - (value / 100f) * CHART_HEIGHT
            paint.color = p.orange
            paint.style = Paint.Style.FILL
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 22f
            canvas.drawText(formatAxis(value), plotRight + 8f, y - 6f, paint)
            paint.style = Paint.Style.STROKE
        }

        val xSteps = 4
        for (i in 0..xSteps) {
            val x = plotLeft + plotWidth * i / xSteps
            paint.color = p.grid
            paint.pathEffect = dash
            canvas.drawLine(x, plotTop, x, plotBottom, paint)
            paint.pathEffect = null
            paint.color = p.label
            paint.style = Paint.Style.FILL
            paint.textSize = 22f
            paint.textAlign = when (i) {
                0 -> Paint.Align.LEFT
                xSteps -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            canvas.drawText(formatTimeLabel(i, xSteps, max(ChartTimeline.duration(f), ChartTimeline.duration(u))), x, plotBottom + 30f, paint)
            paint.style = Paint.Style.STROKE
        }

        if (f.size > 1) {
            val path = Path()
            f.forEachIndexed { index, value ->
                val x = plotLeft + plotWidth * ChartTimeline.fraction(f, index)
                val y = plotBottom - (value / freqUpper).coerceIn(0f, 1f) * CHART_HEIGHT
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            paint.color = p.blue
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            canvas.drawPath(path, paint)
        }

        if (u.size > 1) {
            val path = Path()
            u.forEachIndexed { index, value ->
                val x = plotLeft + plotWidth * ChartTimeline.fraction(u, index)
                val y = plotBottom - (value.coerceIn(0f, 100f) / 100f) * CHART_HEIGHT
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            paint.color = p.orange
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            canvas.drawPath(path, paint)
        }

        drawLegend(
            canvas,
            listOf(Series(context.getString(R.string.gamebar_frequency_mhz), p.blue, emptyList()), Series(context.getString(R.string.gamebar_usage_percent), p.orange, emptyList())),
            startY,
            p
        )
        drawFooter(context, canvas, listOf(Series(context.getString(R.string.gamebar_frequency), p.blue, freq)), startY, "MHz", p)
    }

    private fun drawPowerCapacityChartCard(
        context: Context,
        canvas: Canvas,
        title: String,
        rightTitle: String,
        power: List<Float>,
        capacity: List<Float>,
        startY: Float,
        p: Palette,
    ) {
        drawCardBackground(canvas, title, rightTitle, startY, p)
        val plotLeft = PADDING + CARD_PADDING + 70f
        val plotRight = WIDTH - PADDING - CARD_PADDING - 58f
        val plotTop = startY + 130f
        val plotBottom = plotTop + CHART_HEIGHT
        val plotWidth = plotRight - plotLeft
        val dash = DashPathEffect(floatArrayOf(8f, 8f), 0f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val pwr = if (power.isEmpty()) listOf(0f) else power
        val cap = if (capacity.isEmpty()) listOf(0f) else capacity
        val powerUpper = ceil((pwr.maxOrNull() ?: 1f).toDouble()).toFloat().coerceAtLeast(1f)
        val steps = 5
        val capSteps = listOf(0f, 20f, 40f, 60f, 80f, 100f)

        for (i in 0..steps) {
            val y = plotTop + CHART_HEIGHT * i / steps
            paint.color = p.grid
            paint.pathEffect = dash
            canvas.drawLine(plotLeft, y, plotRight, y, paint)
            paint.pathEffect = null
            paint.color = p.blue
            paint.style = Paint.Style.FILL
            paint.textSize = 22f
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(formatAxis(powerUpper - (powerUpper * i / steps)), plotLeft - 10f, y - 6f, paint)
            paint.style = Paint.Style.STROKE
        }

        capSteps.forEach { value ->
            val y = plotBottom - (value / 100f) * CHART_HEIGHT
            paint.color = p.orange
            paint.style = Paint.Style.FILL
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 22f
            canvas.drawText(formatAxis(value), plotRight + 8f, y - 6f, paint)
            paint.style = Paint.Style.STROKE
        }

        val xSteps = 4
        for (i in 0..xSteps) {
            val x = plotLeft + plotWidth * i / xSteps
            paint.color = p.grid
            paint.pathEffect = dash
            canvas.drawLine(x, plotTop, x, plotBottom, paint)
            paint.pathEffect = null
            paint.color = p.label
            paint.style = Paint.Style.FILL
            paint.textSize = 22f
            paint.textAlign = when (i) {
                0 -> Paint.Align.LEFT
                xSteps -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            canvas.drawText(formatTimeLabel(i, xSteps, max(ChartTimeline.duration(pwr), ChartTimeline.duration(cap))), x, plotBottom + 30f, paint)
            paint.style = Paint.Style.STROKE
        }

        if (pwr.size > 1) {
            val path = Path()
            pwr.forEachIndexed { index, value ->
                val x = plotLeft + plotWidth * ChartTimeline.fraction(pwr, index)
                val y = plotBottom - (value / powerUpper).coerceIn(0f, 1f) * CHART_HEIGHT
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            paint.color = p.blue
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            canvas.drawPath(path, paint)
        }

        if (cap.size > 1) {
            val path = Path()
            cap.forEachIndexed { index, value ->
                val x = plotLeft + plotWidth * ChartTimeline.fraction(cap, index)
                val y = plotBottom - (value.coerceIn(0f, 100f) / 100f) * CHART_HEIGHT
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            paint.color = p.orange
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            canvas.drawPath(path, paint)
        }

        drawLegend(
            canvas,
            listOf(Series(context.getString(R.string.gamebar_power_w), p.blue, emptyList()), Series(context.getString(R.string.gamebar_capacity_percent_legend), p.orange, emptyList())),
            startY,
            p
        )
        drawFooter(context, canvas, listOf(Series(context.getString(R.string.gamebar_power), p.blue, power)), startY, "W", p)
    }

    private fun buildCpuClusterSeries(
        context: Context,
        cpuClockTimeData: Map<Int, List<Pair<Long, Double>>>,
        dark: Boolean,
        durationMs: Long,
    ): List<Series> {
        val groups = CpuClusterDetermination.resolveClusters(cpuClockTimeData)
        return groups.mapIndexed { index, cores ->
            Series(
                label = context.getString(R.string.gamebar_cluster_cores, index + 1, cores.joinToString(" ")),
                color = cpuClusterColor(index, dark),
                values = ChartTimeline.merge(cores, cpuClockTimeData, durationMs),
            )
        }
    }

    private fun mergeCoreSeries(
        cores: List<Int>,
        cpuClockTimeData: Map<Int, List<Pair<Long, Double>>>,
    ): List<Float?> {

        return ChartTimeline.merge(cores, cpuClockTimeData)
    }

    private fun cpuClusterColor(index: Int, dark: Boolean): Int {
        return if (dark) {
            when (index % 4) {
                0 -> Color.parseColor("#8774E7")
                1 -> Color.parseColor("#08D2D4")
                2 -> Color.parseColor("#FF8626")
                else -> Color.parseColor("#A78BFA")
            }
        } else {
            when (index % 4) {
                0 -> Color.parseColor("#5B21B6")
                1 -> Color.parseColor("#007A99")
                2 -> Color.parseColor("#B54D00")
                else -> Color.parseColor("#4338CA")
            }
        }
    }

    private fun averageSlowestPercent(values: List<Float>, percent: Float): Float {
        if (values.isEmpty()) return 0f
        val count = (values.size * percent).toInt().coerceAtLeast(1)
        return values.take(count).average().toFloat()
    }

    private fun variance(values: List<Float>): Float {
        if (values.size <= 1) return 0f
        val avg = values.average().toFloat()
        return values.sumOf { ((it - avg) * (it - avg)).toDouble() }.toFloat() / values.size
    }

    private fun topPercent(sortedDesc: List<Float>, percent: Float): Float {
        if (sortedDesc.isEmpty()) return 0f
        val count = (sortedDesc.size * percent).toInt().coerceAtLeast(1)
        return sortedDesc.take(count).average().toFloat()
    }

    private fun avg(values: List<Float>): Float = if (values.isEmpty()) 0f else values.average().toFloat()

    private fun rangeTriple(context: Context, values: List<Float>): String {
        if (values.isEmpty()) return "--"
        val max = values.maxOrNull() ?: 0f
        val min = values.minOrNull() ?: 0f
        val avg = avg(values)
        return context.getString(R.string.gamebar_max_min_avg, formatValue(max), formatValue(min), formatValue(avg))
    }

    private fun buildClusterFreqRows(context: Context, cpuClockTimeData: Map<Int, List<Pair<Long, Double>>>): List<StatEntry> {
        if (cpuClockTimeData.isEmpty()) return listOf(StatEntry(context.getString(R.string.gamebar_per_cluster_metrics), "N/A", Color.parseColor("#58A6FF")))
        val groups = CpuClusterDetermination.resolveClusters(cpuClockTimeData)
        val labels = listOf(context.getString(R.string.gamebar_little), context.getString(R.string.gamebar_mid), context.getString(R.string.gamebar_big))
        return groups.mapIndexed { index, cores ->
            val merged = mergeCoreSeries(cores, cpuClockTimeData).mapNotNull { it }.filter { it > 0f }
            if (merged.isEmpty()) {
                StatEntry("${labels.getOrElse(index) { context.getString(R.string.gamebar_cluster_number, index + 1) }}", "N/A", Color.parseColor("#58A6FF"))
            } else {
                val avg = avg(merged)
                val max = merged.maxOrNull() ?: 0f
                StatEntry(
                    context.getString(R.string.gamebar_avg_observed_peak, labels.getOrElse(index) { context.getString(R.string.gamebar_cluster_number, index + 1) }),
                    "${formatValue(avg)} MHz / ${formatValue(max)} MHz",
                    Color.parseColor("#58A6FF")
                )
            }
        }
    }

    private fun sessionHours(analytics: LogAnalytics): Float {
        val maxMs = analytics.fpsTimeData.maxOfOrNull { it.first } ?: 0L
        if (maxMs > 0L) return (maxMs / 1000f) / 3600f
        val parts = analytics.sessionDuration.lowercase(Locale.getDefault())
        val mins = Regex("(\\d+)m").find(parts)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
        val secs = Regex("(\\d+)s").find(parts)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
        return (mins * 60f + secs) / 3600f
    }

    private fun batteryDropPercent(levels: List<Float>): Float {
        if (levels.size < 2) return 0f
        return (levels.first() - levels.last()).coerceAtLeast(0f)
    }

    private fun totalPowerWh(analytics: LogAnalytics): Float {
        val data = analytics.powerTimeData
        if (data.isEmpty()) return 0f
        if (data.size == 1) return data.first().second.toFloat() / 3600f
        var wh = 0f
        for (i in 1 until data.size) {
            val prev = data[i - 1]
            val cur = data[i]
            val dtHours = ((cur.first - prev.first).coerceAtLeast(0L) / 1000f) / 3600f
            val avgW = ((prev.second + cur.second) / 2.0).toFloat()
            wh += avgW * dtHours
        }
        return wh
    }

    private fun toneFps(value: Float): Int =
        if (value >= 55f) Color.parseColor("#3FB950") else if (value >= 35f) Color.parseColor("#FFB347") else Color.parseColor("#FF6B6B")

    private fun toneSmooth(value: Float): Int =
        if (value >= 95f) Color.parseColor("#3FB950") else if (value >= 80f) Color.parseColor("#FFB347") else Color.parseColor("#FF6B6B")

    private fun toneFrame(ms: Float): Int =
        if (ms <= 16.67f) Color.parseColor("#3FB950") else if (ms <= 25f) Color.parseColor("#FFB347") else Color.parseColor("#FF6B6B")

    private fun toneTemp(c: Float): Int =
        if (c < 45f) Color.parseColor("#3FB950") else if (c < 55f) Color.parseColor("#FFB347") else Color.parseColor("#FF6B6B")

    private fun toneCpu(usage: Float): Int =
        if (usage < 55f) Color.parseColor("#3FB950") else if (usage < 80f) Color.parseColor("#FFB347") else Color.parseColor("#FF6B6B")

    private fun formatValue(value: Float): String =
        if (!value.isFinite()) "N/A" else if (value <= 0f) "0.0" else String.format(Locale.getDefault(), "%.1f", value)

    private fun formatAxis(value: Float): String =
        if (value >= 1000f) String.format(Locale.getDefault(), "%.0f", value)
        else String.format(Locale.getDefault(), "%.1f", value)

    private fun formatTimeLabel(index: Int, steps: Int, durationMs: Long): String =
        ChartTimeline.label(index, steps, durationMs)

    private fun buildImageName(appNameRaw: String): String {
        val appName = appNameRaw.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        return "FpsRecord_${appName}_$ts.png"
    }

    private fun isSystemDark(context: Context): Boolean {
        val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun palette(dark: Boolean): Palette {
        return if (dark) {
            Palette(
                bg = Color.parseColor("#000000"),
                card = Color.parseColor("#000000"),
                text = Color.parseColor("#E6EDF3"),
                sub = Color.parseColor("#8B949E"),
                grid = Color.parseColor("#30FFFFFF"),
                label = Color.parseColor("#B3FFFFFF"),
                blue = Color.parseColor("#58A6FF"),
                orange = Color.parseColor("#FF8626"),
                cyan = Color.parseColor("#3FB950"),
                fpsGreen = Color.parseColor("#4CAF50"),
                cpuTempCyan = Color.parseColor("#00BCD4"),
                gpuTempPink = Color.parseColor("#E91E63"),
                ramUsageYellow = Color.parseColor("#FFC107"),
            )
        } else {
            Palette(
                bg = Color.parseColor("#F2F4F7"),
                card = Color.parseColor("#FFFFFF"),
                text = Color.parseColor("#111827"),
                sub = Color.parseColor("#667085"),
                grid = Color.parseColor("#30000000"),
                label = Color.parseColor("#99000000"),
                blue = Color.parseColor("#0969DA"),
                orange = Color.parseColor("#9A6700"),
                cyan = Color.parseColor("#1A7F37"),
                fpsGreen = Color.parseColor("#1B873F"),
                cpuTempCyan = Color.parseColor("#007A99"),
                gpuTempPink = Color.parseColor("#C2185B"),
                ramUsageYellow = Color.parseColor("#B54D00"),
            )
        }
    }
}
