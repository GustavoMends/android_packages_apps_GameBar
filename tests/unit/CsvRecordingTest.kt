package com.android.gamebar

import java.nio.file.Files

fun testLongRecording() {
    val dir = Files.createTempDirectory("gamebar-recording").toFile()
    try {
        val recording = CsvRecording(java.io.File(dir, "session.partial"), listOf("index", "value"))
        repeat(12000) { recording.append(listOf(it.toString(), "16.67")) }
        val saved = java.io.File(dir, "session.csv")
        recording.finish(saved)
        val lines = saved.readLines()
        check(lines.size == 12001)
        check(CsvCodec.decode(lines[1]).first() == "0")
        check(CsvCodec.decode(lines.last()).first() == "11999")
    } finally {
        dir.deleteRecursively()
    }
}
