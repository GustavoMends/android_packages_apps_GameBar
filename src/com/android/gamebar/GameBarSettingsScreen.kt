/*
 * SPDX-FileCopyrightText: 2026 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.gamebar

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import com.android.gamebar.colorpicker.ColorPickerDialog
import com.android.gamebar.colorpicker.ColorPickerDialogListener
import com.android.gamebar.colorpicker.ColorShape
import com.android.gamebar.ui.components.GameBarFloatingBottomNavBar
import com.android.gamebar.ui.components.GameBarLottieCard
import com.android.gamebar.ui.components.GameBarNavTab
import com.android.gamebar.ui.components.HeaderCard
import com.android.gamebar.ui.components.HomeMenuCard
import com.android.gamebar.ui.components.SelectOption
import com.android.gamebar.ui.components.SettingsActionRow
import com.android.gamebar.ui.components.SettingsCustomSliderRow
import com.android.gamebar.ui.components.SettingsSectionCard
import com.android.gamebar.ui.components.SettingsSelectRow
import com.android.gamebar.ui.components.SettingsSwitchRow
import com.android.gamebar.ui.theme.UiStyleController
import java.io.File

@Composable
fun GameBarSettingsScreen(
    onOpenPerAppConfig: () -> Unit,
    onOpenFpsRecord: () -> Unit,
    onOpenFontSelector: () -> Unit,
    onOpenPresetManager: () -> Unit,
    onToggleLauncherIcon: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    UiStyleController.ensureInitialized(context)
    val amoledBlackEnabled by UiStyleController.amoledBlackEnabled.collectAsState()
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val presetManager = remember { PresetManager.getInstance(context) }
    var selectedTab by remember { mutableStateOf(GameBarNavTab.HOME) }
    var preferenceRevision by remember { mutableStateOf(0) }

    fun putBoolean(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()
    fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()
    fun readGestureAction(key: String, defaultValue: String): String {
        val raw = prefs.getString(key, defaultValue) ?: defaultValue
        return if (raw == "capture_logs") {
            putString(key, "toggle_fps_logging")
            "toggle_fps_logging"
        } else {
            raw
        }
    }

    fun applyPrefs(rebuild: Boolean = false) {
        if (!GameBar.isInstanceCreated()) return
        val gameBar = GameBar.getInstance(context)
        gameBar.applyPreferences()
        if (rebuild && GameBar.isShowing()) {
            gameBar.hide()
            gameBar.show()
        }
    }

    var showSavePresetDialog by remember { mutableStateOf(false) }
    var savePresetName by remember { mutableStateOf("") }
    var showResetDefaultsDialog by remember { mutableStateOf(false) }
    var fpsRecordControlEnabled by remember {
        mutableStateOf(prefs.getBoolean("game_bar_fps_record_control_enabled", false))
    }

    val importPresetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val imported = runCatching {
            val tmp = File(context.cacheDir, "gamebar_import_${System.currentTimeMillis()}.json")
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            } ?: return@runCatching false
            val result = presetManager.importPreset(tmp)
            tmp.delete()
            result
        }.getOrDefault(false)
        Toast.makeText(
            context,
            if (imported) context.getString(R.string.toast_preset_imported) else context.getString(R.string.toast_preset_import_failed),
            Toast.LENGTH_SHORT
        ).show()
    }

    var gameBarEnabled by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_enable", false)) }
    var autoEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_auto_enable", false)) }

    androidx.compose.runtime.DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { sharedPrefs, key ->
            preferenceRevision++
            when (key) {
                "game_bar_enable" -> gameBarEnabled = sharedPrefs.getBoolean(key, false)
                "game_bar_auto_enable" -> autoEnable = sharedPrefs.getBoolean(key, false)
                "game_bar_fps_record_control_enabled" -> fpsRecordControlEnabled = sharedPrefs.getBoolean(key, false)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
    var showLauncherIcon by remember {
        mutableStateOf(
            context.getSharedPreferences(GameBarSettingsActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(GameBarSettingsActivity.KEY_SHOW_LAUNCHER_ICON, true)
        )
    }

    var fpsEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_fps_enable", true)) }
    var frameTimeEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_frame_time_enable", false)) }
    var tempEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_temp_enable", false)) }
    var cpuUsageEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_cpu_usage_enable", true)) }
    var cpuClockEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_cpu_clock_enable", false)) }
    var cpuTempEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_cpu_temp_enable", false)) }
    var ramEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_ram_enable", false)) }
    var ramSpeedEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_ram_speed_enable", false)) }
    var ramTempEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_ram_temp_enable", false)) }
    var gpuUsageEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_gpu_usage_enable", true)) }
    var gpuClockEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_gpu_clock_enable", false)) }
    var gpuTempEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_gpu_temp_enable", false)) }

    var fpsDisplayMode by remember(preferenceRevision) { mutableStateOf(prefs.getString("game_bar_fps_display_mode", "basic") ?: "basic") }
    var fpsMethod by remember(preferenceRevision) { mutableStateOf(prefs.getString("game_bar_fps_method", "new") ?: "new") }

    var textSize by remember(preferenceRevision) { mutableStateOf(prefs.getInt("game_bar_text_size", 15)) }
    var bgAlpha by remember(preferenceRevision) { mutableStateOf(prefs.getInt("game_bar_background_alpha", 255)) }
    var bgColor by remember(preferenceRevision) { mutableStateOf(prefs.getInt("game_bar_background_color", 0xFF0D1117.toInt())) }
    var cornerRadius by remember(preferenceRevision) { mutableStateOf(prefs.getInt("game_bar_corner_radius", 30)) }
    var paddingValue by remember(preferenceRevision) { mutableStateOf(prefs.getInt("game_bar_padding", 4)) }
    var itemSpacing by remember(preferenceRevision) { mutableStateOf(prefs.getInt("game_bar_item_spacing", 8)) }
    var overlayWidthDp by remember(preferenceRevision) { mutableStateOf(prefs.getInt("game_bar_overlay_width_dp", 280)) }
    var updateInterval by remember(preferenceRevision) { mutableStateOf(prefs.getString("game_bar_update_interval", "1000") ?: "1000") }
    var titleColor by remember(preferenceRevision) { mutableStateOf(prefs.getInt("game_bar_title_color", 0xFF9FCEDE.toInt())) }
    var valueColor by remember(preferenceRevision) { mutableStateOf(prefs.getInt("game_bar_value_color", 0xFFFFB347.toInt())) }
    var overlayFormat by remember(preferenceRevision) { mutableStateOf(prefs.getString("game_bar_format", "full") ?: "full") }
    var splitMode by remember(preferenceRevision) { mutableStateOf(prefs.getString("game_bar_split_mode", "side_by_side") ?: "side_by_side") }

    var singleTapEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_single_tap_enable", true)) }
    var singleTapFunction by remember(preferenceRevision) { mutableStateOf(readGestureAction("game_bar_single_tap_function", "toggle_format")) }
    var doubleTapEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_doubletap_enable", true)) }
    var doubleTapFunction by remember(preferenceRevision) { mutableStateOf(readGestureAction("game_bar_doubletap_function", "toggle_fps_logging")) }
    var longPressEnable by remember(preferenceRevision) { mutableStateOf(prefs.getBoolean("game_bar_longpress_enable", true)) }
    var longPressFunction by remember(preferenceRevision) { mutableStateOf(readGestureAction("game_bar_longpress_function", "load_preset")) }
    var longPressTimeout by remember(preferenceRevision) { mutableStateOf(prefs.getString("game_bar_longpress_timeout", "500") ?: "500") }

    val fpsDisplayOptions = listOf(
        SelectOption("basic", context.getString(R.string.gamebar_basic_current_fps_only)),
        SelectOption("advanced", context.getString(R.string.gamebar_advanced_current_1_percent_0_1_percent_low)),
    )
    val fpsMethodOptions = listOf(
        SelectOption("new", context.getString(R.string.gamebar_new_api_default)),
        SelectOption("legacy", context.getString(R.string.gamebar_legacy_sysfs)),
    )
    val intervalOptions = listOf(
        SelectOption("500", context.getString(R.string.gamebar_every_500ms)),
        SelectOption("1000", context.getString(R.string.gamebar_every_second)),
        SelectOption("2000", context.getString(R.string.gamebar_every_2_seconds)),
        SelectOption("5000", context.getString(R.string.gamebar_every_5_seconds)),
    )
    val overlayFormatOptions = listOf(SelectOption("full", context.getString(R.string.gamebar_full)), SelectOption("minimal", context.getString(R.string.gamebar_minimal)))
    val splitModeOptions = listOf(SelectOption("side_by_side", context.getString(R.string.gamebar_side_by_side)), SelectOption("stacked", context.getString(R.string.gamebar_stacked)))
    val gestureOptions = listOf(
        SelectOption("no_action", context.getString(R.string.gamebar_no_action)),
        SelectOption("toggle_fps_logging", context.getString(R.string.gamebar_start_stop_fps_logging)),
        SelectOption("adjust_length", context.getString(R.string.gamebar_length_adjustment_mode)),
        SelectOption("toggle_format", context.getString(R.string.gamebar_toggle_full_minimal_format)),
        SelectOption("open_settings", context.getString(R.string.gamebar_open_gamebar_settings)),
        SelectOption("take_screenshot", context.getString(R.string.gamebar_take_screenshot)),
        SelectOption("screen_record", context.getString(R.string.gamebar_start_stop_screen_record)),
        SelectOption("load_preset", context.getString(R.string.gamebar_load_preset_quick)),
    )
    val longPressOptions = listOf(
        SelectOption("500", context.getString(R.string.gamebar_0_5_seconds)),
        SelectOption("1000", context.getString(R.string.gamebar_1_second)),
        SelectOption("2000", context.getString(R.string.gamebar_2_seconds)),
        SelectOption("3000", context.getString(R.string.gamebar_3_seconds)),
    )
    fun colorLabel(color: Int): String = String.format("#%08X", color)
    fun openColorPicker(dialogId: Int, currentColor: Int, showAlpha: Boolean) {
        val activity = context as? FragmentActivity ?: return
        val picker = ColorPickerDialog.newBuilder()
            .setDialogId(dialogId)
            .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
            .setDialogTitle(R.string.gamebar_default_title)
            .setColorShape(ColorShape.CIRCLE)
            .setAllowPresets(true)
            .setAllowCustom(true)
            .setShowAlphaSlider(showAlpha)
            .setShowColorShades(true)
            .setColor(currentColor)
            .create()
        picker.show(activity.supportFragmentManager, "gamebar-color-$dialogId")
    }

    val pageTitle = when (selectedTab) {
        GameBarNavTab.HOME -> stringResource(R.string.game_bar_title)
        GameBarNavTab.FEATURES -> context.getString(R.string.gamebar_overlay_features)
        GameBarNavTab.CUSTOMIZATION -> context.getString(R.string.gamebar_customization)
        GameBarNavTab.FPS_RECORD -> stringResource(R.string.fps_record_title)
        GameBarNavTab.PRESETS -> stringResource(R.string.preset_category_title)
    }
    val pageSummary = when (selectedTab) {
        GameBarNavTab.HOME -> stringResource(R.string.game_bar_summary)
        GameBarNavTab.FEATURES -> context.getString(R.string.gamebar_overlay_features_and_fps_method)
        GameBarNavTab.CUSTOMIZATION -> context.getString(R.string.gamebar_customization_summary)
        GameBarNavTab.FPS_RECORD -> stringResource(R.string.fps_record_summary)
        GameBarNavTab.PRESETS -> stringResource(R.string.preset_category_summary)
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.surface) { scaffoldPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surface,
                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f)
                        )
                    )
                )
                .padding(scaffoldPadding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { HeaderCard(pageTitle, pageSummary) }
                when (selectedTab) {
                    GameBarNavTab.HOME -> {
                        item { GameBarLottieCard() }
                        item {
                            SettingsSectionCard(title = context.getString(R.string.gamebar_main_switch), showHeader = false) {
                                SettingsSwitchRow(
                                    title = context.getString(R.string.gamebar_enable_gamebar_overlay),
                                    summary = stringResource(R.string.game_bar_summary),
                                    checked = gameBarEnabled
                                ) { checked ->
                                    if (checked && !Settings.canDrawOverlays(context)) {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                        gameBarEnabled = false
                                        putBoolean("game_bar_enable", false)
                                        return@SettingsSwitchRow
                                    }
                                    gameBarEnabled = checked
                                    putBoolean("game_bar_enable", checked)
                                    if (checked) {
                                        val gameBar = GameBar.getInstance(context)
                                        gameBar.hide()
                                        gameBar.applyPreferences()
                                        gameBar.show()
                                        context.startService(Intent(context, GameBarMonitorService::class.java))
                                    } else {
                                        if (GameBar.isInstanceCreated()) {
                                            GameBar.getInstance(context).hide()
                                            GameBar.destroyInstance()
                                        }
                                        if (!autoEnable) context.stopService(Intent(context, GameBarMonitorService::class.java))
                                    }
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    HomeMenuCard(
                                        title = context.getString(R.string.gamebar_features),
                                        summary = context.getString(R.string.gamebar_stats_methods),
                                        iconRes = GameBarNavTab.FEATURES.iconRes
                                    ) {
                                        selectedTab = GameBarNavTab.FEATURES
                                    }
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    HomeMenuCard(
                                        title = context.getString(R.string.gamebar_ui_style),
                                        summary = context.getString(R.string.gamebar_customizations),
                                        iconRes = GameBarNavTab.CUSTOMIZATION.iconRes
                                    ) {
                                        selectedTab = GameBarNavTab.CUSTOMIZATION
                                    }
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    HomeMenuCard(
                                        title = context.getString(R.string.gamebar_records),
                                        summary = context.getString(R.string.gamebar_fps_tracking_logs),
                                        iconRes = GameBarNavTab.FPS_RECORD.iconRes
                                    ) {
                                        selectedTab = GameBarNavTab.FPS_RECORD
                                    }
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    HomeMenuCard(
                                        title = context.getString(R.string.gamebar_settings),
                                        summary = context.getString(R.string.gamebar_app_configs),
                                        iconRes = GameBarNavTab.PRESETS.iconRes
                                    ) {
                                        selectedTab = GameBarNavTab.PRESETS
                                    }
                                }
                            }
                        }
                    }

                    GameBarNavTab.FEATURES -> {
                        item {
                            SettingsSectionCard(title = context.getString(R.string.gamebar_overlay_features)) {
                                SettingsSwitchRow(context.getString(R.string.gamebar_fps_overlay), context.getString(R.string.gamebar_show_current_fps), fpsEnable) { fpsEnable = it; putBoolean("game_bar_fps_enable", it); applyPrefs() }
                                SettingsSelectRow(context.getString(R.string.gamebar_fps_display_mode), fpsDisplayMode, fpsDisplayOptions) { fpsDisplayMode = it; putString("game_bar_fps_display_mode", it); applyPrefs(rebuild = true) }
                                SettingsSelectRow(context.getString(R.string.gamebar_select_fps_method), fpsMethod, fpsMethodOptions) {
                                    fpsMethod = it
                                    putString("game_bar_fps_method", it)
                                    applyPrefs(rebuild = true)
                                }
                                SettingsSwitchRow(context.getString(R.string.gamebar_estimated_frame_interval), context.getString(R.string.gamebar_frame_interval_summary), frameTimeEnable) { frameTimeEnable = it; putBoolean("game_bar_frame_time_enable", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_device_temperature), context.getString(R.string.gamebar_show_device_temperature), tempEnable) { tempEnable = it; putBoolean("game_bar_temp_enable", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_cpu_usage), context.getString(R.string.gamebar_show_current_cpu_usage), cpuUsageEnable) { cpuUsageEnable = it; putBoolean("game_bar_cpu_usage_enable", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_cpu_clock_speeds), context.getString(R.string.gamebar_show_current_cpu_clock_speeds_for_each_core), cpuClockEnable) { cpuClockEnable = it; putBoolean("game_bar_cpu_clock_enable", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_cpu_temperature), context.getString(R.string.gamebar_show_cpu_temperature), cpuTempEnable) { cpuTempEnable = it; putBoolean("game_bar_cpu_temp_enable", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_ram_usage), context.getString(R.string.gamebar_show_current_ram_usage_in_mb), ramEnable) { ramEnable = it; putBoolean("game_bar_ram_enable", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_ram_frequency), context.getString(R.string.gamebar_show_current_ram_frequency_bus_in_ghz), ramSpeedEnable) { ramSpeedEnable = it; putBoolean("game_bar_ram_speed_enable", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_ram_temperature), context.getString(R.string.gamebar_show_current_ram_temperature), ramTempEnable) { ramTempEnable = it; putBoolean("game_bar_ram_temp_enable", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_gpu_usage), context.getString(R.string.gamebar_show_gpu_usage_percentage), gpuUsageEnable) { gpuUsageEnable = it; putBoolean("game_bar_gpu_usage_enable", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_gpu_clock_speed), context.getString(R.string.gamebar_show_current_gpu_clock_frequency), gpuClockEnable) { gpuClockEnable = it; putBoolean("game_bar_gpu_clock_enable", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_gpu_temperature), context.getString(R.string.gamebar_show_current_gpu_temperature), gpuTempEnable) { gpuTempEnable = it; putBoolean("game_bar_gpu_temp_enable", it); applyPrefs() }
                            }
                        }
                    }

                    GameBarNavTab.CUSTOMIZATION -> {
                        item {
                            SettingsSectionCard(title = context.getString(R.string.gamebar_customization)) {
                                SettingsCustomSliderRow(context.getString(R.string.gamebar_text_size), textSize, 5, 50, defaultValue = 15) { textSize = it; putInt("game_bar_text_size", it); applyPrefs() }
                                SettingsCustomSliderRow(context.getString(R.string.gamebar_background_transparency), bgAlpha, 0, 255, defaultValue = 255) { bgAlpha = it; putInt("game_bar_background_alpha", it); applyPrefs() }
                                SettingsActionRow(context.getString(R.string.gamebar_overlay_background_color), colorLabel(bgColor)) {
                                    openColorPicker(dialogId = 1001, currentColor = (bgColor and 0x00FFFFFF) or (bgAlpha shl 24), showAlpha = true)
                                }
                                SettingsCustomSliderRow(context.getString(R.string.gamebar_overlay_corner_radius), cornerRadius, 0, 100, defaultValue = 30) { cornerRadius = it; putInt("game_bar_corner_radius", it); applyPrefs() }
                                SettingsCustomSliderRow(context.getString(R.string.gamebar_overlay_padding), paddingValue, 0, 64, defaultValue = 4) { paddingValue = it; putInt("game_bar_padding", it); applyPrefs() }
                                SettingsCustomSliderRow(context.getString(R.string.gamebar_item_spacing), itemSpacing, 0, 50, defaultValue = 8) { itemSpacing = it; putInt("game_bar_item_spacing", it); applyPrefs() }
                                SettingsCustomSliderRow(context.getString(R.string.gamebar_overlay_length), overlayWidthDp, 160, 720, defaultValue = 280, units = "dp") {
                                    overlayWidthDp = it
                                    putInt("game_bar_overlay_width_dp", it)
                                    applyPrefs()
                                }
                                SettingsSelectRow(context.getString(R.string.gamebar_update_interval), updateInterval, intervalOptions) { updateInterval = it; putString("game_bar_update_interval", it); applyPrefs() }
                                SettingsActionRow(context.getString(R.string.gamebar_stat_title_color), colorLabel(titleColor)) {
                                    openColorPicker(dialogId = 1002, currentColor = titleColor, showAlpha = false)
                                }
                                SettingsActionRow(context.getString(R.string.gamebar_stat_value_color), colorLabel(valueColor)) {
                                    openColorPicker(dialogId = 1003, currentColor = valueColor, showAlpha = false)
                                }
                                SettingsActionRow(context.getString(R.string.gamebar_overlay_font_style), context.getString(R.string.gamebar_choose_custom_font_for_overlay_text), onOpenFontSelector)
                                SettingsSelectRow(context.getString(R.string.gamebar_overlay_format), overlayFormat, overlayFormatOptions) { overlayFormat = it; putString("game_bar_format", it); applyPrefs() }
                            }
                        }
                        item {
                            SettingsSectionCard(title = context.getString(R.string.gamebar_split_config)) {
                                SettingsSelectRow(context.getString(R.string.gamebar_split_mode), splitMode, splitModeOptions) {
                                    splitMode = it; putString("game_bar_split_mode", it); applyPrefs()
                                }
                            }
                        }
                        item {
                            SettingsSectionCard(title = context.getString(R.string.gamebar_overlay_gesture_controls)) {
                                SettingsSwitchRow(context.getString(R.string.gamebar_enable_single_tap), context.getString(R.string.gamebar_tap_once_to_perform_an_action), singleTapEnable) { singleTapEnable = it; putBoolean("game_bar_single_tap_enable", it); applyPrefs() }
                                SettingsSelectRow(context.getString(R.string.gamebar_single_tap_function), singleTapFunction, gestureOptions, singleTapEnable) { singleTapFunction = it; putString("game_bar_single_tap_function", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_enable_double_tap), context.getString(R.string.gamebar_double_tap_to_perform_an_action), doubleTapEnable) { doubleTapEnable = it; putBoolean("game_bar_doubletap_enable", it); applyPrefs() }
                                SettingsSelectRow(context.getString(R.string.gamebar_double_tap_function), doubleTapFunction, gestureOptions, doubleTapEnable) { doubleTapFunction = it; putString("game_bar_doubletap_function", it); applyPrefs() }
                                SettingsSwitchRow(context.getString(R.string.gamebar_enable_long_press), context.getString(R.string.gamebar_long_press_to_perform_an_action), longPressEnable) { longPressEnable = it; putBoolean("game_bar_longpress_enable", it); applyPrefs() }
                                SettingsSelectRow(context.getString(R.string.gamebar_long_press_function), longPressFunction, gestureOptions, longPressEnable) { longPressFunction = it; putString("game_bar_longpress_function", it); applyPrefs() }
                                SettingsSelectRow(context.getString(R.string.gamebar_long_press_duration), longPressTimeout, longPressOptions, longPressEnable) { longPressTimeout = it; putString("game_bar_longpress_timeout", it); applyPrefs() }
                            }
                        }
                    }

                    GameBarNavTab.FPS_RECORD -> {
                        item {
                            SettingsSectionCard(title = stringResource(R.string.fps_record_title), summary = stringResource(R.string.fps_record_summary)) {
                                SettingsSwitchRow(
                                    context.getString(R.string.gamebar_floating_recording_control),
                                    context.getString(R.string.gamebar_recording_control_summary),
                                    fpsRecordControlEnabled
                                ) { enabled ->
                                    fpsRecordControlEnabled = enabled
                                    putBoolean("game_bar_fps_record_control_enabled", enabled)
                                    val svcIntent = Intent(context, FpsRecordControlOverlayService::class.java).apply {
                                        action = FpsRecordControlOverlayService.ACTION_SET_ENABLED
                                        putExtra(FpsRecordControlOverlayService.EXTRA_ENABLED, enabled)
                                    }
                                    context.startService(svcIntent)
                                }
                                SettingsActionRow(stringResource(R.string.fps_record_title), stringResource(R.string.fps_record_summary), onOpenFpsRecord)
                            }
                        }
                    }

                    GameBarNavTab.PRESETS -> {
                        item {
                            SettingsSectionCard(title = context.getString(R.string.gamebar_theme_and_appearance)) {
                                SettingsSwitchRow(
                                    title = context.getString(R.string.gamebar_amoled_black_theme),
                                    summary = context.getString(R.string.gamebar_amoled_theme_summary),
                                    checked = amoledBlackEnabled
                                ) {
                                    UiStyleController.setAmoledBlackEnabled(context, it)
                                }
                            }
                        }
                        item {
                            SettingsSectionCard(title = context.getString(R.string.gamebar_per_app_gamebar)) {
                                SettingsSwitchRow(
                                    context.getString(R.string.gamebar_auto_enable_gamebar_for_selected_apps),
                                    context.getString(R.string.gamebar_auto_enable_summary),
                                    autoEnable
                                ) {
                                    autoEnable = it
                                    putBoolean("game_bar_auto_enable", it)
                                    if (it || gameBarEnabled) {
                                        context.startService(Intent(context, GameBarMonitorService::class.java))
                                    } else {
                                        context.stopService(Intent(context, GameBarMonitorService::class.java))
                                    }
                                }
                                SettingsActionRow(context.getString(R.string.gamebar_configure_apps), context.getString(R.string.gamebar_choose_which_apps_will_auto_enable_gamebar), onOpenPerAppConfig)
                            }
                        }
                        item {
                            SettingsSectionCard(title = context.getString(R.string.gamebar_launcher_icon), showHeader = false) {
                                SettingsSwitchRow(
                                    context.getString(R.string.show_launcher_icon),
                                    context.getString(R.string.gamebar_show_or_hide_gamebar_icon_in_launcher),
                                    showLauncherIcon
                                ) {
                                    showLauncherIcon = it
                                    context.getSharedPreferences(GameBarSettingsActivity.PREFS_NAME, Context.MODE_PRIVATE)
                                        .edit().putBoolean(GameBarSettingsActivity.KEY_SHOW_LAUNCHER_ICON, it).apply()
                                    onToggleLauncherIcon(it)
                                }
                            }
                        }
                        item {
                            SettingsSectionCard(title = stringResource(R.string.preset_category_title), summary = stringResource(R.string.preset_category_summary)) {
                                SettingsActionRow(
                                    title = stringResource(R.string.preset_save_current),
                                    summary = stringResource(R.string.preset_save_current_summary)
                                ) { showSavePresetDialog = true }
                                SettingsActionRow(
                                    title = stringResource(R.string.preset_import),
                                    summary = stringResource(R.string.preset_import_summary)
                                ) { importPresetLauncher.launch("application/json") }
                                SettingsActionRow(
                                    title = stringResource(R.string.preset_reset_default),
                                    summary = stringResource(R.string.preset_reset_default_summary)
                                ) { showResetDefaultsDialog = true }
                                SettingsActionRow(
                                    title = stringResource(R.string.preset_saved_presets),
                                    summary = context.getString(R.string.gamebar_view_and_manage_your_saved_presets),
                                    onClick = onOpenPresetManager
                                )
                            }
                        }
                        item {
                            AboutGameBarCard()
                        }
                    }
                }
            }

            GameBarFloatingBottomNavBar(
                selected = selectedTab,
                onTabSelected = { selectedTab = it },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text(stringResource(R.string.dialog_title_save_preset)) },
            text = {
                OutlinedTextField(
                    value = savePresetName,
                    onValueChange = { savePresetName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.hint_preset_name)) }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = savePresetName.trim()
                    if (name.isEmpty()) {
                        Toast.makeText(context, R.string.toast_preset_name_empty, Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    val ok = presetManager.savePreset(name)
                    Toast.makeText(
                        context,
                        if (ok) context.getString(R.string.toast_preset_saved, name) else context.getString(R.string.toast_preset_save_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                    if (ok) {
                        savePresetName = ""
                        showSavePresetDialog = false
                    }
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text(stringResource(android.R.string.cancel)) }
            }
        )
    }

    if (showResetDefaultsDialog) {
        AlertDialog(
            onDismissRequest = { showResetDefaultsDialog = false },
            title = { Text(stringResource(R.string.preset_reset_default)) },
            text = { Text(stringResource(R.string.dialog_message_reset_default)) },
            confirmButton = {
                TextButton(onClick = {
                    val ok = presetManager.resetToDefaults()
                    Toast.makeText(
                        context,
                        if (ok) context.getString(R.string.toast_preset_reset_success) else context.getString(R.string.toast_preset_load_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                    showResetDefaultsDialog = false
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showResetDefaultsDialog = false }) { Text(stringResource(android.R.string.cancel)) }
            }
        )
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun AboutGameBarCard() {
    val context = LocalContext.current
    androidx.compose.material3.ElevatedCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        colors = androidx.compose.material3.CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val packageInfo = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            val versionName = packageInfo?.versionName ?: "1.0"
            
            Text(
                text = context.getString(R.string.gamebar_about_version, versionName),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = context.getString(R.string.gamebar_about_description),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx ->
                    android.widget.ImageView(ctx).apply {
                        setImageDrawable(ctx.packageManager.getApplicationIcon(ctx.packageName))
                        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    }
                },
                modifier = Modifier
                    .size(100.dp)
                    .clip(RoundedCornerShape(20.dp))
            )

            Text(
                text = context.getString(R.string.gamebar_about_author),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                androidx.compose.material3.Button(
                    onClick = { 
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/kenway214/packages_apps_GameBar")))
                    },
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    androidx.compose.material3.Icon(
                        painter = androidx.compose.ui.res.painterResource(id = R.drawable.brand_github),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(context.getString(R.string.gamebar_github))
                }
                
                androidx.compose.material3.Button(
                    onClick = { 
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/kenway214/packages_apps_GameBar/issues")))
                    },
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(context.getString(R.string.gamebar_issues))
                }

                androidx.compose.material3.Button(
                    onClick = { 
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/pandemonium_haydn")))
                    },
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    androidx.compose.material3.Icon(
                        painter = androidx.compose.ui.res.painterResource(id = R.drawable.brand_telegram),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(context.getString(R.string.gamebar_support))
                }

                androidx.compose.material3.Button(
                    onClick = {
                        val url = context.getString(R.string.game_bar_user_guide_url)
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    },
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(context.getString(R.string.gamebar_guide))
                }
            }
        }
    }
}
