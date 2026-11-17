/*
 * SPDX-FileCopyrightText: 2025 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */


package com.android.gamebar

import android.os.Environment
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

class GameDataExport private constructor() {

    interface CaptureStateListener {
        fun onCaptureStarted()
        fun onCaptureStopped()
    }

    enum class LoggingMode {
        GLOBAL, PER_APP
    }

    companion object {
        @Volatile
        private var INSTANCE: GameDataExport? = null

        @JvmStatic
        @Synchronized
        fun getInstance(): GameDataExport {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: GameDataExport().also { INSTANCE = it }
            }
        }
        

        
        private val CSV_HEADER = arrayOf(
            "DateTime",
            "PackageName",
            "FPS",
            "Estimated_Frame_Interval_ms",
            "Battery_Temp",
            "CPU_Usage",
            "CPU_Clock",
            "CPU_Temp",
            "RAM_Usage",
            "RAM_Speed",
            "RAM_Temp",
            "GPU_Usage",
            "GPU_Clock",
            "GPU_Temp",
            "Battery_Level",
            "Power_W",
            "App_RAM_Usage"
        )
    }

    @Volatile
    private var capturing = false
    private var currentLoggingMode = LoggingMode.PER_APP // Default to per-app logging

    private var recording: CsvRecording? = null
    private var listener: CaptureStateListener? = null
    private val perAppLogManager = PerAppLogManager.getInstance()
    
    fun setCaptureStateListener(listener: CaptureStateListener?) {
        this.listener = listener
    }

    fun startCapture() {
        capturing = true
        if (currentLoggingMode == LoggingMode.GLOBAL) {
            recording = newRecording()
        }
        listener?.onCaptureStarted()
    }

    fun stopCapture() {
        capturing = false
        if (currentLoggingMode == LoggingMode.PER_APP) {
            perAppLogManager.stopAllPerAppLogging()
        }
        listener?.onCaptureStopped()
    }
    
    fun clearData() {
        recording = newRecording()
    }
    
    fun getDataSize(): Int {
        return recording?.let { it.rowCount + 1 } ?: 0
    }

    fun isCapturing(): Boolean {
        return capturing
    }

    fun addOverlayData(
        dateTime: String,
        packageName: String,
        fps: String,
        frameTime: String,
        batteryTemp: String,
        cpuUsage: String,
        cpuClock: String,
        cpuTemp: String,
        ramUsage: String,
        ramSpeed: String,
        ramTemp: String,
        gpuUsage: String,
        gpuClock: String,
        gpuTemp: String,
        batteryLevel: String,
        powerWatt: String,
        appRamUsage: String
    ) {
        if (!capturing) return

        when (currentLoggingMode) {
            LoggingMode.GLOBAL -> {
                val row = arrayOf(
                    dateTime,
                    packageName,
                    fps,
                    frameTime,
                    batteryTemp,
                    cpuUsage,
                    cpuClock,
                    cpuTemp,
                    ramUsage,
                    ramSpeed,
                    ramTemp,
                    gpuUsage,
                    gpuClock,
                    gpuTemp,
                    batteryLevel,
                    powerWatt,
                    appRamUsage
                )
                try {
                    recording?.append(row.asList())
                } catch (e: Exception) {
                    capturing = false
                    android.util.Log.e("GameDataExport", "Recording retained for retry", e)
                }
            }
            LoggingMode.PER_APP -> {
                // Add data to per-app logging system
                perAppLogManager.addPerAppData(
                    packageName,
                    dateTime,
                    fps,
                    frameTime,
                    batteryTemp,
                    cpuUsage,
                    cpuClock,
                    cpuTemp,
                    ramUsage,
                    ramSpeed,
                    ramTemp,
                    gpuUsage,
                    gpuClock,
                    gpuTemp,
                    batteryLevel,
                    powerWatt,
                    appRamUsage
                )
            }
        }
    }

    private fun newRecording(): CsvRecording {
        val app = android.app.ActivityThread.currentApplication()
            ?: error("Application is not initialized")
        val dir = File(app.filesDir, "fps_records")
        return CsvRecording(File(dir, "GameBar_log_${UUID.randomUUID()}.csv.partial"),
            CSV_HEADER.asList())
    }

    fun exportDataToCsv() {
        if (currentLoggingMode != LoggingMode.GLOBAL) return
        val current = recording ?: return
        val app = android.app.ActivityThread.currentApplication() ?: return
        val target = File(app.getExternalFilesDir(null) ?: app.filesDir,
            "GameBar_log_${UUID.randomUUID()}.csv")
        try {
            current.finish(target)
            recording = null
        } catch (e: Exception) {
            android.util.Log.e("GameDataExport", "Recording retained for retry", e)
        }
    }

    fun setLoggingMode(mode: LoggingMode) {
        currentLoggingMode = mode
    }

    fun getLoggingMode(): LoggingMode {
        return currentLoggingMode
    }

    fun getPerAppLogManager(): PerAppLogManager {
        return perAppLogManager
    }
}
