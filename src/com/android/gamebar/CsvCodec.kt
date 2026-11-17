/*
 * SPDX-FileCopyrightText: 2026 GameBar contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.gamebar

/** One physical CSV record. Fields must not contain line breaks. */
object CsvCodec {
    fun encode(fields: List<String>): String = fields.joinToString(",") { value ->
        require('\n' !in value && '\r' !in value) { "Multiline CSV fields are unsupported" }
        if (',' in value || '"' in value) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }

    fun decode(record: String): List<String> {
        val fields = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var closedQuote = false
        var index = 0
        while (index < record.length) {
            val ch = record[index]
            when {
                quoted && ch == '"' -> {
                    if (index + 1 < record.length && record[index + 1] == '"') {
                        field.append('"')
                        index++
                    } else {
                        quoted = false
                        closedQuote = true
                    }
                }
                quoted -> field.append(ch)
                ch == ',' -> {
                    fields.add(field.toString())
                    field.setLength(0)
                    closedQuote = false
                }
                ch == '"' -> {
                    require(field.isEmpty() && !closedQuote) { "Unexpected CSV quote" }
                    quoted = true
                }
                else -> {
                    require(!closedQuote) { "Unexpected text after quoted field" }
                    field.append(ch)
                }
            }
            index++
        }
        require(!quoted) { "Unterminated CSV field" }
        fields.add(field.toString())
        return fields
    }
}
