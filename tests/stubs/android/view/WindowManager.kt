package android.view
import android.window.TaskFpsCallback
import java.util.concurrent.Executor

class WindowManager {
    val callbacks = mutableSetOf<TaskFpsCallback>()
    fun registerTaskFpsCallback(taskId: Int, executor: Executor, callback: TaskFpsCallback) {
        callbacks.add(callback)
    }
    fun unregisterTaskFpsCallback(callback: TaskFpsCallback) { callbacks.remove(callback) }
}
