package android.os

object Build {
    object VERSION { const val SDK_INT = 35 }
    object VERSION_CODES { const val TIRAMISU = 33 }
}
object SystemClock {
    var now = 0L
    @JvmStatic fun elapsedRealtime(): Long = now
}
class Looper { companion object { @JvmStatic fun getMainLooper() = Looper() } }
class Handler(looper: Looper) {
    private data class Pending(val task: Runnable, val at: Long)
    fun postDelayed(task: Runnable, delay: Long): Boolean {
        synchronized(queue) { queue.add(Pending(task, SystemClock.now + delay)) }
        return true
    }
    fun removeCallbacks(task: Runnable) { synchronized(queue) { queue.removeAll { it.task === task } } }
    companion object {
        private val queue = mutableListOf<Pending>()
        fun pendingCount(): Int = synchronized(queue) { queue.size }
        fun advance(delay: Long) {
            val target = SystemClock.now + delay
            var steps = 0
            while (true) {
                val pending = synchronized(queue) {
                    queue.minByOrNull { it.at }?.takeIf { it.at <= target }?.also { queue.remove(it) }
                } ?: break
                check(++steps < 1000) { "Unbounded scheduler loop" }
                SystemClock.now = maxOf(SystemClock.now, pending.at)
                pending.task.run()
            }
            SystemClock.now = target
        }
    }
}
