package com.android.gamebar

import android.content.Context

/** Explain unavailable sampled lows using the same minimum as the calculation. */
internal fun fpsLowSampleNotice(context: Context, analytics: LogAnalytics): String? {
    val count = analytics.fpsTimeData.size
    val minimum1 = SampleStatistics.minimumSamples(0.01)
    val minimum01 = SampleStatistics.minimumSamples(0.001)
    if (count >= minimum01) return null
    return context.getString(R.string.gamebar_fps_low_insufficient_samples,
        minimum1, minimum01, count)
}
