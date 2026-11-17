package com.android.gamebar
fun main() {
    testChartTimeline()
    testCsvCodec()
    testLongRecording()
    testRecordingRecovery()
    testCrossFilesystemExport()
    testInitialStorageFailure()
    testFpsMeterLifecycle()
    testFpsReading()
    testLogReaderTimestamps()
    testLogTime()
    testPresetDefaults()
    testPresetValidation()
    testSampleStatistics()
    testSamplingSchedule()
    println("GameBar JVM regression tests passed")
}
