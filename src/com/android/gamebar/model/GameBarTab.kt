/*
 * SPDX-FileCopyrightText: 2026 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.gamebar.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.android.gamebar.R

enum class GameBarTab(
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int,
    @StringRes val headingRes: Int = titleRes,
) {
    GENERAL(R.string.gamebar_home, R.drawable.ic_nav_home, R.string.game_bar_title),
    MONITORS(R.string.gamebar_features, R.drawable.ic_nav_features),
    STYLE(R.string.gamebar_ui_style, R.drawable.ic_nav_customization),
    GESTURES(R.string.gamebar_gestures_tab, R.drawable.gamebar_preset_checked),
    PRESETS(R.string.gamebar_presets, R.drawable.ic_nav_presets, R.string.preset_category_title),
}
