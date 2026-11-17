/*
 * SPDX-FileCopyrightText: 2026 GameBar contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.gamebar

import java.io.File
import java.io.IOException

/** Streams records to disk instead of retaining or truncating a session in RAM. */
class CsvRecording(val file: File, header: List<String>) {
    var rowCount: Int = 0
        private set

    init {
        file.parentFile?.mkdirs()
        file.writeText(CsvCodec.encode(header) + "\n", Charsets.UTF_8)
    }

    @Synchronized
    fun append(fields: List<String>) {
        file.appendText(CsvCodec.encode(fields) + "\n", Charsets.UTF_8)
        rowCount++
    }

    @Synchronized
    fun finish(destination: File) {
        if (destination.exists() || !file.renameTo(destination)) {
            throw IOException("Cannot finalize recording at ${destination.absolutePath}")
        }
    }
}
