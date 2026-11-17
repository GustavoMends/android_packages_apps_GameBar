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
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val consumers = mutableSetOf<String>()
    private var applicationContext: Context? = null
    @Volatile private var latest: Snapshot? = null

    private val sampleTask = object : Runnable {
        override fun run() {
            val context = applicationContext ?: return
            if (consumers.isEmpty()) return
            val pkg = ForegroundAppDetector.getForegroundPackageName(context)
            val snapshot = capture(context, pkg)
            latest = snapshot
            if (GameDataExport.getInstance().isCapturing()) addToExport(context, snapshot)
            handler.postDelayed(this, 1000L)
        }
    }

    fun acquire(context: Context, consumer: String) {
        applicationContext = context.applicationContext
        val wasEmpty = consumers.isEmpty()
        consumers.add(consumer)
        if (wasEmpty) handler.post(sampleTask)
    }

    fun release(consumer: String) {
        consumers.remove(consumer)
        if (consumers.isEmpty()) {
            handler.removeCallbacks(sampleTask)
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
        val meter = GameBarFpsMeter.getInstance(context)
        val fpsValue = meter.getFps()
        meter.recordSample(fpsValue)
        val fps = if (fpsValue >= 0f) String.format(Locale.US, "%.0f", fpsValue) else "N/A"
        val frameTime = if (fpsValue > 0f) {
            String.format(Locale.US, "%.2f", 1000.0 / fpsValue)
        } else {
            "N/A"
        }

        val cpuClock = GameBarCpuInfo.getCpuFrequencies().joinToString("; ").ifBlank { "N/A" }
        val dateTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

        return Snapshot(
            dateTime = dateTime,
            packageName = packageName,
            fps = fps,
            frameTime = frameTime,
            batteryTemp = GameBarBatteryInfo.getBatteryTempC(context),
            cpuUsage = GameBarCpuInfo.getCpuUsage(),
            cpuClock = cpuClock,
            cpuTemp = GameBarCpuInfo.getCpuTemp(),
            ramUsage = GameBarMemInfo.getRamUsage(),
            ramSpeed = GameBarMemInfo.getRamSpeed(),
            ramTemp = GameBarMemInfo.getRamTemp(),
            gpuUsage = GameBarGpuInfo.getGpuUsage(),
            gpuClock = GameBarGpuInfo.getGpuClock(),
            gpuTemp = GameBarGpuInfo.getGpuTemp(),
            batteryLevel = GameBarBatteryInfo.getBatteryLevelPercent(context),
            powerWatt = GameBarBatteryInfo.getBatteryPowerWatt(context),
            appRamUsage = GameBarMemInfo.getAppRamUsage(context, packageName)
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

