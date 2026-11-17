package com.android.gamebar

fun testCsvCodec() {
    val values = listOf("16,67", "quoted \"value\"", "", "60", "cpu0: 1800 MHz; cpu1: 1800 MHz")
    check(CsvCodec.decode(CsvCodec.encode(values)) == values)
    check(CsvCodec.decode("a,b,") == listOf("a", "b", ""))
    check(runCatching { CsvCodec.decode("\"unterminated") }.isFailure)
    check(runCatching { CsvCodec.encode(listOf("a\nb")) }.isFailure)
}
