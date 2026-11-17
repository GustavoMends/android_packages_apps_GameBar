package com.android.gamebar

import kotlin.math.ceil

/** Statistics of equally spaced FPS samples, not individual frame timings. */
object SampleStatistics {
    fun low(values: List<Double>, fraction: Double): Double {
        require(fraction > 0.0 && fraction <= 1.0)
        val valid = values.filter { it.isFinite() && it >= 0.0 }
        if (valid.size < ceil(1.0 / fraction).toInt()) return Double.NaN
        return valid.sorted().take(ceil(valid.size * fraction).toInt()).average()
    }
}
