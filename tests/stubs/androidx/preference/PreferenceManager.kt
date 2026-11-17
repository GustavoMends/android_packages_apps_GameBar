package androidx.preference
import android.content.Context
import android.content.SharedPreferences

class TestPreferences : SharedPreferences {
    private val values = mutableMapOf<String, String>()
    private val listeners = mutableListOf<SharedPreferences.OnSharedPreferenceChangeListener>()
    override fun getString(key: String, defaultValue: String?): String? = values[key] ?: defaultValue
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        listeners.add(listener)
    }
    fun setString(key: String, value: String) {
        values[key] = value
        listeners.toList().forEach { it.onSharedPreferenceChanged(this, key) }
    }
}
object PreferenceManager {
    val preferences = TestPreferences()
    @JvmStatic fun getDefaultSharedPreferences(context: Context): SharedPreferences = preferences
}
