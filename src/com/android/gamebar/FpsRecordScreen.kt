/*
 * SPDX-FileCopyrightText: 2026 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.gamebar

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

private data class FpsSessionItem(
    val packageName: String,
    val appName: String,
    val file: File,
    val dateText: String,
    val avgFps: Float,
    val avgPower: Float,
    val duration: String,
    val resolution: String
)

private enum class SessionDetailTab {
    CHARTS,
    STATS,
}

@Composable
fun FpsRecordScreen(
    onBack: () -> Unit
) {
    var sessions by remember { mutableStateOf<List<FpsSessionItem>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var selectedSession by remember { mutableStateOf<FpsSessionItem?>(null) }
    var selectedAnalytics by remember { mutableStateOf<LogAnalytics?>(null) }
    var loadingAnalytics by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val recordingRevision by PerAppLogManager.getInstance().revision.collectAsState()

    suspend fun refreshSessions() {
        sessions = withContext(Dispatchers.IO) { loadSessions(context.packageManager) }
    }
    LaunchedEffect(recordingRevision) {
        refreshSessions()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    refreshSessions()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (selectedSession != null) {
        if (loadingAnalytics) {
            LaunchedEffect(selectedSession!!.file.absolutePath) {
                selectedAnalytics = withContext(Dispatchers.IO) {
                    PerAppLogReader().analyzeLogFile(selectedSession!!.file.absolutePath)
                }
                loadingAnalytics = false
            }
        }

        FpsRecordDetailScreen(
            session = selectedSession!!,
            analytics = selectedAnalytics,
            loading = loadingAnalytics,
            onBack = {
                selectedSession = null
                selectedAnalytics = null
                loadingAnalytics = false
                scope.launch {
                    refreshSessions()
                }
            }
        )
        return
    }

    val filtered = remember(sessions, query) {
        if (query.isBlank()) {
            sessions
        } else {
            val q = query.trim().lowercase(Locale.getDefault())
            sessions.filter { item ->
                item.appName.lowercase(Locale.getDefault()).contains(q) ||
                    item.packageName.lowercase(Locale.getDefault()).contains(q) ||
                    item.file.name.lowercase(Locale.getDefault()).contains(q)
            }
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.fps_record_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Text(
            text = stringResource(R.string.fps_record_summary),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(context.getString(R.string.gamebar_search_sessions)) }
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.fps_record_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(filtered, key = { it.file.absolutePath }) { session ->
                FpsRecordSessionRow(
                    session = session,
                    onOpen = {
                        selectedSession = session
                        selectedAnalytics = null
                        loadingAnalytics = true
                    },
                    onDelete = {
                        if (session.file.delete()) {
                            descriptionFileFor(session.file).delete()
                            sessions = sessions.filter { it.file.absolutePath != session.file.absolutePath }
                            scope.launch {
                                refreshSessions()
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FpsRecordSessionRow(
    session: FpsSessionItem,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val pm = context.packageManager
    val iconBitmap =
        remember(session.packageName) {
            runCatching { pm.getApplicationIcon(session.packageName).toBitmap() }.getOrNull()
        }

    val avgFps = if (session.avgFps > 0f) formatValue(session.avgFps) else "--"
    val power = if (session.avgPower > 0f) "${formatValue(session.avgPower)}W" else "--"
    val subTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.size(44.dp).background(Color.Transparent, CircleShape),
                    )
                } else {
                    Box(
                        modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = session.appName,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val metaLine =
                        if (session.resolution != "Unknown") {
                            "${session.dateText}   Res: ${session.resolution}"
                        } else {
                            session.dateText
                        }
                    Text(
                        text = metaLine,
                        color = subTextColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = context.getString(R.string.gamebar_power_time, power, session.duration),
                        color = subTextColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val chartColors = rememberChartColors()
                Text(
                    text = context.getString(R.string.gamebar_avg_fps_badge),
                    color = subTextColor,
                    fontSize = 10.sp,
                    maxLines = 1
                )
                Text(
                    text = avgFps,
                    color = chartColors.blue,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun FpsRecordDetailScreen(
    session: FpsSessionItem,
    analytics: LogAnalytics?,
    loading: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    if (loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (analytics == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(context.getString(R.string.gamebar_recording_unreadable))
            androidx.compose.material3.TextButton(onClick = onBack) { Text(context.getString(R.string.gamebar_back_to_recordings)) }
        }
        return
    }

    val dateText = analytics.sessionDate

    val fpsValues = analytics.fpsTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val frameTimeValues = analytics.frameTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val cpuUsageValues = analytics.cpuUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val cpuTempValues = analytics.cpuTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val gpuUsageValues = analytics.gpuUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val gpuClockValues = analytics.gpuClockTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val gpuTempValues = analytics.gpuTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val powerValues = analytics.powerTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val capacityValues = analytics.batteryLevelTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val batteryTempValues = analytics.batteryTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val ramUsageValues = analytics.ramUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val ramSpeedValues = analytics.ramSpeedTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val ramTempValues = analytics.ramTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val timelineDurationMs = analytics.durationMs()
    val appRamUsageValues = analytics.appRamUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val cpuClockSeries = remember(analytics.cpuClockTimeData, isDark, androidx.compose.ui.platform.LocalConfiguration.current) {
        buildCpuClusterSeries(context, analytics.cpuClockTimeData, isDark, analytics.durationMs())
    }

    val subTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    val iconBitmap = remember(session.packageName) {
        runCatching { context.packageManager.getApplicationIcon(session.packageName).toBitmap() }.getOrNull()
    }
    var showShareMenu by remember { mutableStateOf(false) }
    var showSaveMenu by remember { mutableStateOf(false) }
    var selectedDetailTab by remember(session.file.absolutePath) { mutableStateOf(SessionDetailTab.CHARTS) }
    var descriptionText by remember(session.file.absolutePath) { mutableStateOf("") }
    var descriptionLoaded by remember(session.file.absolutePath) { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val createCsvDocumentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch(Dispatchers.IO) {
                val saved = writeFileToUri(context, session.file, uri)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        if (saved) context.getString(R.string.gamebar_session_csv_saved) else context.getString(R.string.gamebar_failed_to_save_csv),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

    LaunchedEffect(session.file.absolutePath) {
        descriptionText = withContext(Dispatchers.IO) { loadSessionDescription(session.file) }
        descriptionLoaded = true
    }
    LaunchedEffect(session.file.absolutePath, descriptionText, descriptionLoaded) {
        if (!descriptionLoaded) return@LaunchedEffect
        delay(400)
        withContext(Dispatchers.IO) {
            saveSessionDescription(session.file, descriptionText)
        }
    }

    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (iconBitmap != null) {
                        Image(
                            bitmap = iconBitmap.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.size(36.dp).background(Color.Transparent, CircleShape),
                        )
                    } else {
                        Box(
                            modifier =
                                Modifier
                                    .size(36.dp)
                                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = session.appName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row {
                    Box {
                        IconButton(onClick = { showShareMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = context.getString(R.string.gamebar_share_options),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        DropdownMenu(
                            expanded = showShareMenu,
                            onDismissRequest = { showShareMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(context.getString(R.string.gamebar_share_session_log_csv)) },
                                onClick = {
                                    showShareMenu = false
                                    shareSessionFile(context, session.file)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(context.getString(R.string.gamebar_share_graphics_charts_png)) },
                                onClick = {
                                    showShareMenu = false
                                    coroutineScope.launch { FpsRecordImageGenerator.generateAndShareChartsImage(context, session.appName, analytics) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(context.getString(R.string.gamebar_share_graphics_stats_png)) },
                                onClick = {
                                    showShareMenu = false
                                    coroutineScope.launch { FpsRecordImageGenerator.generateAndShareStatsImage(context, session.appName, analytics) }
                                }
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { showSaveMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.Save,
                                contentDescription = context.getString(R.string.gamebar_save_options),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        DropdownMenu(
                            expanded = showSaveMenu,
                            onDismissRequest = { showSaveMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(context.getString(R.string.gamebar_save_as_csv)) },
                                onClick = {
                                    showSaveMenu = false
                                    createCsvDocumentLauncher.launch(session.file.name)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(context.getString(R.string.gamebar_save_graphics_charts_png)) },
                                onClick = {
                                    showSaveMenu = false
                                    coroutineScope.launch {
                                    val ok = FpsRecordImageGenerator.saveChartsGraphics(context, session.appName, analytics)
                                    Toast.makeText(
                                        context,
                                        if (ok) context.getString(R.string.gamebar_graphics_saved_to_downloads) else context.getString(R.string.gamebar_failed_to_save_graphics),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(context.getString(R.string.gamebar_save_graphics_stats_png)) },
                                onClick = {
                                    showSaveMenu = false
                                    coroutineScope.launch {
                                    val ok = FpsRecordImageGenerator.saveStatsGraphics(context, session.appName, analytics)
                                    Toast.makeText(
                                        context,
                                        if (ok) context.getString(R.string.gamebar_graphics_saved_to_downloads) else context.getString(R.string.gamebar_failed_to_save_graphics),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                OutlinedTextField(
                    value = descriptionText,
                    onValueChange = { descriptionText = it },
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    minLines = 1,
                    maxLines = 6,
                    placeholder = { Text(context.getString(R.string.gamebar_description)) },
                )
            }
        }

        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(dateText, color = subTextColor, fontSize = 12.sp)
                        if (analytics.resolution != "Unknown") {
                            Text(context.getString(R.string.gamebar_res, analytics.resolution), color = subTextColor, fontSize = 12.sp)
                        }
                    }
                    Text(
                        text = stringResource(R.string.fps_record_stats_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    StatsGrid(analytics = analytics)
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = chartBackgroundColor()),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SessionTabChip(
                        label = context.getString(R.string.gamebar_charts),
                        selected = selectedDetailTab == SessionDetailTab.CHARTS,
                        modifier = Modifier.weight(1f)
                    ) { selectedDetailTab = SessionDetailTab.CHARTS }
                    SessionTabChip(
                        label = context.getString(R.string.gamebar_detailed_stats),
                        selected = selectedDetailTab == SessionDetailTab.STATS,
                        modifier = Modifier.weight(1f)
                    ) { selectedDetailTab = SessionDetailTab.STATS }
                }
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS) item {
            val fpsColor = Color(0xFF4CAF50)
            val fpsMax = fpsValues.maxOrNull() ?: 0f
            val fpsStep = 30f
            val yMax = ((fpsMax / fpsStep).toInt() + 1).coerceAtLeast(2) * fpsStep

            LineChartCard(
                title = context.getString(R.string.gamebar_fps),
                series = listOf(ChartSeries(context.getString(R.string.gamebar_fps), fpsColor, fpsValues)),
                chartContent = {
                    FixedAxisLineChart(
                        series = listOf(ChartSeries(context.getString(R.string.gamebar_fps), fpsColor, fpsValues)),
                        yMin = 0f,
                        yMax = yMax,
                        yStep = fpsStep,
                        xDurationMs = timelineDurationMs,
                        fillUnderFirstSeries = true,
                        fillGradientColors = listOf(
                            Color(0x804CAF50),
                            Color(0x104CAF50),
                        ),
                        modifier = Modifier.fillMaxWidth().height(180.dp),
                    )
                },
                footerStats = ChartFooter(
                    max = fpsMax,
                    min = fpsValues.minOrNull(),
                    avg = avgOrNull(fpsValues),
                    unit = "",
                )
            )
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && batteryTempValues.isNotEmpty()) {
            item {
                val chartColors = rememberChartColors()
                val maxTemp = batteryTempValues.maxOrNull() ?: 0f
                val yMax = (((maxTemp / 10f).toInt() + 1).coerceAtLeast(4) * 10f)
                LineChartCard(
                    title = context.getString(R.string.gamebar_battery_temp_degrees_c),
                    series = listOf(ChartSeries(context.getString(R.string.gamebar_battery_temp), chartColors.orange, batteryTempValues)),
                    chartContent = {
                        FixedAxisLineChart(
                            series = listOf(ChartSeries(context.getString(R.string.gamebar_battery_temp), chartColors.orange, batteryTempValues)),
                            yMin = 0f,
                            yMax = yMax,
                            yStep = 10f,
                            xDurationMs = timelineDurationMs,
                            fillUnderFirstSeries = true,
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                        )
                    },
                    footerStats = ChartFooter(
                        max = maxTemp,
                        min = batteryTempValues.minOrNull(),
                        avg = avgOrNull(batteryTempValues),
                        unit = "°C",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS) item {
            val chartColors = rememberChartColors()
            LineChartCard(
                title = context.getString(R.string.gamebar_estimated_frame_interval_ms),
                series = listOf(ChartSeries(context.getString(R.string.gamebar_frame_time), chartColors.blue, frameTimeValues)),
                chartContent = {
                    AreaChart(
                        values = frameTimeValues,
                        color = chartColors.blue,
                        xDurationMs = timelineDurationMs,
                        modifier = Modifier.fillMaxWidth().height(180.dp),
                    )
                },
                footerStats = ChartFooter(
                    max = frameTimeValues.maxOrNull(),
                    min = frameTimeValues.minOrNull(),
                    avg = avgOrNull(frameTimeValues),
                    unit = "ms",
                )
            )
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS) item {
            val chartColors = rememberChartColors()
            LineChartCard(
                title = context.getString(R.string.gamebar_cpu_usage_percent),
                series = listOf(ChartSeries(context.getString(R.string.gamebar_total), chartColors.blue, cpuUsageValues)),
                chartContent = {
                    FixedAxisLineChart(
                        series = listOf(ChartSeries(context.getString(R.string.gamebar_total), chartColors.blue, cpuUsageValues)),
                        yMin = 0f,
                        yMax = 100f,
                        yStep = 10f,
                        xDurationMs = timelineDurationMs,
                        modifier = Modifier.fillMaxWidth().height(180.dp),
                    )
                },
                footerStats = ChartFooter(
                    max = cpuUsageValues.maxOrNull(),
                    min = cpuUsageValues.minOrNull(),
                    avg = avgOrNull(cpuUsageValues),
                    unit = "%",
                )
            )
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && cpuClockSeries.isNotEmpty()) {
            item {
                val cpuClockFlatValues = cpuClockSeries.flatMap { it.values }.mapNotNull { it }
                val maxFreq = cpuClockFlatValues.maxOrNull() ?: 0f
                val freqUpper = (((maxFreq / 300f).toInt() + 1).coerceAtLeast(4)) * 300f
                LineChartCard(
                    title = context.getString(R.string.gamebar_cpu_freq_mhz),
                    series = cpuClockSeries,
                    chartContent = {
                        FixedAxisLineChart(
                            series = cpuClockSeries,
                            yMin = 0f,
                            yMax = freqUpper,
                            yStep = 300f,
                            xDurationMs = timelineDurationMs,
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                        )
                    },
                    footerStats = ChartFooter(
                        max = maxFreq,
                        min = cpuClockFlatValues.filter { it > 0f }.minOrNull(),
                        avg = avgOrNull(cpuClockFlatValues.filter { it > 0f }),
                        unit = "MHz",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && cpuTempValues.isNotEmpty()) {
            item {
                val cpuTempColor = Color(0xFF00BCD4)
                val maxTemp = cpuTempValues.maxOrNull() ?: 0f
                val yMax = (((maxTemp / 10f).toInt() + 1).coerceAtLeast(4) * 10f)

                LineChartCard(
                    title = context.getString(R.string.gamebar_cpu_temp_degrees_c),
                    series = listOf(ChartSeries(context.getString(R.string.gamebar_temp), cpuTempColor, cpuTempValues)),
                    chartContent = {
                        FixedAxisLineChart(
                            series = listOf(ChartSeries(context.getString(R.string.gamebar_temp), cpuTempColor, cpuTempValues)),
                            yMin = 0f,
                            yMax = yMax,
                            yStep = 10f,
                            xDurationMs = timelineDurationMs,
                            fillUnderFirstSeries = true,
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                        )
                    },
                    footerStats = ChartFooter(
                        max = maxTemp,
                        min = cpuTempValues.minOrNull(),
                        avg = avgOrNull(cpuTempValues),
                        unit = "°C",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && (gpuClockValues.isNotEmpty() || gpuUsageValues.isNotEmpty())) {
            item {
                val chartColors = rememberChartColors()
                LineChartCard(
                    title = context.getString(R.string.gamebar_gpu_frequency_mhz),
                    rightTitle = context.getString(R.string.gamebar_usage_percent),
                    series =
                        listOf(
                            ChartSeries(context.getString(R.string.gamebar_frequency_mhz), chartColors.blue, gpuClockValues),
                            ChartSeries(context.getString(R.string.gamebar_usage_percent), chartColors.orange, gpuUsageValues),
                        ),
                    chartContent = {
                        GpuDualAxisChart(
                            freq = gpuClockValues,
                            usage = gpuUsageValues,
                            xDurationMs = timelineDurationMs,
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            colors = chartColors
                        )
                    },
                    footerStats = ChartFooter(
                        max = gpuClockValues.maxOrNull(),
                        min = gpuClockValues.filter { it > 0f }.minOrNull(),
                        avg = avgOrNull(gpuClockValues.filter { it > 0f }),
                        unit = "MHz",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && gpuTempValues.isNotEmpty()) {
            item {
                val gpuTempColor = Color(0xFFE91E63)
                val maxTemp = gpuTempValues.maxOrNull() ?: 0f
                val yMax = (((maxTemp / 10f).toInt() + 1).coerceAtLeast(4) * 10f)

                LineChartCard(
                    title = context.getString(R.string.gamebar_gpu_temp_degrees_c),
                    series = listOf(ChartSeries(context.getString(R.string.gamebar_temp), gpuTempColor, gpuTempValues)),
                    chartContent = {
                        FixedAxisLineChart(
                            series = listOf(ChartSeries(context.getString(R.string.gamebar_temp), gpuTempColor, gpuTempValues)),
                            yMin = 0f,
                            yMax = yMax,
                            yStep = 10f,
                            xDurationMs = timelineDurationMs,
                            fillUnderFirstSeries = true,
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                        )
                    },
                    footerStats = ChartFooter(
                        max = maxTemp,
                        min = gpuTempValues.minOrNull(),
                        avg = avgOrNull(gpuTempValues),
                        unit = "°C",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && ramUsageValues.isNotEmpty()) {
            item {
                val ramUsageColor = Color(0xFFFFC107)
                val maxUsage = ramUsageValues.maxOrNull() ?: 0f
                val yMax = (((maxUsage / 512f).toInt() + 1).coerceAtLeast(4) * 512f)
                LineChartCard(
                    title = context.getString(R.string.gamebar_ram_usage_mb),
                    series = listOf(ChartSeries(context.getString(R.string.gamebar_ram_usage), ramUsageColor, ramUsageValues)),
                    chartContent = {
                        FixedAxisLineChart(
                            series = listOf(ChartSeries(context.getString(R.string.gamebar_ram_usage), ramUsageColor, ramUsageValues)),
                            yMin = 0f,
                            yMax = yMax,
                            yStep = 512f,
                            xDurationMs = timelineDurationMs,
                            fillUnderFirstSeries = true,
                            fillGradientColors = listOf(
                                Color(0x80FFC107),
                                Color(0x10FFC107),
                            ),
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                        )
                    },
                    footerStats = ChartFooter(
                        max = maxUsage,
                        min = ramUsageValues.minOrNull(),
                        avg = avgOrNull(ramUsageValues),
                        unit = "MB",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && appRamUsageValues.isNotEmpty()) {
            item {
                val appRamUsageColor = Color(0xFFE91E63) // A pleasing Pink shade for App RAM differential emphasis
                val maxUsage = appRamUsageValues.maxOrNull() ?: 0f
                val yMax = (((maxUsage / 256f).toInt() + 1).coerceAtLeast(4) * 256f)
                LineChartCard(
                    title = context.getString(R.string.gamebar_app_ram_usage_mb),
                    series = listOf(ChartSeries(context.getString(R.string.gamebar_app_ram), appRamUsageColor, appRamUsageValues)),
                    chartContent = {
                        FixedAxisLineChart(
                            series = listOf(ChartSeries(context.getString(R.string.gamebar_app_ram), appRamUsageColor, appRamUsageValues)),
                            yMin = 0f,
                            yMax = yMax,
                            yStep = 256f,
                            xDurationMs = timelineDurationMs,
                            fillUnderFirstSeries = true,
                            fillGradientColors = listOf(
                                Color(0x80E91E63),
                                Color(0x10E91E63),
                            ),
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                        )
                    },
                    footerStats = ChartFooter(
                        max = maxUsage,
                        min = appRamUsageValues.minOrNull(),
                        avg = avgOrNull(appRamUsageValues),
                        unit = "MB",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && ramSpeedValues.isNotEmpty()) {
            item {
                val chartColors = rememberChartColors()
                val maxFreq = ramSpeedValues.maxOrNull() ?: 0f
                val yMax = (((maxFreq / 200f).toInt() + 1).coerceAtLeast(4) * 200f)
                LineChartCard(
                    title = context.getString(R.string.gamebar_ram_frequency_mhz),
                    series = listOf(ChartSeries(context.getString(R.string.gamebar_ram_freq), chartColors.cyan, ramSpeedValues)),
                    chartContent = {
                        FixedAxisLineChart(
                            series = listOf(ChartSeries(context.getString(R.string.gamebar_ram_freq), chartColors.cyan, ramSpeedValues)),
                            yMin = 0f,
                            yMax = yMax,
                            yStep = 200f,
                            xDurationMs = timelineDurationMs,
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                        )
                    },
                    footerStats = ChartFooter(
                        max = maxFreq,
                        min = ramSpeedValues.filter { it > 0f }.minOrNull(),
                        avg = avgOrNull(ramSpeedValues.filter { it > 0f }),
                        unit = "MHz",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && ramTempValues.isNotEmpty()) {
            item {
                val chartColors = rememberChartColors()
                val maxTemp = ramTempValues.maxOrNull() ?: 0f
                val yMax = (((maxTemp / 10f).toInt() + 1).coerceAtLeast(4) * 10f)
                LineChartCard(
                    title = context.getString(R.string.gamebar_ram_temp_degrees_c),
                    series = listOf(ChartSeries(context.getString(R.string.gamebar_ram_temp), chartColors.orange, ramTempValues)),
                    chartContent = {
                        FixedAxisLineChart(
                            series = listOf(ChartSeries(context.getString(R.string.gamebar_ram_temp), chartColors.orange, ramTempValues)),
                            yMin = 0f,
                            yMax = yMax,
                            yStep = 10f,
                            xDurationMs = timelineDurationMs,
                            fillUnderFirstSeries = true,
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                        )
                    },
                    footerStats = ChartFooter(
                        max = maxTemp,
                        min = ramTempValues.minOrNull(),
                        avg = avgOrNull(ramTempValues),
                        unit = "°C",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && powerValues.isNotEmpty()) {
            item {
                val chartColors = rememberChartColors()
                LineChartCard(
                    title = context.getString(R.string.gamebar_power_w),
                    rightTitle = context.getString(R.string.gamebar_capacity_percent_axis),
                    series =
                        listOf(
                            ChartSeries(context.getString(R.string.gamebar_power_w), chartColors.blue, powerValues),
                            ChartSeries(context.getString(R.string.gamebar_capacity_percent_legend), chartColors.orange, capacityValues),
                        ),
                    chartContent = {
                        PowerCapacityDualAxisChart(
                            power = powerValues,
                            capacity = capacityValues,
                            xDurationMs = timelineDurationMs,
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            colors = chartColors
                        )
                    },
                    footerStats = ChartFooter(
                        max = powerValues.maxOrNull(),
                        min = powerValues.minOrNull(),
                        avg = avgOrNull(powerValues),
                        unit = "W",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.CHARTS && capacityValues.isNotEmpty() && powerValues.isEmpty()) {
            item {
                val chartColors = rememberChartColors()
                LineChartCard(
                    title = context.getString(R.string.gamebar_battery_level_percent),
                    series = listOf(ChartSeries(context.getString(R.string.gamebar_capacity_percent_legend), chartColors.orange, capacityValues)),
                    chartContent = {
                        FixedAxisLineChart(
                            series = listOf(ChartSeries(context.getString(R.string.gamebar_capacity_percent_legend), chartColors.orange, capacityValues)),
                            yMin = 0f,
                            yMax = 100f,
                            yStep = 10f,
                            xDurationMs = timelineDurationMs,
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                        )
                    },
                    footerStats = ChartFooter(
                        max = capacityValues.maxOrNull(),
                        min = capacityValues.minOrNull(),
                        avg = avgOrNull(capacityValues),
                        unit = "%",
                    )
                )
            }
        }

        if (selectedDetailTab == SessionDetailTab.STATS) {
            item { DetailedStatsCard(analytics = analytics) }
        }
    }
}

@Composable
private fun StatsGrid(analytics: LogAnalytics) {
    val context = LocalContext.current
    val maxTemp = max(analytics.cpuStats.maxTemp.toFloat(), analytics.gpuStats.maxTemp.toFloat())
    val fpsValues = analytics.fpsTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }.sorted()
    val low5 = averageSlowestPercent(fpsValues, 0.05f)

    val items =
        listOf(
            SummaryStat(context.getString(R.string.gamebar_max), formatValue(analytics.fpsStats.maxFps.toFloat()), context.getString(R.string.gamebar_fps)),
            SummaryStat(context.getString(R.string.gamebar_min), formatValue(analytics.fpsStats.minFps.toFloat()), context.getString(R.string.gamebar_fps)),
            SummaryStat(context.getString(R.string.gamebar_average), formatValue(analytics.fpsStats.avgFps.toFloat()), context.getString(R.string.gamebar_fps)),
            SummaryStat(context.getString(R.string.gamebar_sample_1_percent_low), formatValue(analytics.fpsStats.fps1PercentLow.toFloat()), context.getString(R.string.gamebar_fps)),
            SummaryStat(context.getString(R.string.gamebar_sample_0_1_percent_low), formatValue(analytics.fpsStats.fps0_1PercentLow.toFloat()), context.getString(R.string.gamebar_fps)),
            SummaryStat(context.getString(R.string.gamebar_5_percent_low), formatValue(low5), context.getString(R.string.gamebar_fps)),
            SummaryStat(context.getString(R.string.gamebar_max), formatValue(maxTemp), context.getString(R.string.gamebar_temperature)),
            SummaryStat(context.getString(R.string.gamebar_average), formatValue(analytics.powerStats.avgPower.toFloat()), context.getString(R.string.gamebar_power_watt)),
        )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (row in items.chunked(4)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                row.forEach { stat ->
                    SummaryStatTile(stat = stat, modifier = Modifier.weight(1f))
                }
            }
        }
        fpsLowSampleNotice(context, analytics)?.let { notice ->
            Text(notice, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

private data class SummaryStat(
    val label: String,
    val value: String,
    val unit: String,
)

@Composable
private fun SummaryStatTile(
    stat: SummaryStat,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stat.label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = stat.value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(
            text = stat.unit,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun SessionTabChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val fg = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

private data class MetricRow(
    val label: String,
    val value: String,
    val tone: MetricTone = MetricTone.NEUTRAL,
)

private enum class MetricTone {
    GOOD,
    WARN,
    BAD,
    NEUTRAL
}

@Composable
private fun DetailedStatsCard(analytics: LogAnalytics) {
    val context = LocalContext.current
    val fps = analytics.fpsTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val frameTime = analytics.frameTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val cpuUsage = analytics.cpuUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val cpuTemp = analytics.cpuTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val batteryTemp = analytics.batteryTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val gpuUsage = analytics.gpuUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val gpuClock = analytics.gpuClockTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val gpuTemp = analytics.gpuTempTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val ramUsage = analytics.ramUsageTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val power = analytics.powerTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val batteryLevel = analytics.batteryLevelTimeData.let { ChartTimeline.values(it, analytics.durationMs()) }
    val fpsSorted = fps.sorted()
    val low5 = averageSlowestPercent(fpsSorted, 0.05f)
    val frameSortedDesc = frameTime.sortedDescending()
    val frameVariance = variance(frameTime)
    val frameStdDev = kotlin.math.sqrt(frameVariance.toDouble()).toFloat()
    val frame1High = averageTopPercent(frameSortedDesc, 0.01f)
    val frame01High = averageTopPercent(frameSortedDesc, 0.001f)

    val sessionHours = sessionHours(analytics)
    val batteryDrop = batteryDropPercent(batteryLevel)
    val totalPower = totalPowerConsumptionWh(analytics)
    val avgPower = analytics.powerStats.avgPower.toFloat()
    val drainRate = if (sessionHours > 0f) batteryDrop / sessionHours else 0f

    val cpuClusterRows = buildClusterRows(context, analytics.cpuClockTimeData)
    val gpuMax = gpuClock.maxOrNull() ?: 0f
    val gpuMaxHit = if (gpuClock.isNotEmpty() && gpuMax > 0f) (gpuClock.count { it >= gpuMax }.toFloat() / gpuClock.size) * 100f else 0f

    val sections = listOf(
        context.getString(R.string.gamebar_fps_metrics) to listOf(
            MetricRow(context.getString(R.string.gamebar_avg_fps), formatValue(analytics.fpsStats.avgFps.toFloat()), scoreFps(analytics.fpsStats.avgFps.toFloat())),
            MetricRow(context.getString(R.string.gamebar_min_fps), formatValue(analytics.fpsStats.minFps.toFloat()), scoreFps(analytics.fpsStats.minFps.toFloat())),
            MetricRow(context.getString(R.string.gamebar_max_fps), formatValue(analytics.fpsStats.maxFps.toFloat()), MetricTone.NEUTRAL),
            MetricRow(context.getString(R.string.gamebar_sample_1_percent_low_fps), formatValue(analytics.fpsStats.fps1PercentLow.toFloat()), scoreFps(analytics.fpsStats.fps1PercentLow.toFloat())),
            MetricRow(context.getString(R.string.gamebar_sample_0_1_percent_low_fps), formatValue(analytics.fpsStats.fps0_1PercentLow.toFloat()), scoreFps(analytics.fpsStats.fps0_1PercentLow.toFloat())),
            MetricRow(context.getString(R.string.gamebar_5_percent_low_fps), formatValue(low5), scoreFps(low5)),
            MetricRow(context.getString(R.string.gamebar_fps_variance), formatValue(analytics.fpsStats.variance.toFloat()), MetricTone.NEUTRAL),
            MetricRow(context.getString(R.string.gamebar_fps_standard_deviation), formatValue(analytics.fpsStats.standardDeviation.toFloat()), MetricTone.NEUTRAL),
            MetricRow(context.getString(R.string.gamebar_smoothness), "${formatValue(analytics.fpsStats.smoothnessPercentage.toFloat())}%", scoreSmoothness(analytics.fpsStats.smoothnessPercentage.toFloat())),
        ),
        context.getString(R.string.gamebar_frame_interval_section) to listOf(
            MetricRow(context.getString(R.string.gamebar_avg_sample_interval), formatValue(avgOrNull(frameTime) ?: 0f), scoreFrameTime(avgOrNull(frameTime) ?: 0f)),
            MetricRow(context.getString(R.string.gamebar_1_percent_high_sample_interval), formatValue(frame1High), scoreFrameTime(frame1High)),
            MetricRow(context.getString(R.string.gamebar_0_1_percent_high_sample_interval), formatValue(frame01High), scoreFrameTime(frame01High)),
            MetricRow(context.getString(R.string.gamebar_sample_interval_variance), formatValue(frameVariance), MetricTone.NEUTRAL),
            MetricRow(context.getString(R.string.gamebar_sample_interval_std_deviation), formatValue(frameStdDev), MetricTone.NEUTRAL),
        ),
        context.getString(R.string.gamebar_cpu_metrics) to buildList {
            add(MetricRow(context.getString(R.string.gamebar_total_cpu_usage_percent), formatRangeTriple(context, cpuUsage), scoreCpu(avgOrNull(cpuUsage) ?: 0f)))
            addAll(cpuClusterRows)
            add(MetricRow(context.getString(R.string.gamebar_cpu_temperature_degrees_c), formatRangeTriple(context, cpuTemp), scoreTemp(avgOrNull(cpuTemp) ?: 0f)))
            add(MetricRow(context.getString(R.string.gamebar_device_temp_battery_degrees_c), formatRangeTriple(context, batteryTemp), scoreTemp(avgOrNull(batteryTemp) ?: 0f)))
        },
        context.getString(R.string.gamebar_gpu_metrics) to listOf(
            MetricRow(context.getString(R.string.gamebar_gpu_usage_percent), formatRangeTriple(context, gpuUsage), scoreCpu(avgOrNull(gpuUsage) ?: 0f)),
            MetricRow(context.getString(R.string.gamebar_gpu_frequency_mhz), formatRangeTriple(context, gpuClock), MetricTone.NEUTRAL),
            MetricRow(context.getString(R.string.gamebar_samples_at_session_peak), "${formatValue(gpuMaxHit)}%", MetricTone.NEUTRAL),
            MetricRow(context.getString(R.string.gamebar_gpu_temperature_degrees_c), formatRangeTriple(context, gpuTemp), scoreTemp(avgOrNull(gpuTemp) ?: 0f)),
        ),
        context.getString(R.string.gamebar_ram_memory_metrics) to listOf(
            MetricRow(context.getString(R.string.gamebar_ram_usage_mb), formatRangeTriple(context, ramUsage), MetricTone.NEUTRAL),
        ),
        context.getString(R.string.gamebar_power_metrics) to listOf(
            MetricRow(context.getString(R.string.gamebar_total_power_consumption), "${formatValue(totalPower)} Wh", MetricTone.NEUTRAL),
            MetricRow(context.getString(R.string.gamebar_total_battery_percent_dropped), "${formatValue(batteryDrop)}%", if (batteryDrop < 3f) MetricTone.GOOD else if (batteryDrop < 8f) MetricTone.WARN else MetricTone.BAD),
            MetricRow(context.getString(R.string.gamebar_average_power_consumption), "${formatValue(avgPower)} W", if (avgPower < 3f) MetricTone.GOOD else if (avgPower < 6f) MetricTone.WARN else MetricTone.BAD),
            MetricRow(context.getString(R.string.gamebar_battery_drain_rate), "${formatValue(drainRate)} %/h", if (drainRate < 5f) MetricTone.GOOD else if (drainRate < 12f) MetricTone.WARN else MetricTone.BAD),
        )
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = chartBackgroundColor()),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            fpsLowSampleNotice(context, analytics)?.let { notice ->
                Text(notice, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            sections.forEach { (sectionTitle, rows) ->
                Text(
                    text = sectionTitle,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = row.label,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = row.value,
                            color = toneColor(row.tone),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun toneColor(tone: MetricTone): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (tone) {
        MetricTone.GOOD -> if (isDark) Color(0xFF3FB950) else Color(0xFF1B873F)
        MetricTone.WARN -> if (isDark) Color(0xFFFFB347) else Color(0xFFB54D00)
        MetricTone.BAD -> if (isDark) Color(0xFFFF6B6B) else Color(0xFFD32F2F)
        MetricTone.NEUTRAL -> if (isDark) Color(0xFF58A6FF) else Color(0xFF0969DA)
    }
}

private fun variance(values: List<Float>): Float {
    if (values.size <= 1) return 0f
    val avg = values.average().toFloat()
    return values.sumOf { ((it - avg) * (it - avg)).toDouble() }.toFloat() / values.size
}

private fun averageTopPercent(sortedDescending: List<Float>, percent: Float): Float {
    if (sortedDescending.isEmpty()) return 0f
    val count = (sortedDescending.size * percent).toInt().coerceAtLeast(1)
    return sortedDescending.take(count).average().toFloat()
}

private fun formatRangeTriple(context: Context, values: List<Float>): String {
    if (values.isEmpty()) return "--"
    val max = values.maxOrNull() ?: 0f
    val min = values.minOrNull() ?: 0f
    val avg = avgOrNull(values) ?: 0f
    return context.getString(R.string.gamebar_max_min_avg, formatValue(max), formatValue(min), formatValue(avg))
}

private fun buildClusterRows(context: Context, cpuClockTimeData: Map<Int, List<Pair<Long, Double>>>): List<MetricRow> {
    if (cpuClockTimeData.isEmpty()) return listOf(MetricRow(context.getString(R.string.gamebar_per_cluster_metrics), "N/A", MetricTone.NEUTRAL))
    val groups = CpuClusterDetermination.resolveClusters(cpuClockTimeData)
    val labels = listOf(context.getString(R.string.gamebar_little), context.getString(R.string.gamebar_mid), context.getString(R.string.gamebar_big))
    return groups.mapIndexed { index, cores ->
        val merged = mergeCoreSeries(cores, cpuClockTimeData).mapNotNull { it }.filter { it > 0f }
        if (merged.isEmpty()) {
            MetricRow(context.getString(R.string.gamebar_named_cluster, labels.getOrElse(index) { context.getString(R.string.gamebar_cluster_number, index + 1) }), "N/A", MetricTone.NEUTRAL)
        } else {
            val avg = avgOrNull(merged) ?: 0f
            val max = merged.maxOrNull() ?: 0f
            MetricRow(
                context.getString(R.string.gamebar_avg_observed_peak_freq, labels.getOrElse(index) { context.getString(R.string.gamebar_cluster_number, index + 1) }),
                "${formatValue(avg)} MHz / ${formatValue(max)} MHz",
                MetricTone.NEUTRAL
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

private fun totalPowerConsumptionWh(analytics: LogAnalytics): Float {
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

private fun scoreFps(fps: Float): MetricTone =
    if (fps >= 55f) MetricTone.GOOD else if (fps >= 35f) MetricTone.WARN else MetricTone.BAD

private fun scoreSmoothness(value: Float): MetricTone =
    if (value >= 95f) MetricTone.GOOD else if (value >= 80f) MetricTone.WARN else MetricTone.BAD

private fun scoreFrameTime(ms: Float): MetricTone =
    if (ms <= 16.67f) MetricTone.GOOD else if (ms <= 25f) MetricTone.WARN else MetricTone.BAD

private fun scoreTemp(celsius: Float): MetricTone =
    if (celsius < 45f) MetricTone.GOOD else if (celsius < 55f) MetricTone.WARN else MetricTone.BAD

private fun scoreCpu(usage: Float): MetricTone =
    if (usage < 55f) MetricTone.GOOD else if (usage < 80f) MetricTone.WARN else MetricTone.BAD

private data class ChartSeries(
    val label: String,
    val color: Color,
    val values: List<Float?>,
)

@Composable
private fun LineChartCard(
    title: String,
    series: List<ChartSeries>,
    rightTitle: String? = null,
    footerStats: ChartFooter? = null,
    chartHeight: Int = 180,
    chartContent: (@Composable () -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = chartBackgroundColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                if (!rightTitle.isNullOrBlank()) {
                    Text(rightTitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
            ) {
                if (chartContent != null) {
                    chartContent()
                } else {
                    LineChart(series = series, modifier = Modifier.fillMaxWidth().height(chartHeight.dp))
                }
            }
            ChartLegend(series = series)
            if (footerStats != null) {
                ChartFooterRow(footerStats)
            }
        }
    }
}


@Composable
private fun chartBackgroundColor(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (isDark) Color(0xFF000000) else Color(0xFFFFFFFF)
}

@Composable
private fun LineChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val samplesCount = series.maxOfOrNull { it.values.size } ?: 0
    if (samplesCount == 0) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(context.getString(R.string.gamebar_no_data), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val step = max(1, samplesCount / 220)
    val filteredSeries =
        series.map { s ->
            s.copy(values = s.values.filterIndexed { index, _ -> index % step == 0 })
        }

    val allValues = filteredSeries.flatMap { s -> s.values.filterNotNull() }
    val minY = allValues.minOrNull() ?: 0f
    val maxY = allValues.maxOrNull() ?: 1f
    val range = if (maxY - minY <= 0f) 1f else maxY - minY
    val pad = range * 0.1f
    val yMin = minY - pad
    val yMax = maxY + pad

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val gridColor = if (isDark) Color(0x30FFFFFF) else Color(0x30000000)
    val labelColor = if (isDark) Color(0xB3FFFFFF) else Color(0x99000000)
    val steps = 5
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val leftPad = 70f
        val rightPad = 16f
        val topPad = 8f
        val bottomPad = 26f
        val plotW = (w - leftPad - rightPad).coerceAtLeast(1f)
        val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)
        for (i in 0..steps) {
            val y = topPad + plotH * i / steps
            drawLine(
                gridColor,
                start = Offset(leftPad, y),
                end = Offset(leftPad + plotW, y),
                strokeWidth = 1f,
                pathEffect = dash
            )
            val value = yMax - (range + pad * 2f) * (i / steps.toFloat())
            drawContext.canvas.nativeCanvas.drawText(
                formatAxis(value),
                leftPad - 10f,
                y - 6f,
                android.graphics.Paint().apply {
                    setColor(labelColor.toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.RIGHT
                }
            )
        }

        val xSteps = 4
        for (i in 0..xSteps) {
            val x = leftPad + plotW * i / xSteps
            drawLine(
                gridColor,
                start = Offset(x, topPad),
                end = Offset(x, topPad + plotH),
                strokeWidth = 1f,
                pathEffect = dash
            )
            val label = formatTimeLabel(i, xSteps, series.maxOfOrNull { ChartTimeline.duration(it.values) } ?: 0L)
            drawContext.canvas.nativeCanvas.drawText(
                label,
                x,
                topPad + plotH + 24f,
                android.graphics.Paint().apply {
                    setColor(labelColor.toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign =
                        when (i) {
                            0 -> android.graphics.Paint.Align.LEFT
                            xSteps -> android.graphics.Paint.Align.RIGHT
                            else -> android.graphics.Paint.Align.CENTER
                        }
                }
            )
        }

        filteredSeries.forEach { s ->
            val values = s.values
            if (values.size <= 1) return@forEach
            val path = Path()
            var hasStarted = false
            values.forEachIndexed { index, value ->
                val v = value ?: return@forEachIndexed
                val x = leftPad + plotW * ChartTimeline.fraction(values, index)
                val y = topPad + plotH - ((v - yMin) / (yMax - yMin)) * plotH
                if (!hasStarted) {
                    path.moveTo(leftPad, y)
                    path.lineTo(x, y)
                    hasStarted = true
                } else {
                    path.lineTo(x, y)
                }
            }
            if (hasStarted) {
                drawPath(
                    path,
                    color = s.color,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f)
                )
            }
        }
    }
}

@Composable
private fun ChartLegend(series: List<ChartSeries>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        series.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(8.dp).background(s.color, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(s.label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
    }
}

private data class ChartFooter(
    val max: Float?,
    val min: Float?,
    val avg: Float?,
    val unit: String,
)

@Composable
private fun ChartFooterRow(stats: ChartFooter) {
    val context = LocalContext.current
    val maxText = stats.max?.let { formatValue(it) + stats.unit } ?: "--"
    val minText = stats.min?.let { formatValue(it) + stats.unit } ?: "--"
    val avgText = stats.avg?.let { formatValue(it) + stats.unit } ?: "--"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        val textColor = MaterialTheme.colorScheme.onSurfaceVariant
        Text(context.getString(R.string.gamebar_chart_max_value, maxText), color = textColor, fontSize = 12.sp)
        Text(context.getString(R.string.gamebar_chart_min_value, minText), color = textColor, fontSize = 12.sp)
        Text(context.getString(R.string.gamebar_chart_avg_value, avgText), color = textColor, fontSize = 12.sp)
    }
}

private fun formatValue(value: Float): String {
    return if (!value.isFinite()) "N/A" else if (value <= 0f) "0.0" else String.format(Locale.getDefault(), "%.1f", value)
}

private fun buildCpuClusterSeries(
    context: Context,
    cpuClockTimeData: Map<Int, List<Pair<Long, Double>>>,
    isDark: Boolean,
    durationMs: Long,
): List<ChartSeries> {
    if (cpuClockTimeData.isEmpty()) return emptyList()
    val groups = CpuClusterDetermination.resolveClusters(cpuClockTimeData)
    return groups.mapIndexed { index, cores ->
        val values = ChartTimeline.merge(cores, cpuClockTimeData, durationMs)
        ChartSeries(
            label = context.getString(R.string.gamebar_cluster_core_range, index + 1, formatCoreRange(cores)),
            color = cpuClusterColor(index, isDark),
            values = values,
        )
    }
}

private fun mergeCoreSeries(
    coreIds: List<Int>,
    cpuClockTimeData: Map<Int, List<Pair<Long, Double>>>,
): List<Float?> {

    return ChartTimeline.merge(coreIds, cpuClockTimeData)
}

private fun formatCoreRange(coreIds: List<Int>): String {
    if (coreIds.isEmpty()) return ""
    return "(${coreIds.joinToString(" ")})"
}

private fun cpuClusterColor(index: Int, isDark: Boolean): Color {
    return if (isDark) {
        when (index) {
            0 -> Color(0xFF8774E7)
            1 -> Color(0xFF08D2D4)
            else -> Color(0xFFFF8626)
        }
    } else {
        when (index) {
            0 -> Color(0xFF5B21B6)
            1 -> Color(0xFF007A99)
            else -> Color(0xFFB54D00)
        }
    }
}

private fun formatAxis(value: Float): String {
    return if (value >= 1000f) {
        String.format(Locale.getDefault(), "%.0f", value)
    } else {
        String.format(Locale.getDefault(), "%.1f", value)
    }
}

private fun formatTimeLabel(index: Int, steps: Int, durationMs: Long): String =
    ChartTimeline.label(index, steps, durationMs)

private fun computeTimelineDurationSeconds(analytics: LogAnalytics): Int {
    val maxMs = buildList<Long> {
        addAll(analytics.fpsTimeData.map { it.first })
        addAll(analytics.frameTimeData.map { it.first })
        addAll(analytics.batteryTempTimeData.map { it.first })
        addAll(analytics.batteryLevelTimeData.map { it.first })
        addAll(analytics.cpuUsageTimeData.map { it.first })
        addAll(analytics.cpuTempTimeData.map { it.first })
        addAll(analytics.ramUsageTimeData.map { it.first })
        addAll(analytics.ramSpeedTimeData.map { it.first })
        addAll(analytics.ramTempTimeData.map { it.first })
        addAll(analytics.gpuUsageTimeData.map { it.first })
        addAll(analytics.gpuTempTimeData.map { it.first })
        addAll(analytics.gpuClockTimeData.map { it.first })
        addAll(analytics.powerTimeData.map { it.first })
        analytics.cpuClockTimeData.values.forEach { series -> addAll(series.map { it.first }) }
    }.maxOrNull() ?: 0L
    return (maxMs / 1000L).toInt().coerceAtLeast(0)
}

private fun avgOrNull(values: List<Float>): Float? {
    if (values.isEmpty()) return null
    return values.average().toFloat()
}

private fun shareSessionFile(context: Context, file: File) {
    if (!file.exists() || !file.canRead()) {
        Toast.makeText(context, context.getString(R.string.gamebar_session_log_is_not_readable), Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val shareSource =
            File(context.externalCacheDir ?: context.cacheDir, "share_${System.currentTimeMillis()}_${file.name}").apply {
                file.copyTo(this, overwrite = true)
            }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            shareSource
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.gamebar_session_log_share_subject))
            putExtra(Intent.EXTRA_TEXT, context.getString(R.string.gamebar_session_log_share_text, file.name))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.gamebar_share_session_log)))
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.gamebar_failed_to_share_session_log), Toast.LENGTH_SHORT).show()
    }
}

private fun descriptionFileFor(sessionFile: File): File {
    val parent = sessionFile.parentFile ?: return File(sessionFile.absolutePath + ".desc")
    return File(parent, "${sessionFile.name}.desc")
}

private fun loadSessionDescription(sessionFile: File): String {
    val descFile = descriptionFileFor(sessionFile)
    return runCatching { if (descFile.exists()) descFile.readText() else "" }.getOrDefault("")
}

private fun saveSessionDescription(sessionFile: File, description: String) {
    val descFile = descriptionFileFor(sessionFile)
    runCatching {
        if (description.isBlank()) {
            if (descFile.exists()) descFile.delete()
        } else {
            descFile.writeText(description)
        }
    }
}

private fun writeFileToUri(context: Context, source: File, targetUri: Uri): Boolean {
    if (!source.exists() || !source.canRead()) return false
    return runCatching {
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            source.inputStream().use { input -> input.copyTo(out) }
        } ?: return false
        true
    }.getOrElse { false }
}

@Composable
private fun GpuDualAxisChart(
    freq: List<Float>,
    usage: List<Float?>,
    xDurationMs: Long,
    modifier: Modifier = Modifier,
    colors: ChartColors,
) {
    val freqMax = freq.maxOrNull() ?: 0f
    val freqStep = 100f
    val freqUpper = ((freqMax / freqStep).toInt() + 1).coerceAtLeast(1) * freqStep
    val usageSteps = listOf(0f, 50f, 75f, 90f, 100f)
    val steps = 5
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val gridColor = if (isDark) Color(0x30FFFFFF) else Color(0x30000000)
    val labelColor = if (isDark) Color(0xB3FFFFFF) else Color(0x99000000)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val leftPad = 70f
        val rightPad = 58f
        val topPad = 8f
        val bottomPad = 26f
        val plotW = (w - leftPad - rightPad).coerceAtLeast(1f)
        val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)

        for (i in 0..steps) {
            val y = topPad + plotH * i / steps
            drawLine(
                gridColor,
                start = Offset(leftPad, y),
                end = Offset(leftPad + plotW, y),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
            )
            val value = freqUpper - (freqUpper * i / steps)
            drawContext.canvas.nativeCanvas.drawText(
                formatAxis(value),
                leftPad - 10f,
                y - 6f,
                android.graphics.Paint().apply {
                    setColor(Color(0xFF86D3FF).toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.RIGHT
                }
            )
        }

        usageSteps.forEach { u ->
            val y = topPad + plotH - (u / 100f) * plotH
            drawContext.canvas.nativeCanvas.drawText(
                formatAxis(u),
                leftPad + plotW + 8f,
                y - 6f,
                android.graphics.Paint().apply {
                    setColor(Color(0xFFFF8626).toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.LEFT
                }
            )
        }

        val xSteps = 4
        for (i in 0..xSteps) {
            val x = leftPad + plotW * i / xSteps
            drawLine(
                gridColor,
                start = Offset(x, topPad),
                end = Offset(x, topPad + plotH),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
            )
            val label = formatTimeLabel(i, xSteps, xDurationMs)
            drawContext.canvas.nativeCanvas.drawText(
                label,
                x,
                topPad + plotH + 24f,
                android.graphics.Paint().apply {
                    setColor(labelColor.toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign =
                        when (i) {
                            0 -> android.graphics.Paint.Align.LEFT
                            xSteps -> android.graphics.Paint.Align.RIGHT
                            else -> android.graphics.Paint.Align.CENTER
                        }
                }
            )
        }

        if (freq.size > 1) {
            val path = Path()
            freq.forEachIndexed { index, value ->
                val x = leftPad + plotW * ChartTimeline.fraction(freq, index)
                val y = topPad + plotH - (value / freqUpper).coerceIn(0f, 1f) * plotH
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = colors.blue, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f))
        }

        if (usage.isNotEmpty()) {
            val path = Path()
            var hasMove = false
            usage.forEachIndexed { index, value ->
                val v = value ?: run {
                    hasMove = false
                    return@forEachIndexed
                }
                val x = leftPad + plotW * ChartTimeline.fraction(usage, index)
                val y = topPad + plotH - (v.coerceIn(0f, 100f) / 100f) * plotH
                if (!hasMove) {
                    path.moveTo(x, y)
                    hasMove = true
                } else {
                    path.lineTo(x, y)
                }
            }
            if (hasMove) {
                drawPath(path, color = colors.orange, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f))
            }
        }
    }
}

@Composable
private fun PowerCapacityDualAxisChart(
    power: List<Float>,
    capacity: List<Float?>,
    xDurationMs: Long,
    modifier: Modifier = Modifier,
    colors: ChartColors,
) {
    val powerMax = power.maxOrNull() ?: 0f
    val powerUpper = ceil(powerMax.toDouble()).toFloat().coerceAtLeast(1f)
    val steps = 5
    val capacitySteps = listOf(0f, 20f, 40f, 60f, 80f, 100f)
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val gridColor = if (isDark) Color(0x30FFFFFF) else Color(0x30000000)
    val labelColor = if (isDark) Color(0xB3FFFFFF) else Color(0x99000000)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val leftPad = 70f
        val rightPad = 58f
        val topPad = 8f
        val bottomPad = 26f
        val plotW = (w - leftPad - rightPad).coerceAtLeast(1f)
        val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)

        for (i in 0..steps) {
            val y = topPad + plotH * i / steps
            drawLine(
                gridColor,
                start = Offset(leftPad, y),
                end = Offset(leftPad + plotW, y),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
            )
            val value = powerUpper - (powerUpper * i / steps)
            drawContext.canvas.nativeCanvas.drawText(
                formatAxis(value),
                leftPad - 10f,
                y - 6f,
                android.graphics.Paint().apply {
                    setColor(colors.blue.toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.RIGHT
                }
            )
        }

        capacitySteps.forEach { u ->
            val y = topPad + plotH - (u / 100f) * plotH
            drawContext.canvas.nativeCanvas.drawText(
                formatAxis(u),
                leftPad + plotW + 8f,
                y - 6f,
                android.graphics.Paint().apply {
                    setColor(colors.orange.toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.LEFT
                }
            )
        }

        val xSteps = 4
        for (i in 0..xSteps) {
            val x = leftPad + plotW * i / xSteps
            drawLine(
                gridColor,
                start = Offset(x, topPad),
                end = Offset(x, topPad + plotH),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
            )
            val label = formatTimeLabel(i, xSteps, xDurationMs)
            drawContext.canvas.nativeCanvas.drawText(
                label,
                x,
                topPad + plotH + 24f,
                android.graphics.Paint().apply {
                    setColor(labelColor.toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign =
                        when (i) {
                            0 -> android.graphics.Paint.Align.LEFT
                            xSteps -> android.graphics.Paint.Align.RIGHT
                            else -> android.graphics.Paint.Align.CENTER
                        }
                }
            )
        }

        if (power.size > 1) {
            val path = Path()
            power.forEachIndexed { index, value ->
                val x = leftPad + plotW * ChartTimeline.fraction(power, index)
                val y = topPad + plotH - (value / powerUpper) * plotH
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = colors.blue, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f))
        }

        if (capacity.isNotEmpty()) {
            val path = Path()
            var hasMove = false
            capacity.forEachIndexed { index, value ->
                val v = value ?: run {
                    hasMove = false
                    return@forEachIndexed
                }
                val x = leftPad + plotW * ChartTimeline.fraction(capacity, index)
                val y = topPad + plotH - (v.coerceIn(0f, 100f) / 100f) * plotH
                if (!hasMove) {
                    path.moveTo(x, y)
                    hasMove = true
                } else {
                    path.lineTo(x, y)
                }
            }
            if (hasMove) {
                drawPath(path, color = colors.orange, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f))
            }
        }
    }
}

data class ChartColors(
    val blue: Color,
    val orange: Color,
    val cyan: Color
)

@Composable
private fun rememberChartColors(): ChartColors {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return remember(isDark) {
        if (isDark) {
            ChartColors(
                blue = Color(0xFF58A6FF),
                orange = Color(0xFFFF8626),
                cyan = Color(0xFF3FB950)
            )
        } else {
            ChartColors(
                blue = Color(0xFF0969DA),
                orange = Color(0xFF9A6700),
                cyan = Color(0xFF1A7F37)
            )
        }
    }
}

@Composable
private fun AreaChart(
    values: List<Float?>,
    color: Color,
    xDurationMs: Long,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val points = values.filterNotNull()
    if (points.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(context.getString(R.string.gamebar_no_data), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val maxY = points.maxOrNull() ?: 1f
    val steps = 6
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val gridColor = if (isDark) Color(0x30FFFFFF) else Color(0x30000000)
    val labelColor = if (isDark) Color(0xB3FFFFFF) else Color(0x99000000)
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val leftPad = 44f
        val rightPad = 16f
        val topPad = 8f
        val bottomPad = 26f
        val plotW = (w - leftPad - rightPad).coerceAtLeast(1f)
        val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)
        for (i in 0..steps) {
            val y = topPad + plotH * i / steps
            drawLine(gridColor, start = Offset(leftPad, y), end = Offset(leftPad + plotW, y), strokeWidth = 1f, pathEffect = dash)
            val value = maxY - (maxY * i / steps)
            drawContext.canvas.nativeCanvas.drawText(
                formatAxis(value),
                leftPad - 6f,
                y - 6f,
                android.graphics.Paint().apply {
                    setColor(labelColor.toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.RIGHT
                }
            )
        }
        val xSteps = 4
        for (i in 0..xSteps) {
            val x = leftPad + plotW * i / xSteps
            drawLine(gridColor, start = Offset(x, topPad), end = Offset(x, topPad + plotH), strokeWidth = 1f, pathEffect = dash)
            val label = formatTimeLabel(i, xSteps, xDurationMs)
            drawContext.canvas.nativeCanvas.drawText(
                label,
                x,
                topPad + plotH + 24f,
                android.graphics.Paint().apply {
                    setColor(labelColor.toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign =
                        when (i) {
                            0 -> android.graphics.Paint.Align.LEFT
                            xSteps -> android.graphics.Paint.Align.RIGHT
                            else -> android.graphics.Paint.Align.CENTER
                        }
                }
            )
        }

        val path = Path()
        val fillPath = Path()
        values.filterNotNull().forEachIndexed { index, value ->
            val x = leftPad + plotW * ChartTimeline.fraction(values, index)
            val y = topPad + plotH - (value / maxY) * plotH
            if (index == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, topPad + plotH)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(leftPad + plotW, topPad + plotH)
        fillPath.close()
        drawPath(fillPath, color = color.copy(alpha = 0.35f))
        drawPath(path, color = color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f))
    }
}

@Composable
private fun FixedAxisLineChart(
    series: List<ChartSeries>,
    yMin: Float,
    yMax: Float,
    yStep: Float,
    xDurationMs: Long,
    fillUnderFirstSeries: Boolean = false,
    fillGradientColors: List<Color>? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    if (series.isEmpty()) return
    val samplesCount = series.maxOfOrNull { it.values.size } ?: 0
    if (samplesCount == 0) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(context.getString(R.string.gamebar_no_data), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val gridColor = if (isDark) Color(0x30FFFFFF) else Color(0x30000000)
    val labelColor = if (isDark) Color(0xB3FFFFFF) else Color(0x99000000)
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val leftPad = 44f
        val rightPad = 16f
        val topPad = 8f
        val bottomPad = 26f
        val plotW = (w - leftPad - rightPad).coerceAtLeast(1f)
        val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)
        val steps = ((yMax - yMin) / yStep).toInt().coerceAtLeast(1)
        for (i in 0..steps) {
            val y = topPad + plotH * i / steps
            drawLine(gridColor, start = Offset(leftPad, y), end = Offset(leftPad + plotW, y), strokeWidth = 1f, pathEffect = dash)
            val value = yMax - yStep * i
            drawContext.canvas.nativeCanvas.drawText(
                formatAxis(value),
                leftPad - 6f,
                y - 6f,
                android.graphics.Paint().apply {
                    setColor(labelColor.toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.RIGHT
                }
            )
        }
        val xSteps = 4
        for (i in 0..xSteps) {
            val x = leftPad + plotW * i / xSteps
            drawLine(gridColor, start = Offset(x, topPad), end = Offset(x, topPad + plotH), strokeWidth = 1f, pathEffect = dash)
            val label = formatTimeLabel(i, xSteps, xDurationMs)
            drawContext.canvas.nativeCanvas.drawText(
                label,
                x,
                topPad + plotH + 24f,
                android.graphics.Paint().apply {
                    setColor(labelColor.toArgb())
                    textSize = 22f
                    isAntiAlias = true
                    textAlign =
                        when (i) {
                            0 -> android.graphics.Paint.Align.LEFT
                            xSteps -> android.graphics.Paint.Align.RIGHT
                            else -> android.graphics.Paint.Align.CENTER
                        }
                }
            )
        }

        series.forEachIndexed { seriesIndex, s ->
            val values = s.values
            if (values.size <= 1) return@forEachIndexed
            val path = Path()
            val fillPath = Path()
            var hasStarted = false
            values.forEachIndexed { index, value ->
                val v = value ?: return@forEachIndexed
                val x = leftPad + plotW * ChartTimeline.fraction(values, index)
                val clamped = v.coerceIn(yMin, yMax)
                val y = topPad + plotH - ((clamped - yMin) / (yMax - yMin)) * plotH
                if (!hasStarted) {
                    path.moveTo(x, y)
                    if (fillUnderFirstSeries && seriesIndex == 0) {
                        fillPath.moveTo(x, topPad + plotH)
                        fillPath.lineTo(x, y)
                    }
                    hasStarted = true
                } else {
                    path.lineTo(x, y)
                    if (fillUnderFirstSeries && seriesIndex == 0) {
                        fillPath.lineTo(x, y)
                    }
                }
            }
            if (hasStarted) {
                if (fillUnderFirstSeries && seriesIndex == 0) {
                    fillPath.lineTo(leftPad + plotW, topPad + plotH)
                    fillPath.close()
                    val gradient = fillGradientColors ?: listOf(
                        s.color.copy(alpha = 0.45f),
                        s.color.copy(alpha = 0.08f),
                    )
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = gradient,
                            startY = topPad,
                            endY = topPad + plotH,
                        )
                    )
                }
                drawPath(path, color = s.color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f))
            }
        }
    }
}

private fun averageSlowestPercent(sortedAscendingFps: List<Float>, percent: Float): Float {
    if (sortedAscendingFps.isEmpty()) return 0f
    val sampleCount = ceil(sortedAscendingFps.size * percent).toInt().coerceAtLeast(1)
    return sortedAscendingFps.take(sampleCount).average().toFloat()
}

private fun loadSessions(pm: android.content.pm.PackageManager): List<FpsSessionItem> {
    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val reader = PerAppLogReader()

    return PerAppLogManager.getInstance().getAllPerAppLogFiles()
        .flatMap { (packageName, files) ->
            files.map { file ->
                val appName = try {
                    val appInfo = pm.getApplicationInfo(packageName, 0)
                    pm.getApplicationLabel(appInfo).toString()
                } catch (_: Exception) {
                    packageName
                }

                val analytics = runCatching { reader.analyzeLogFile(file.absolutePath) }.getOrNull()
                val avgFps = analytics?.fpsStats?.avgFps?.toFloat() ?: 0f
                val avgPower = analytics?.powerStats?.avgPower?.toFloat() ?: 0f
                val duration = analytics?.sessionDuration ?: "--"

                FpsSessionItem(
                    packageName = packageName,
                    appName = appName,
                    file = file,
                    dateText = dateFormat.format(Date(file.lastModified())),
                    avgFps = avgFps,
                    avgPower = avgPower,
                    duration = duration,
                    resolution = analytics?.resolution ?: "Unknown"
                )
            }
        }
        .sortedByDescending { it.file.lastModified() }
}
