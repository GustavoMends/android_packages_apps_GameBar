package com.android.gamebar

import com.android.gamebar.ui.components.formatPickerHex
import com.android.gamebar.ui.components.parsePickerHex
import com.android.gamebar.ui.components.pickerColorShades
import com.android.gamebar.ui.components.pickerPresetColors
import com.android.gamebar.ui.components.replacePickerRgb
import com.android.gamebar.ui.components.setPickerOpacity

fun testPickerOpacity() {
    val original = 0x65112233
    val opaquePixel = 0xFF123456.toInt()
    val translucentPixel = 0x209ABCDF
    val wallpaperColor = 0xFF405060.toInt()

    check(replacePickerRgb(original, opaquePixel) == 0x65123456)
    check(replacePickerRgb(0x00112233, translucentPixel) == 0x009ABCDF)
    check(replacePickerRgb(0xFF112233.toInt(), translucentPixel) == 0xFF9ABCDF.toInt())

    val adjusted = setPickerOpacity(original, 0.25f)
    check(adjusted == 0x40112233)
    val sampled = replacePickerRgb(adjusted, translucentPixel)
    check(sampled == 0x409ABCDF)
    check(replacePickerRgb(sampled, wallpaperColor) == 0x40405060)

    val argb = parsePickerHex("A7123456", showAlpha = true)
    check(argb == 0xA7123456.toInt())
    check(replacePickerRgb(checkNotNull(argb), wallpaperColor) == 0xA7405060.toInt())
    check(parsePickerHex("123456", showAlpha = true) == opaquePixel)
    check(parsePickerHex("A7123456", showAlpha = false) == null)
    check(formatPickerHex(translucentPixel, showAlpha = false) == "9ABCDF")

    for (alpha in 0..255) {
        val draft = replacePickerRgb(alpha shl 24, translucentPixel)
        check(draft ushr 24 == alpha)
        check(parsePickerHex(formatPickerHex(draft, showAlpha = true), showAlpha = true) == draft)
    }
}

fun testPickerPalette() {
    check(pickerPresetColors.size == 20)
    check(pickerPresetColors.distinct() == pickerPresetColors)
    check(pickerPresetColors.first() == 0xF44336)
    check(pickerPresetColors.last() == 0x000000)

    val legacyRedShades = listOf(
        0xFEECEB, 0xFCC7C3, 0xFAA19B, 0xF88279, 0xF66257, 0xD63B2F,
        0xB73229, 0x992A22, 0x7A221B, 0x4F1612, 0x491410, 0x370F0C,
    )
    val draft = setPickerOpacity(0x66112233, 0.25f)
    val preset = replacePickerRgb(draft, pickerPresetColors.first())
    check(preset == 0x40F44336)
    check(pickerColorShades(preset) == legacyRedShades)
    val shade = replacePickerRgb(preset, legacyRedShades.first())
    check(shade == 0x40FEECEB)
    check(formatPickerHex(shade, showAlpha = true) == "40FEECEB")
}
