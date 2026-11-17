package com.android.gamebar
import android.app.ActivityManager
import android.content.Context
fun testApplicationPss() {
    val context = Context()
    context.activityManager.runningAppProcesses = listOf(
        ActivityManager.RunningAppProcessInfo("com.game", 1, arrayOf("com.game")),
        ActivityManager.RunningAppProcessInfo("com.game:service", 2, arrayOf("com.game")),
        ActivityManager.RunningAppProcessInfo("renderer", 3, arrayOf("com.game")),
        ActivityManager.RunningAppProcessInfo("com.other", 4, arrayOf("com.other")),
        ActivityManager.RunningAppProcessInfo("shared", 2, arrayOf("com.game", "com.other")))
    context.activityManager.memory = mapOf(1 to 1024, 2 to 2048, 3 to 4096, 4 to 16384)
    check(GameBarMemInfo.getAppRamUsage(context, "com.game") == "7")
}
