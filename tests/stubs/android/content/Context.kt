package android.content

import android.view.WindowManager
import android.app.ActivityManager

open class Context {
    companion object {
        const val WINDOW_SERVICE = "window"
        const val ACTIVITY_SERVICE = "activity"
    }
    val applicationContext: Context get() = this
    val windowManager = WindowManager()
    val activityManager = ActivityManager()
    fun getSystemService(name: String): Any =
        if (name == WINDOW_SERVICE) windowManager else activityManager
}
interface SharedPreferences {
    fun getString(key: String, defaultValue: String?): String?
    fun registerOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener)
    fun interface OnSharedPreferenceChangeListener {
        fun onSharedPreferenceChanged(preferences: SharedPreferences, key: String?)
    }
}
