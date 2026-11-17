package com.android.gamebar
fun testTemperatureUnits() {
    check(TemperatureUnits.divisor("vendor", 550) == 10)
    check(TemperatureUnits.divisor("vendor", 5500) == 100)
    check(TemperatureUnits.divisor("vendor", 65000) == 1000)
    check(TemperatureUnits.divisor("vendor", -550) == 10)
    check(TemperatureUnits.divisor("/sys/class/thermal/thermal_zone1/temp", 5500) == 1000)
    check(TemperatureUnits.divisor("/sys/class/power_supply/battery/temp", 550) == 10)
}
