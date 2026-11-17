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
}
