package com.roaddyno.app.measurement

import com.roaddyno.app.domain.model.SpeedSample
import java.util.ArrayDeque

data class SamplingStatistics(
    val sampleCount: Long = 0,
    val currentRateHz: Double? = null,
    val averageRateHz: Double? = null,
    val medianDeltaMs: Double? = null,
    val gapCount: Int = 0,
)

/** Tracks the cadence of incoming samples: rate over a sliding 2 s window, gaps vs. the median interval. */
class SamplingStatisticsCalculator {

    private val window = ArrayDeque<Long>()
    private val deltas = mutableListOf<Double>()
    private var firstNs: Long? = null
    private var lastNs: Long? = null
    private var validCount = 0L
    private var totalCount = 0L

    fun accept(sample: SpeedSample): SamplingStatistics {
        totalCount++
        val ts = sample.timestampNs
        val previous = lastNs
        if (ts > 0 && (previous == null || ts > previous)) {
            if (firstNs == null) firstNs = ts
            if (previous != null) deltas += (ts - previous) / 1_000_000.0
            lastNs = ts
            validCount++
            window.addLast(ts)
            while (window.size > 1 && ts - window.first() > 2_000_000_000L) window.removeFirst()
        }
        return snapshot()
    }

    fun snapshot(): SamplingStatistics {
        val first = firstNs
        val last = lastNs
        val elapsedNs = if (first != null && last != null) last - first else 0L
        val windowSpanNs = if (window.size > 1) window.last() - window.first() else 0L
        val median = median(deltas.takeLast(200))
        return SamplingStatistics(
            sampleCount = totalCount,
            currentRateHz = if (windowSpanNs > 0) (window.size - 1) * 1e9 / windowSpanNs else null,
            averageRateHz = if (validCount > 1 && elapsedNs > 0) (validCount - 1) * 1e9 / elapsedNs else null,
            medianDeltaMs = median,
            gapCount = median?.let { m -> if (m > 0) deltas.count { it > 1.5 * m } else 0 } ?: 0,
        )
    }

    private fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2.0 else sorted[mid]
    }
}
