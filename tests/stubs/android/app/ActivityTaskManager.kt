package android.app

class RootTaskInfo { @JvmField var taskId: Int = 1 }
class TaskService {
    val info = RootTaskInfo()
    fun getFocusedRootTaskInfo(): RootTaskInfo = info
}
object ActivityTaskManager {
    @JvmField val service = TaskService()
    @JvmStatic fun getService(): TaskService = service
}
class ActivityManager {
    data class RunningAppProcessInfo(val processName: String, val pid: Int, val pkgList: Array<String>?)
    data class MemoryInfo(val totalPss: Int)
    var runningAppProcesses: List<RunningAppProcessInfo>? = null
    var memory = emptyMap<Int, Int>()
    fun getProcessMemoryInfo(pids: IntArray): Array<MemoryInfo> =
        pids.map { MemoryInfo(memory[it] ?: 0) }.toTypedArray()
}
