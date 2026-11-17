package com.android.gamebar

/** Effective preset defaults, shared by snapshots, restoration and validation. */
object PresetValues {
    val defaults: Map<String, Any> = linkedMapOf(
        "game_bar_fps_enable" to true,
        "game_bar_frame_time_enable" to false,
        "game_bar_temp_enable" to false,
        "game_bar_cpu_usage_enable" to true,
        "game_bar_cpu_clock_enable" to false,
        "game_bar_cpu_temp_enable" to false,
        "game_bar_ram_enable" to false,
        "game_bar_ram_speed_enable" to false,
        "game_bar_ram_temp_enable" to false,
        "game_bar_gpu_usage_enable" to true,
        "game_bar_gpu_clock_enable" to false,
        "game_bar_gpu_temp_enable" to false,
        "game_bar_fps_display_mode" to "basic",
        "game_bar_fps_method" to "new",
        "game_bar_text_size" to 15,
        "game_bar_background_alpha" to 255,
        "game_bar_background_color" to -15920873,
        "game_bar_corner_radius" to 30,
        "game_bar_padding" to 4,
        "game_bar_item_spacing" to 8,
        "game_bar_update_interval" to "1000",
        "game_bar_title_color" to -6304034,
        "game_bar_value_color" to -19641,
        "game_bar_text_color" to -1,
        "game_bar_font_path" to "fonts/Circular-Std-Bold.ttf",
        "game_bar_overlay_width_dp" to 280,
        "game_bar_format" to "full",
        "game_bar_split_mode" to "side_by_side",
        "game_bar_single_tap_enable" to true,
        "game_bar_single_tap_function" to "toggle_format",
        "game_bar_doubletap_enable" to true,
        "game_bar_doubletap_function" to "toggle_fps_logging",
        "game_bar_longpress_enable" to true,
        "game_bar_longpress_function" to "load_preset",
        "game_bar_longpress_timeout" to "500",
        "game_bar_auto_enable" to false
    )

    fun complete(stored: Map<String, *>): Map<String, Any> =
        defaults.mapValues { (key, fallback) -> stored[key] ?: fallback }
    private val choices = mapOf(
        "game_bar_fps_display_mode" to setOf("basic", "advanced"),
        "game_bar_fps_method" to setOf("new", "legacy"),
        "game_bar_format" to setOf("full", "minimal"),
        "game_bar_split_mode" to setOf("side_by_side", "stacked"),
        "game_bar_update_interval" to setOf("500", "1000", "2000", "5000"),
        "game_bar_longpress_timeout" to setOf("500", "1000", "2000", "3000")
    )
    private val ranges = mapOf(
        "game_bar_text_size" to 5..50,
        "game_bar_background_alpha" to 0..255,
        "game_bar_corner_radius" to 0..100,
        "game_bar_padding" to 0..64,
        "game_bar_item_spacing" to 0..50,
        "game_bar_overlay_width_dp" to 160..720
    )
    private val actions = setOf("no_action", "toggle_fps_logging", "adjust_length",
        "toggle_format", "open_settings", "take_screenshot", "screen_record", "load_preset")

    fun validate(settings: Map<String, Any>): Map<String, Any> = settings.mapValues { (key, raw) ->
        val expected = defaults[key] ?: throw IllegalArgumentException("Unknown preset key: $key")
        val value: Any = when (expected) {
            is Boolean -> { require(raw is Boolean) { "Expected boolean for $key" }; raw }
            is Int -> {
                require(raw is Int || raw is Long) { "Expected integer for $key" }
                val number = (raw as Number).toLong()
                require(number in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())
                number.toInt()
            }
            is String -> {
                require(raw is String) { "Expected string for $key" }
                if (raw == "capture_logs" && key.endsWith("_function")) "toggle_fps_logging" else raw
            }
            else -> error("Unsupported preset type")
        }
        ranges[key]?.let { require(value is Int && value in it) { "Out of range: $key" } }
        choices[key]?.let { require(value in it) { "Unknown option: $key" } }
        if (key.endsWith("_function")) require(value in actions) { "Unknown gesture action" }
        if (key == "game_bar_font_path") require(value == "default" ||
            (value as String).matches(Regex("fonts/[A-Za-z0-9_ .-]+\\.(ttf|otf)", RegexOption.IGNORE_CASE)))
        value
    }

}
