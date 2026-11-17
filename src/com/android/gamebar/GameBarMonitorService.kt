/*
 * SPDX-FileCopyrightText: 2025 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */


package com.android.gamebar

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.preference.PreferenceManager

class GameBarMonitorService : Service() {

    private var handler: Handler? = null
    private var monitorRunnable: Runnable? = null
    @Volatile
    private var isRunning = false

    private var lastForegroundApp = ""
    private val perAppLogManager = PerAppLogManager.getInstance()

    companion object {
        private const val MONITOR_INTERVAL = 2000L // 2 seconds
    }

    override fun onCreate() {
        super.onCreate()
        handler = Handler(Looper.getMainLooper())
        monitorRunnable = object : Runnable {
            override fun run() {
                if (isRunning) {
                    monitorForegroundApp()
                    if (isRunning && handler != null) {
                        handler!!.postDelayed(this, MONITOR_INTERVAL)
                    }
                }
            }
        }
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!isRunning) {
            isRunning = true
            handler?.let { h ->
                monitorRunnable?.let { r ->
                    h.post(r)
                }
            }
        }
        return START_STICKY
    }
    
    private fun monitorForegroundApp() {
        if (!isRunning) return
        try {
            val prefs = PreferenceManager.getDefaultSharedPreferences(this)
            val master = prefs.getBoolean("game_bar_enable", false)
            val automatic = prefs.getBoolean("game_bar_auto_enable", false)
            val foreground = ForegroundAppDetector.getForegroundPackageName(this)
            val selected = prefs.getStringSet(
                GameBarPerAppConfigFragment.PREF_AUTO_APPS, emptySet()).orEmpty()
            val shouldShow = master || (automatic && foreground in selected)
            if (shouldShow && !GameBar.isShowing()) {
                GameBar.getInstance(this).show()
            } else if (!shouldShow && GameBar.isShowing()) {
                GameBar.getInstance(this).hide()
            }

            if (foreground != lastForegroundApp) {
                if (lastForegroundApp.isNotEmpty() && lastForegroundApp != "Unknown") {
                    perAppLogManager.onAppWentToBackground(this, lastForegroundApp)
                }
                if (foreground.isNotEmpty() && foreground != "Unknown") {
                    perAppLogManager.onAppBecameForeground(this, foreground)
                }
                lastForegroundApp = foreground
            }
        } catch (e: Exception) {
            android.util.Log.e("GameBarMonitorService", "Error reconciling overlay", e)
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        
        handler?.let {
            monitorRunnable?.let { runnable ->
                it.removeCallbacks(runnable)
            }
            it.removeCallbacksAndMessages(null)
        }
        
        // Clean up GameBar instance
        try {
            GameBar.destroyInstance()
        } catch (e: Exception) {
            android.util.Log.e("GameBarMonitorService", "Error destroying GameBar instance", e)
        }
        
        // Clear state variables to prevent lingering references
        lastForegroundApp = ""
        handler = null
        monitorRunnable = null
    }
}
