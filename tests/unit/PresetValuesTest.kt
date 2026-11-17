package com.android.gamebar
fun testPresetDefaults() {
    val snapshot = PresetValues.complete(emptyMap<String, Any>())
    check(snapshot["game_bar_cpu_usage_enable"] == true)
    check(snapshot["game_bar_text_size"] == 15)
    val changed = snapshot + ("game_bar_text_size" to 30)
    check(PresetValues.complete(changed)["game_bar_text_size"] == 30)
    check(PresetValues.complete(snapshot)["game_bar_text_size"] == 15)
}
