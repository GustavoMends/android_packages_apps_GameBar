package com.android.gamebar
fun testSampleStatistics() {
    check(SampleStatistics.low(listOf(10.0, 20.0) + List(98) { 60.0 }, 0.01) == 10.0)
    check(SampleStatistics.low(List(100) { 60.0 }, 0.001).isNaN())
    check(SampleStatistics.low(List(1000) { it.toDouble() }, 0.001) == 0.0)
    check(SampleStatistics.low(List(100) { 0.0 }, 0.01) == 0.0)
}
