package com.android.gamebar
fun testPresetDefaults() {
    val snapshot = PresetValues.complete(emptyMap<String, Any>())
    check(snapshot["game_bar_cpu_usage_enable"] == true)
    check(snapshot["game_bar_text_size"] == 15)
    val changed = snapshot + ("game_bar_text_size" to 30)
    check(PresetValues.complete(changed)["game_bar_text_size"] == 30)
    check(PresetValues.complete(snapshot)["game_bar_text_size"] == 15)
}

fun testPresetValidation() {
    check(runCatching { PresetValues.validate(mapOf("game_bar_text_size" to "15")) }.isFailure)
    check(runCatching { PresetValues.validate(mapOf("game_bar_update_interval" to "0")) }.isFailure)
    check(runCatching { PresetValues.validate(mapOf("game_bar_enable" to true)) }.isFailure)
    check(runCatching { PresetValues.validate(mapOf("game_bar_font_path" to "fonts/../../secret.ttf")) }.isFailure)
    check(PresetValues.validate(mapOf("game_bar_text_size" to 15L))["game_bar_text_size"] == 15)
}
