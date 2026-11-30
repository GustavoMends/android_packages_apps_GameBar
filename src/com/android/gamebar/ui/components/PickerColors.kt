/*
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.gamebar.ui.components

import java.util.Locale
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
