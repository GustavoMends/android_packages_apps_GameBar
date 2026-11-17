/*
 * SPDX-FileCopyrightText: 2026 GameBar contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.gamebar

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile

/** A recoverable, bounded-memory journal; a failed row is retained for retry. */
class CsvRecording(
    val file: File,
    header: List<String>,
    private val writeRecord: (File, ByteArray) -> Unit = ::appendDurably
) {
    var rowCount: Int = 0
        private set
    private var pending: ByteArray? = null
    private var finalized = false

    init {
        file.parentFile?.mkdirs()
        require(!file.exists()) { "Recording already exists" }
        writeRecord(file, (CsvCodec.encode(header) + "\n").toByteArray(Charsets.UTF_8))
    }

    @Synchronized
    fun append(fields: List<String>) {
        check(!finalized) { "Recording is finalized" }
        check(pending == null) { "Recording has an unsaved row; retry saving first" }
        pending = (CsvCodec.encode(fields) + "\n").toByteArray(Charsets.UTF_8)
        flushPending()
    }

    private fun flushPending() {
        val bytes = pending ?: return
        writeRecord(file, bytes)
        pending = null
        rowCount++
    }

    @Synchronized
    fun finish(destination: File) {
        check(!finalized) { "Recording is finalized" }
        flushPending()
        if (destination.exists() || !file.renameTo(destination)) {
            throw IOException("Cannot finalize recording at ${destination.absolutePath}")
        }
        finalized = true
    }

    companion object {
        private fun appendDurably(file: File, bytes: ByteArray) {
            val previousLength = file.length()
            try {
                FileOutputStream(file, true).use { out ->
                    out.write(bytes)
                    out.flush()
                    out.fd.sync()
                }
            } catch (failure: IOException) {
                // Do not retain a torn CSV record if a write fails midway.
                runCatching { RandomAccessFile(file, "rw").use { it.setLength(previousLength) } }
                throw failure
            }
        }

        fun recover(directory: File) {
            directory.listFiles { f -> f.name.endsWith(".csv.partial") }?.forEach { partial ->
                val recovered = File(directory, partial.name.removeSuffix(".partial"))
                if (!recovered.exists()) partial.renameTo(recovered)
            }
        }
    }
}
