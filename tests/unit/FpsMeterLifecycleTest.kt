package com.android.gamebar
import android.app.ActivityTaskManager
import android.content.Context
import android.os.Handler
import androidx.preference.PreferenceManager

fun testFpsMeterLifecycle() {
    val context = Context()
    val meter = GameBarFpsMeter.getInstance(context)
    val window = context.windowManager
    meter.acquire("overlay")
    meter.acquire("recording")
    check(window.callbacks.size == 1)
    val obsolete = window.callbacks.single()
    obsolete.onFpsReported(0f)
    check(meter.getFps() == 0f)
    meter.release("overlay")
    check(window.callbacks.size == 1)
    PreferenceManager.preferences.setString("game_bar_fps_method", "legacy")
    check(window.callbacks.isEmpty())
    check(Handler.pendingCount() == 0)
    check(meter.getFps() < 0f)
    PreferenceManager.preferences.setString("game_bar_fps_method", "new")
    check(window.callbacks.size == 1)
    obsolete.onFpsReported(999f)
    check(meter.getFps() < 0f)
    ActivityTaskManager.service.info.taskId = 2
    Handler.advance(1000)
    check(window.callbacks.isEmpty())
    check(Handler.pendingCount() == 1)
    meter.release("recording")
    Handler.advance(1000)
    check(window.callbacks.isEmpty())
    check(Handler.pendingCount() == 0)
    obsolete.onFpsReported(60f)
    check(meter.getFps() < 0f)
}
