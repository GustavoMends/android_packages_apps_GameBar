/*
 * SPDX-FileCopyrightText: 2026 GameBar contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.gamebar

/** A zero FPS report is valid; an expired or invalidated report is unavailable. */
class FpsReading(private val maxAgeMs: Long) {
    private var value = -1f
    private var updatedAt = Long.MIN_VALUE

    @Synchronized fun report(fps: Float, now: Long) {
        if (fps.isFinite() && fps >= 0f) {
            value = fps
            updatedAt = now
        }
    }

    @Synchronized fun read(now: Long): Float =
        if (value >= 0f && now >= updatedAt && now - updatedAt <= maxAgeMs) value else -1f

    @Synchronized fun invalidate() {
        value = -1f
        updatedAt = Long.MIN_VALUE
    }
}
