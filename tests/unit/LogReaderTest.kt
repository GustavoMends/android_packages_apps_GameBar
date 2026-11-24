package com.android.gamebar

import java.nio.file.Files
import java.util.Locale

fun testLogReaderTimestamps() {
    val directory = Files.createTempDirectory("gamebar-reader").toFile()
    val previous = Locale.getDefault()
    try {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"))
        val file = java.io.File(directory, "com.game_GameBar_log_1080x2400_20261117_120000.csv")
        val header = listOf("DateTime", "PackageName", "FPS", "Frame_Time", "Battery_Temp",
            "CPU_Usage", "CPU_Clock", "CPU_Temp", "RAM_Usage", "RAM_Speed", "RAM_Temp",
            "GPU_Usage", "GPU_Clock", "GPU_Temp", "Battery_Level", "Power_W", "App_RAM_Usage")
        fun row(time: String, fps: String, usage: String) = CsvCodec.encode(listOf(
            time, "com.game", fps, "16.67", "37.5", usage, "cpu0: 1800 MHz",
            "60.0", "2048", "3.200 GHz", "40.0°C", "30", "500", "50.0", "90", "4.5", "512"))
        file.writeText(listOf(CsvCodec.encode(header),
            row("2026-11-17 12:00:00.000", "60", "20"),
            row("2026-11-17 12:00:00.500", "N/A", "30"),
            row("2026-11-17 12:00:02.000", "0", "40")).joinToString("\n") + "\n")
        val analytics = PerAppLogReader().analyzeLogFile(file.absolutePath)!!
        check(analytics.fpsStats.avgFps == 30.0)
        check(analytics.cpuUsageTimeData.map { it.first } == listOf(0L, 500L, 2000L))
        check(analytics.powerTimeData.map { it.first } == listOf(0L, 500L, 2000L))
        check(analytics.ramSpeedTimeData.first().second == 3200.0)
    } finally {
        Locale.setDefault(previous)
        directory.deleteRecursively()
    }
}

fun testLogReaderSampleLows() {
    val directory = Files.createTempDirectory("gamebar-reader-lows").toFile()
    val previous = Locale.getDefault()
    try {
        for (locale in listOf(Locale.US, Locale.forLanguageTag("pt-BR"))) {
            Locale.setDefault(locale)
            for (count in listOf(99, 100, 999, 1000, 10001)) {
                val file = java.io.File(directory, "com.game_GameBar_log_1080x2400_session.csv")
                val invalid = listOf("N/A", "", "-", "-1", "NaN", "Infinity", "-Infinity",
                    "1e309", "invalid60")
                val start = LogTime.parse("2026-11-24 12:00:00.000")!!
                fun row(index: Int, fps: String, time: String = LogTime.format(start + index * 1500L)) =
                    CsvCodec.encode(listOf(time, "com.game", fps))
                // Includes zero, quoted decimal commas and scientific notation. All
                // are complete numeric fields, regardless of the device locale.
                val accepted = List(count) { index ->
                    row(index, when (index) { 0 -> "0"; 1 -> "59,5"; else -> "6e1" })
                }
                val rejected = invalid.mapIndexed { index, fps -> row(count + index, fps) } +
                    listOf(row(count + invalid.size, "60", "invalid timestamp"),
                        "\"unterminated", "too,few")
                file.writeText((listOf("DateTime,PackageName,FPS") + accepted + rejected)
                    .joinToString("\n", postfix = "\n"))
                val result = PerAppLogReader().analyzeLogFile(file.absolutePath)!!
                check(result.fpsTimeData.size == count)
                check(result.fpsTimeData.first().second == 0.0)
                check(result.fpsTimeData[1].second == 59.5)
                check(result.fpsTimeData[2].second == 60.0)
                check(result.fpsTimeData.last().first == (count - 1) * 1500L)
                val values = result.fpsTimeData.map { it.second }
                check(result.fpsStats.avgFps == values.average())
                val low1 = SampleStatistics.low(values, 0.01)
                val low01 = SampleStatistics.low(values, 0.001)
                check(result.fpsStats.fps1PercentLow.let { it == low1 || it.isNaN() && low1.isNaN() })
                check(result.fpsStats.fps0_1PercentLow.let { it == low01 || it.isNaN() && low01.isNaN() })
                check(result.fpsStats.fps1PercentLow.isNaN() == (count < 100))
                check(result.fpsStats.fps0_1PercentLow.isNaN() == (count < 1000))
            }
        }
    } finally {
        Locale.setDefault(previous)
        directory.deleteRecursively()
    }
}
