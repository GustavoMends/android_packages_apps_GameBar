package com.android.gamebar

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.UserHandle
import android.provider.Settings
import androidx.preference.PreferenceManager

/** Applies service side effects consistently for UI, tile, receiver and preset writes. */
object GameBarStateController {
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    fun initialize(context: Context) {
        if (listener != null) return
        val app = context.applicationContext
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "game_bar_enable" || key == "game_bar_auto_enable") {
                val master = prefs.getBoolean("game_bar_enable", false)
                val automatic = prefs.getBoolean("game_bar_auto_enable", false)
                Settings.System.putIntForUser(app.contentResolver, "game_bar_enabled",
                    if (master) 1 else 0, UserHandle.USER_CURRENT)
                val intent = Intent(app, GameBarMonitorService::class.java)
                if (master || automatic) app.startService(intent) else {
                    app.stopService(intent)
                    if (GameBar.isShowing()) GameBar.getInstance(app).hide()
                }
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener!!)
    }
}
