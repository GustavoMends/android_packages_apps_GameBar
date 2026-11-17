package com.android.gamebar

/** Carries timestamps through existing List-based chart APIs without inventing a cadence. */
object ChartTimeline {
    private class TimedValues(
        val points: List<Pair<Long, Double>>,
        val durationMs: Long
    ) : AbstractList<Float>() {
        override val size: Int get() = points.size
        override fun get(index: Int): Float = points[index].second.toFloat()
    }

    fun values(points: List<Pair<Long, Double>>, durationMs: Long): List<Float> =
        TimedValues(points, durationMs.coerceAtLeast(points.maxOfOrNull { it.first } ?: 0L))

    fun duration(values: List<*>): Long = (values as? TimedValues)?.durationMs ?: 0L

    fun fraction(values: List<*>, index: Int): Float {
        val timed = values as? TimedValues
            ?: return index.toFloat() / (values.size - 1).coerceAtLeast(1)
        if (timed.durationMs <= 0) return 0f
        return (timed.points[index].first.toDouble() / timed.durationMs).toFloat().coerceIn(0f, 1f)
    }

    fun merge(
        cores: List<Int>, data: Map<Int, List<Pair<Long, Double>>>, durationMs: Long = 0L
    ): List<Float> {
        val points = cores.flatMap { data[it].orEmpty() }
            .filter { it.second.isFinite() && it.second > 0.0 }
            .groupBy { it.first }.toSortedMap()
            .map { (time, samples) -> time to samples.map { it.second }.average() }
        return values(points, durationMs)
    }
    fun label(index: Int, steps: Int, durationMs: Long): String {
        require(steps > 0)
        val millis = (durationMs.coerceAtLeast(0L) * index / steps)
        val seconds = millis / 1000L
        val fraction = (millis % 1000L).toString().padStart(3, '0').trimEnd('0')
        val secondText = (seconds % 60L).toString() +
            (if (fraction.isEmpty()) "" else ".$fraction") + "s"
        return if (seconds >= 60L) "${seconds / 60L}m$secondText" else secondText
    }

}
