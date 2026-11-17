package com.android.gamebar

/** Keeps display sampling responsive without duplicating the fixed recording cadence. */
class SamplingSchedule {
    private var lastCollected: Long? = null
    private var lastExported: Long? = null

    @Synchronized fun restart() {
        lastCollected = null
        lastExported = null
    }

    @Synchronized fun shouldCollect(now: Long, displayInterval: Long, capturing: Boolean): Boolean {
        val interval = if (capturing) minOf(displayInterval, 1000L) else displayInterval
        val previous = lastCollected
        if (previous != null && now >= previous && now - previous < interval) return false
        lastCollected = now
        return true
    }

    @Synchronized fun shouldExport(now: Long): Boolean {
        val previous = lastExported
        if (previous != null && now >= previous && now - previous < 1000L) return false
        lastExported = now
        return true
    }
}
