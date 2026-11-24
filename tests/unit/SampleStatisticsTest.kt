package com.android.gamebar

fun testSampleStatistics() {
    val invalid = listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
    for ((fraction, minimum) in listOf(0.01 to 100, 0.001 to 1000)) {
        check(SampleStatistics.minimumSamples(fraction) == minimum)
        check(SampleStatistics.low(List(minimum - 1) { 60.0 }, fraction).isNaN())
        check(SampleStatistics.low(List(minimum - 1) { 60.0 } + invalid, fraction).isNaN())
        check(SampleStatistics.low(List(minimum) { 60.0 }, fraction) == 60.0)
        check(SampleStatistics.low(List(minimum) { 0.0 } + invalid, fraction) == 0.0)
        check(SampleStatistics.low(listOf(0.0) + List(minimum - 1) { 60.0 }, fraction) == 0.0)
        check(SampleStatistics.low(invalid, fraction).isNaN())
    }
    check(SampleStatistics.low(listOf(10.0, 20.0) + List(98) { 60.0 }, 0.01) == 10.0)
    check(SampleStatistics.low(List(200) { it.toDouble() }, 0.01) == 0.5)
    check(SampleStatistics.low(List(2000) { it.toDouble() }, 0.001) == 0.5)
}
