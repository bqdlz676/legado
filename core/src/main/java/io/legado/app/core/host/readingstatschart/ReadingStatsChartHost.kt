package io.legado.app.core.host.readingstatschart

import io.legado.app.core.host.readingstatschart.ChartEvent
import io.legado.app.core.host.readingstatschart.ChartMark
import io.legado.app.core.host.readingstatschart.ChartStage
import io.legado.app.core.host.readingstatschart.ChartState
import io.legado.app.core.host.readingstatschart.DayReading
import io.legado.app.core.host.readingstatschart.RangeKind
import io.legado.app.core.host.readingstatschart.ReadingStatsChartStats

/**
 * 阅读时长统计图迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 桶数按档位：WEEK 7 / MONTH 30 / YEAR 12；聚合后点数恒等于桶数，缺桶补 0（判据①）；
 * - minutes 为负按 0 计并记 invalid；dayIndex 为负同样记 invalid 不入账（判据②）；
 * - maxMinutes 取聚合后最大值，全 0 兜底置 1 记 guard，防绘图除零（判据③）；
 * - 同 dayIndex 重复点先求和再入桶，记 merged（判据④）；
 * - 空数据进 Empty 态，仍输出全 0 桶，图面不留空白（判据⑤）；
 * - Ready / Degraded(有 invalid 或 padded) / Empty / Failed 四态（判据⑥）。
 *
 * 边界兜底：DataMissing 不清空既有桶序列，Failed 落定后常规事件不覆盖；档位切换只重归桶，
 * 不改日序账目；本迁移器不读系统时钟，时间序号全部来自事件入参。
 */
class ReadingStatsChartHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: ChartState = ChartState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ChartStage = ChartStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ChartMark = ChartMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingStatsChartStats = ReadingStatsChartStats.Empty
        private set

    private var range: RangeKind = RangeKind.WEEK
    private var byDay: MutableMap<Int, Int> = mutableMapOf()
    private var invalidSeen: Boolean = false
    private var paddedSeen: Boolean = false
    private var guardSeen: Boolean = false
    private var mergedSeen: Boolean = false
    private var failed: Boolean = false
    private var sourceEmpty: Boolean = true

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ChartEvent): ChartState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = ChartMark.PLAIN
        if (failed && event !is ChartEvent.Reset) {
            lastMark = ChartMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }
        return when (event) {
            is ChartEvent.DataReady -> onDataReady(event.points)
            is ChartEvent.DataMissing -> onDataMissing(event.reason)
            is ChartEvent.SetRange -> onSetRange(event.range)
            ChartEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(points: List<DayReading>): ChartState {
        if (points.isEmpty()) {
            sourceEmpty = true
            byDay.clear()
            invalidSeen = false
            paddedSeen = false
            guardSeen = false
            mergedSeen = false
            return rebuild()
        }
        sourceEmpty = false
        val merged = mutableMapOf<Int, Int>()
        var invalid = 0
        var mergedPairs = 0
        for (point in points) {
            if (point.dayIndex < 0) {
                invalid += 1
                continue
            }
            val value = if (point.minutes < 0) {
                invalid += 1
                0
            } else {
                point.minutes
            }
            val previous = merged[point.dayIndex]
            if (previous != null) {
                mergedPairs += 1
            }
            merged[point.dayIndex] = (previous ?: 0) + value
        }
        byDay = merged
        invalidSeen = invalid > 0
        mergedSeen = mergedPairs > 0
        if (invalid > 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
        }
        if (mergedPairs > 0) {
            stats = stats.copy(mergedCount = stats.mergedCount + mergedPairs)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        return rebuild()
    }

    private fun onDataMissing(reason: String): ChartState {
        failed = true
        this.reason = reason
        lastMark = ChartMark.FAILED
        // 落 Failed 的 INVALID 收口本身不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        stage = ChartStage.Failed
        return state
    }

    private fun onSetRange(newRange: RangeKind): ChartState {
        range = newRange
        return rebuild()
    }

    private fun onReset(): ChartState {
        range = RangeKind.WEEK
        byDay.clear()
        invalidSeen = false
        paddedSeen = false
        guardSeen = false
        mergedSeen = false
        failed = false
        sourceEmpty = true
        reason = null
        return rebuild()
    }

    /** 按当前档位把日序账目归桶，补全 0 桶并重算最大值与状态。 */
    private fun rebuild(): ChartState {
        val buckets = bucketCountOf(range)
        val agg = IntArray(buckets)
        val sourceBuckets = mutableSetOf<Int>()
        for ((dayIndex, minutes) in byDay) {
            val bucket = bucketOf(dayIndex, range)
            agg[bucket] += minutes
            sourceBuckets.add(bucket)
        }
        var padded = 0
        for (index in 0 until buckets) {
            if (index !in sourceBuckets) {
                padded += 1
            }
        }
        paddedSeen = padded > 0
        if (padded > 0) {
            stats = stats.copy(paddedCount = stats.paddedCount + padded)
        }
        var max = 0
        for (value in agg) {
            if (value > max) {
                max = value
            }
        }
        guardSeen = max == 0
        if (guardSeen) {
            max = 1
            stats = stats.copy(guardCount = stats.guardCount + 1)
        }
        val points = agg.mapIndexed { index, value -> DayReading(index, value) }
        state = ChartState(range = range, points = points, maxMinutes = max, bucketCount = buckets)
        stage = deriveStage()
        return state
    }

    private fun deriveStage(): ChartStage = when {
        failed -> ChartStage.Failed
        sourceEmpty -> ChartStage.Empty
        invalidSeen || paddedSeen -> ChartStage.Degraded
        else -> ChartStage.Ready
    }

    private fun bucketCountOf(kind: RangeKind): Int = when (kind) {
        RangeKind.WEEK -> 7
        RangeKind.MONTH -> 30
        RangeKind.YEAR -> 12
    }

    /** 周 / 月按序号取模归桶；年按约 30 天并一桶，共 12 桶，越界序号收进末桶。 */
    private fun bucketOf(dayIndex: Int, kind: RangeKind): Int = when (kind) {
        RangeKind.WEEK -> ((dayIndex % 7) + 7) % 7
        RangeKind.MONTH -> ((dayIndex % 30) + 30) % 30
        RangeKind.YEAR -> (dayIndex / 30).coerceIn(0, 11)
    }
}
