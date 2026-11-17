package com.android.gamebar
fun testLogTime() {
    val start = LogTime.parse("2026-11-17 12:00:00.000")!!
    check(LogTime.parse("2026-11-17 12:00:00.500")!! - start == 500L)
    check(LogTime.parse("2026-11-17 12:00:00") == start)
    check(LogTime.parse("2026-11-99 12:00:00") == null)
    check(LogTime.parse(LogTime.format(start + 123)) == start + 123)
}
