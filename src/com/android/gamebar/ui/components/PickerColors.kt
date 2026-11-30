/*
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.gamebar.ui.components

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun replacePickerRgb(color: Int, rgb: Int): Int =
    (color and 0xFF000000.toInt()) or (rgb and 0x00FFFFFF)

internal fun setPickerOpacity(color: Int, opacity: Float): Int {
    val alpha = (opacity * 255f).roundToInt().coerceIn(0, 255)
    return (alpha shl 24) or (color and 0x00FFFFFF)
}

internal fun formatPickerHex(color: Int, showAlpha: Boolean): String {
    return if (showAlpha) {
        String.format(Locale.ROOT, "%08X", color)
    } else {
        String.format(Locale.ROOT, "%06X", color and 0x00FFFFFF)
    }
}

internal fun parsePickerHex(value: String, showAlpha: Boolean): Int? {
    val clean = value.trim().removePrefix("#")
    if (clean.length != 6 && !(showAlpha && clean.length == 8)) return null
    if (!clean.all { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' }) return null
    val bits = clean.toLong(16).toInt()
    return if (clean.length == 6) bits or 0xFF000000.toInt() else bits
}

// The legacy MATERIAL_COLORS swatches and the optional black swatch.
internal val pickerPresetColors = listOf(
    0xF44336, 0xE91E63, 0xFF2C93, 0x9C27B0, 0x673AB7, 0x3F51B5, 0x2196F3,
    0x03A9F4, 0x00BCD4, 0x009688, 0x4CAF50, 0x8BC34A, 0xCDDC39, 0xFFEB3B,
    0xFFC107, 0xFF9800, 0x795548, 0x607D8B, 0x9E9E9E, 0x000000,
)

private val pickerShadeFractions = listOf(
    0.9, 0.7, 0.5, 0.333, 0.166, -0.125, -0.25, -0.375, -0.5, -0.675, -0.7, -0.775,
)

internal fun pickerColorShades(color: Int): List<Int> = pickerShadeFractions.map { fraction ->
    val target = if (fraction < 0) 0 else 255
    val amount = abs(fraction)

    fun shadeChannel(shift: Int): Int {
        val channel = (color ushr shift) and 0xFF
        return (channel + ((target - channel) * amount).roundToInt()) shl shift
    }

    shadeChannel(16) or shadeChannel(8) or shadeChannel(0)
}
