/*
 * SPDX-FileCopyrightText: 2025 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */


package com.android.gamebar

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.view.WindowManager
import android.window.TaskFpsCallback
import androidx.preference.PreferenceManager
import java.io.BufferedReader
import java.io.FileReader
import java.io.IOException
import java.lang.reflect.Field
import java.lang.reflect.Method

class GameBarFpsMeter private constructor(context: Context) {

    companion object {
        private const val TOLERANCE = 0.1f
        private const val STALENESS_THRESHOLD_MS = 2000L
        private const val TASK_CHECK_INTERVAL_MS = 1000L
        
        @Volatile
        private var INSTANCE: GameBarFpsMeter? = null

        @JvmStatic
        @Synchronized
        fun getInstance(context: Context): GameBarFpsMeter {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: GameBarFpsMeter(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val context: Context = context.applicationContext
    private val windowManager: WindowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
    private val reading = FpsReading(STALENESS_THRESHOLD_MS)
    private var taskFpsCallback: TaskFpsCallback? = null
    private var callbackRegistered = false
    private var currentTaskId = -1
    @Volatile private var lastFpsUpdateTime = android.os.SystemClock.elapsedRealtime()
    private val handler = Handler(android.os.Looper.getMainLooper())
    @Volatile private var running = false
    @Volatile private var generation = 0L
    private val restartRunnable = Runnable { if (consumers.isNotEmpty()) start() }
    
    // FPS history for percentile calculations
    private val fpsHistory = mutableListOf<Float>()
    private val maxHistorySize = 10000

    private fun newCallback(expectedGeneration: Long) = object : TaskFpsCallback() {
        override fun onFpsReported(fps: Float) = synchronized(reading) {
            if (!running || generation != expectedGeneration) return@synchronized
            if (fps.isFinite() && fps >= 0f) {
                reading.report(fps, android.os.SystemClock.elapsedRealtime())
                lastFpsUpdateTime = android.os.SystemClock.elapsedRealtime()
            }
        }
    }

    private val consumers = mutableSetOf<String>()
    private val methodListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "game_bar_fps_method" && consumers.isNotEmpty()) start()
    }

    init { prefs.registerOnSharedPreferenceChangeListener(methodListener) }


    fun acquire(consumer: String) {
        val first = consumers.isEmpty()
        consumers.add(consumer)
        if (first) {
            clearHistory()
            start()
        }
    }

    fun release(consumer: String) {
        consumers.remove(consumer)
        if (consumers.isEmpty()) stop()
    }

    private fun start() {
        stop()
        if (consumers.isEmpty()) return
        val method = prefs.getString("game_bar_fps_method", "new")
        if (method != "new") return
        running = true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val taskId = getFocusedTaskId()
            if (taskId <= 0) {
                handler.postDelayed(taskCheckRunnable, TASK_CHECK_INTERVAL_MS)
                return
            }
            if (currentTaskId != taskId) clearHistory()
            currentTaskId = taskId
            taskFpsCallback = newCallback(generation)
            try {
                taskFpsCallback?.let {
                    windowManager.registerTaskFpsCallback(currentTaskId, Runnable::run, it)
                    callbackRegistered = true
                }
            } catch (e: Exception) {
                // Ignore registration errors
            }
            lastFpsUpdateTime = android.os.SystemClock.elapsedRealtime()
            handler.postDelayed(taskCheckRunnable, TASK_CHECK_INTERVAL_MS)
        }
    }

    private fun stop() {
        synchronized(reading) {
            running = false
            generation++
            reading.invalidate()
        }
        handler.removeCallbacks(restartRunnable)
        handler.removeCallbacks(taskCheckRunnable)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (callbackRegistered) {
                try {
                    taskFpsCallback?.let {
                        windowManager.unregisterTaskFpsCallback(it)
                    }
                } catch (e: Exception) {
                    // Ignore unregistration errors
                }
                callbackRegistered = false
            }
            handler.removeCallbacks(taskCheckRunnable)
        }
    }

    fun getFps(): Float {
        val method = prefs.getString("game_bar_fps_method", "new")
        val fps = if (method == "legacy") {
            readLegacyFps()
        } else {
            reading.read(android.os.SystemClock.elapsedRealtime())
        }
        
        return fps
    }
    
    fun recordSample(fps: Float) {
        if (!fps.isFinite() || fps < 0f) return
        synchronized(fpsHistory) {
            fpsHistory.add(fps)
            if (fpsHistory.size > maxHistorySize) fpsHistory.removeAt(0)
        }
    }

    fun get1PercentLowFps(): Float = sampleLow(0.01)
    fun get01PercentLowFps(): Float = sampleLow(0.001)

    private fun sampleLow(fraction: Double): Float = synchronized(fpsHistory) {
        SampleStatistics.low(fpsHistory.map { it.toDouble() }, fraction)
            .takeIf { it.isFinite() }?.toFloat() ?: -1f
    }

    /**
     * Clear FPS history
     */
    fun clearHistory() {
        synchronized(fpsHistory) {
            fpsHistory.clear()
        }
    }

    private fun readLegacyFps(): Float {
        try {
            BufferedReader(FileReader(GameBarConfig.fpsSysfsPath ?: return -1f)).use { br ->
                val line = br.readLine()
                if (line != null && line.startsWith("fps:")) {
                    val parts = line.split("\\s+".toRegex())
                    if (parts.size >= 2) {
                        return parts[1].trim().toFloat()
                    }
                }
            }
        } catch (e: IOException) {
            // Ignore errors
        } catch (e: NumberFormatException) {
            // Ignore errors
        }
        return -1f
    }

    private val taskCheckRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val newTaskId = getFocusedTaskId()
                if (newTaskId > 0 && newTaskId != currentTaskId) {
                    reinitCallback()
                } else {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastFpsUpdateTime > STALENESS_THRESHOLD_MS) {
                        reinitCallback()
                    }
                }
                if (running) handler.postDelayed(this, TASK_CHECK_INTERVAL_MS)
            }
        }
    }

    private fun getFocusedTaskId(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return -1
        }
        try {
            val atmClass = Class.forName("android.app.ActivityTaskManager")
            val getServiceMethod = atmClass.getDeclaredMethod("getService")
            val atmService = getServiceMethod.invoke(null)
            val getFocusedRootTaskInfoMethod = atmService.javaClass.getMethod("getFocusedRootTaskInfo")
            val taskInfo = getFocusedRootTaskInfoMethod.invoke(atmService)
            if (taskInfo != null) {
                try {
                    val taskIdField = taskInfo.javaClass.getField("taskId")
                    return taskIdField.getInt(taskInfo)
                } catch (nsfe: NoSuchFieldException) {
                    try {
                        val taskIdField = taskInfo.javaClass.getField("mTaskId")
                        return taskIdField.getInt(taskInfo)
                    } catch (nsfe2: NoSuchFieldException) {
                        // Both field names failed
                    }
                }
            }
        } catch (e: Exception) {
            // Ignore reflection errors
        }
        return -1
    }

    private fun reinitCallback() {
        stop()
        handler.postDelayed(restartRunnable, 500)
    }
}
