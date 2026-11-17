/*
 * SPDX-FileCopyrightText: 2026 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.gamebar

import android.content.Context
import androidx.preference.PreferenceManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object GameBarStatsSampler {
    private val consumers = mutableSetOf<String>()
    private val schedule = SamplingSchedule()
    private var applicationContext: Context? = null
    private var task: java.util.concurrent.ScheduledFuture<*>? = null
    @Volatile private var latest: Snapshot? = null

    fun acquire(context: Context, consumer: String) = synchronized(consumers) {
        applicationContext = context.applicationContext
        if (consumers.add(consumer) && (consumer == "recording" || task == null)) schedule.restart()
        if (task == null) task = GameBarWorker.executor.scheduleWithFixedDelay({
            val app = synchronized(consumers) {
                applicationContext.takeIf { consumers.isNotEmpty() }
            } ?: return@scheduleWithFixedDelay
            try {
                val preferences = PreferenceManager.getDefaultSharedPreferences(app)
                val capturing = GameDataExport.getInstance().isCapturing()
                val displayInterval = if (GameBar.isShowing())
                    preferences.getString("game_bar_update_interval", "1000")
                        ?.toLongOrNull()?.coerceIn(500L, 5000L) ?: 1000L
                    else 5000L
                val now = android.os.SystemClock.elapsedRealtime()
                if (!schedule.shouldCollect(now, displayInterval, capturing)) return@scheduleWithFixedDelay
                val pkg = ForegroundAppDetector.getForegroundPackageName(app)
                val snapshot = capture(app, pkg)
                synchronized(consumers) {
                    if (consumers.isNotEmpty()) latest = snapshot
                }
                if (GameDataExport.getInstance().isCapturing() && schedule.shouldExport(now))
                    addToExport(app, snapshot)
            } catch (e: Exception) {
                android.util.Log.e("GameBarStatsSampler", "Unable to collect metrics", e)
            }
        }, 0, 500, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    fun release(consumer: String) = synchronized(consumers) {
        consumers.remove(consumer)
        if (consumers.isEmpty()) {
            task?.cancel(false)
            task = null
            latest = null
        }
    }

    fun getSnapshot(): Snapshot? = latest


    data class Snapshot(
        val dateTime: String,
        val packageName: String,
        val fps: String,
        val frameTime: String,
        val batteryTemp: String,
        val cpuUsage: String,
        val cpuClock: String,
        val cpuTemp: String,
        val ramUsage: String,
        val ramSpeed: String,
        val ramTemp: String,
        val gpuUsage: String,
        val gpuClock: String,
        val gpuTemp: String,
        val batteryLevel: String,
        val powerWatt: String,
        val appRamUsage: String
    )

    fun capture(context: Context, packageName: String): Snapshot {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val logging = GameDataExport.getInstance().isCapturing()
        fun needed(display: String, log: String): Boolean =
            (GameBar.isShowing() && prefs.getBoolean(display, display in setOf("game_bar_fps_enable", "game_bar_cpu_usage_enable", "game_bar_gpu_usage_enable"))) ||
                (logging && prefs.getBoolean(log, true))

        val meter = GameBarFpsMeter.getInstance(context)
        val fpsValue = meter.getFps()
        meter.recordSample(fpsValue)
        val fps = if (fpsValue >= 0f) String.format(Locale.US, "%.0f", fpsValue) else "N/A"
        val frameTime = if (fpsValue > 0f) {
            String.format(Locale.US, "%.2f", 1000.0 / fpsValue)
        } else {
            "N/A"
        }

        val cpuClock = if (needed("game_bar_cpu_clock_enable", GameBarLoggingPrefs.PREF_LOG_CPU_CLOCK))
            GameBarCpuInfo.getCpuFrequencies().joinToString("; ").ifBlank { "N/A" } else "N/A"
        val dateTime = LogTime.format(System.currentTimeMillis())

        return Snapshot(
            dateTime = dateTime,
            packageName = packageName,
            fps = fps,
            frameTime = frameTime,
            batteryTemp = if (needed("game_bar_temp_enable", GameBarLoggingPrefs.PREF_LOG_BATTERY_TEMP)) GameBarBatteryInfo.getBatteryTempC(context) else "N/A",
            cpuUsage = if (needed("game_bar_cpu_usage_enable", GameBarLoggingPrefs.PREF_LOG_CPU_USAGE)) GameBarCpuInfo.getCpuUsage() else "N/A",
            cpuClock = cpuClock,
            cpuTemp = if (needed("game_bar_cpu_temp_enable", GameBarLoggingPrefs.PREF_LOG_CPU_TEMP)) GameBarCpuInfo.getCpuTemp() else "N/A",
            ramUsage = if (needed("game_bar_ram_enable", GameBarLoggingPrefs.PREF_LOG_RAM)) GameBarMemInfo.getRamUsage() else "N/A",
            ramSpeed = if (needed("game_bar_ram_speed_enable", GameBarLoggingPrefs.PREF_LOG_RAM_SPEED)) GameBarMemInfo.getRamSpeed() else "N/A",
            ramTemp = if (needed("game_bar_ram_temp_enable", GameBarLoggingPrefs.PREF_LOG_RAM_TEMP)) GameBarMemInfo.getRamTemp() else "N/A",
            gpuUsage = if (needed("game_bar_gpu_usage_enable", GameBarLoggingPrefs.PREF_LOG_GPU_USAGE)) GameBarGpuInfo.getGpuUsage() else "N/A",
            gpuClock = if (needed("game_bar_gpu_clock_enable", GameBarLoggingPrefs.PREF_LOG_GPU_CLOCK)) GameBarGpuInfo.getGpuClock() else "N/A",
            gpuTemp = if (needed("game_bar_gpu_temp_enable", GameBarLoggingPrefs.PREF_LOG_GPU_TEMP)) GameBarGpuInfo.getGpuTemp() else "N/A",
            batteryLevel = if (logging) GameBarBatteryInfo.getBatteryLevelPercent(context) else "N/A",
            powerWatt = if (logging) GameBarBatteryInfo.getBatteryPowerWatt(context) else "N/A",
            appRamUsage = if (logging && prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_RAM, true))
                GameBarMemInfo.getAppRamUsage(context, packageName) else "N/A"
        )
    }

    fun addToExport(context: Context, snapshot: Snapshot) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        GameDataExport.getInstance().addOverlayData(
            snapshot.dateTime,
            snapshot.packageName,
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_FPS, true)) snapshot.fps else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_FRAME_TIME, true)) snapshot.frameTime else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_BATTERY_TEMP, true)) snapshot.batteryTemp else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_CPU_USAGE, true)) snapshot.cpuUsage else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_CPU_CLOCK, true)) snapshot.cpuClock else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_CPU_TEMP, true)) snapshot.cpuTemp else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_RAM, true)) snapshot.ramUsage else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_RAM_SPEED, true)) snapshot.ramSpeed else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_RAM_TEMP, true)) snapshot.ramTemp else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_GPU_USAGE, true)) snapshot.gpuUsage else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_GPU_CLOCK, true)) snapshot.gpuClock else "N/A",
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_GPU_TEMP, true)) snapshot.gpuTemp else "N/A",
            snapshot.batteryLevel,
            snapshot.powerWatt,
            if (prefs.getBoolean(GameBarLoggingPrefs.PREF_LOG_RAM, true)) snapshot.appRamUsage else "N/A"
        )
    }
}

