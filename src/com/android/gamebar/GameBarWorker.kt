package com.android.gamebar

import java.util.concurrent.ScheduledThreadPoolExecutor

/** Serializes collection, journal writes and finalization away from the UI thread. */
object GameBarWorker {
    val executor = ScheduledThreadPoolExecutor(1) { task ->
        Thread(task, "GameBar-metrics").apply { isDaemon = true }
    }.apply { removeOnCancelPolicy = true }
}
