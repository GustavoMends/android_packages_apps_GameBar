/*
 * SPDX-FileCopyrightText: 2026 GameBar contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.gamebar

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.UUID

/** A recoverable, bounded-memory journal; a failed row is retained for retry. */
class CsvRecording(
    val file: File,
    header: List<String>,
    private val writeRecord: (File, ByteArray) -> Unit = ::appendDurably
) {
    @Volatile var rowCount: Int = 0
        private set
    private var pending: ByteArray? = null
    private var finalized = false
    private var initialized = false
    private val headerBytes = (CsvCodec.encode(header) + "\n").toByteArray(Charsets.UTF_8)

    private fun ensureHeader() {
        if (initialized) return
        file.parentFile?.mkdirs()
        require(!file.exists() || file.length() == 0L) { "Recording already exists" }
        writeRecord(file, headerBytes)
        initialized = true
    }

    @Synchronized
    fun append(fields: List<String>) {
        check(!finalized) { "Recording is finalized" }
        check(pending == null) { "Recording has an unsaved row; retry saving first" }
        pending = (CsvCodec.encode(fields) + "\n").toByteArray(Charsets.UTF_8)
        ensureHeader()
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
        ensureHeader()
        flushPending()
        if (destination.exists()) throw IOException("Recording destination already exists")
        if (!file.renameTo(destination)) {
            // Public exports may be on another filesystem: publish only a synced copy.
            val staged = File(destination.parentFile, destination.name + ".copy-" + UUID.randomUUID())
            try {
                FileOutputStream(staged).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    out.flush()
                    out.fd.sync()
                }
                Files.move(staged.toPath(), destination.toPath())
                file.delete()
            } finally {
                staged.delete()
            }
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
                if (!recovered.exists()) {
                    val repaired = runCatching {
                        RandomAccessFile(partial, "rw").use { input ->
                            var end = input.length()
                            while (end > 0L) {
                                input.seek(end - 1L)
                                if (input.readByte().toInt() == 10) break
                                end--
                            }
                            if (end < input.length()) {
                                input.setLength(end)
                                input.fd.sync()
                            }
                        }
                    }.isSuccess
                    if (repaired) partial.renameTo(recovered)
                }
            }
        }
    }
}
