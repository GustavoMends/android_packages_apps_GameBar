package com.android.gamebar

import java.nio.file.Files

fun testLongRecording() {
    val dir = Files.createTempDirectory("gamebar-recording").toFile()
    try {
        val recording = CsvRecording(java.io.File(dir, "session.partial"), listOf("index", "value")) { file, bytes -> file.appendBytes(bytes) }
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

fun testRecordingRecovery() {
    val dir = Files.createTempDirectory("gamebar-recovery").toFile()
    try {
        var fail = false
        val partial = java.io.File(dir, "session.csv.partial")
        val recording = CsvRecording(partial, listOf("value")) { file, bytes ->
            if (fail) throw java.io.IOException("injected storage failure")
            file.appendBytes(bytes)
        }
        recording.append(listOf("60"))
        fail = true
        check(runCatching { recording.append(listOf("37.5")) }.isFailure)
        val output = java.io.File(dir, "session.csv")
        check(runCatching { recording.finish(output) }.isFailure)
        check(partial.exists())
        fail = false
        recording.finish(output)
        check(output.readLines() == listOf("value", "60", "37.5"))
        val interrupted = CsvRecording(java.io.File(dir, "interrupted.csv.partial"), listOf("value"))
        interrupted.append(listOf("60"))
        interrupted.file.appendText("incomplete CSV record")
        CsvRecording.recover(dir)
        check(java.io.File(dir, "interrupted.csv").readLines() == listOf("value", "60"))
    } finally { dir.deleteRecursively() }
}

fun testCrossFilesystemExport() {
    val root = java.io.File("/dev/shm")
    if (!root.isDirectory || !root.canWrite()) return
    val sourceDir = Files.createTempDirectory("gamebar-export").toFile()
    val targetDir = Files.createTempDirectory(root.toPath(), "gamebar-export").toFile()
    try {
        val partial = java.io.File(sourceDir, "session.csv.partial")
        val recording = CsvRecording(partial, listOf("value"))
        recording.append(listOf("60"))
        val target = java.io.File(targetDir, "session.csv")
        recording.finish(target)
        check(target.readLines() == listOf("value", "60"))
        check(!partial.exists())
    } finally {
        sourceDir.deleteRecursively()
        targetDir.deleteRecursively()
    }
}

fun testInitialStorageFailure() {
    val dir = Files.createTempDirectory("gamebar-initial-failure").toFile()
    try {
        var failing = true
        val recording = CsvRecording(java.io.File(dir, "session.csv.partial"), listOf("value")) { file, bytes ->
            if (failing) throw java.io.IOException("injected header write failure")
            file.appendBytes(bytes)
        }
        check(runCatching { recording.append(listOf("60")) }.isFailure)
        failing = false
        val saved = java.io.File(dir, "session.csv")
        recording.finish(saved)
        check(saved.readLines() == listOf("value", "60"))
    } finally { dir.deleteRecursively() }
}
