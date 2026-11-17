package com.android.gamebar

import java.text.SimpleDateFormat
import java.text.ParsePosition
import java.util.Date
import java.util.Locale

object LogTime {
    fun format(timeMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(timeMs))

    fun parse(value: String): Long? {
        for (pattern in listOf("yyyy-MM-dd HH:mm:ss.SSS", "yyyy-MM-dd HH:mm:ss")) {
            val position = ParsePosition(0)
            val format = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            val date = format.parse(value, position)
            if (date != null && position.index == value.length) return date.time
        }
        return null
    }
}
