package com.android.gamebar

import kotlin.math.abs

object TemperatureUnits {
    fun divisor(path: String, raw: Int): Int {
        // Thermal class ABI is millidegrees, regardless of the current temperature.
        if (path.matches(Regex("/sys/(class/thermal|devices/virtual/thermal)/thermal_zone[0-9]+/temp")))
            return 1000
        if (path == "/sys/class/power_supply/battery/temp") return 10
        // Unknown vendor formats remain a heuristic; resource overrides take precedence.
        val magnitude = abs(raw.toLong())
        return when {
            magnitude <= 150 -> 1
            magnitude <= 1500 -> 10
            magnitude <= 15000 -> 100
            else -> 1000
        }
    }
}
