package com.android.gamebar
fun testSamplingSchedule() {
    val schedule = SamplingSchedule()
    check(schedule.shouldCollect(0, 500, true))
    check(schedule.shouldExport(0))
    check(schedule.shouldCollect(500, 500, true))
    check(!schedule.shouldExport(500))
    check(schedule.shouldCollect(1000, 500, true))
    check(schedule.shouldExport(1000))
    schedule.restart()
    check(schedule.shouldCollect(1500, 5000, true))
    check(!schedule.shouldCollect(2000, 5000, true))
    check(schedule.shouldCollect(2500, 5000, true))
    schedule.restart()
    check(schedule.shouldCollect(3000, 5000, false))
    check(!schedule.shouldCollect(4000, 5000, false))
    check(schedule.shouldCollect(8000, 5000, false))
}
