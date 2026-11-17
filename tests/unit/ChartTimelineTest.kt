package com.android.gamebar
fun testChartTimeline() {
    val values = ChartTimeline.values(listOf(0L to 60.0, 500L to 50.0, 2000L to 60.0), 2000L)
    check(ChartTimeline.label(1, 4, 2000) == "0.5s")
    check(ChartTimeline.label(4, 4, 2000) == "2s")
    check(ChartTimeline.fraction(values, 1) == 0.25f)
    check(ChartTimeline.duration(values) == 2000L)
    val merged = ChartTimeline.merge(listOf(0, 1), mapOf(
        0 to listOf(0L to 100.0, 2000L to 300.0),
        1 to listOf(500L to 200.0, 2000L to 500.0)))
    check(merged == listOf(100f, 200f, 400f))
    check(ChartTimeline.fraction(merged, 1) == 0.25f)
}
