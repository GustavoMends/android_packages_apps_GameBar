package com.android.gamebar
fun testFpsReading() {
    val reading = FpsReading(2000)
    check(reading.read(0) < 0)
    reading.report(60f, 10)
    check(reading.read(100) == 60f)
    reading.report(0f, 101)
    check(reading.read(102) == 0f)
    check(reading.read(2102) < 0)
    reading.report(Float.NaN, 2103)
    check(reading.read(2103) < 0)
    reading.report(120f, 3000)
    reading.invalidate()
    check(reading.read(3001) < 0)
}
