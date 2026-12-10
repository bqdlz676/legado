package io.legado.app.core.host.chronoband

import kotlin.math.ceil
import kotlin.math.max

/**
 * 时间轴分段状态机迁移器（纯 JVM，可单测）。
 *
 * 分段要点（对应派单主题：时间轴分段）：
 * - 起止倒置或屏宽小于 [MIN_WIDTH_PX] 记 INVALID，落 Failed；
 * - 步长在固定刻度序列中选取，使刻度总数不超过屏宽允许的密度；
 * - 横向坐标按年线性映射，夹紧在 0..widthPx；起止年必然各有一条刻度；
 * - 标签过密时按 2 倍间隔抽稀，被抽刻度保留占位但 kept = false；
 * - 四态：Ready / Degraded（发生抽稀）/ Empty / Failed（几何非法或源缺失）。
 */
class ChronobandHost {

    /** 当前分段快照（不可变，外部只读）。 */
    var state: BandState = BandState(emptyList(), 0, 0, 1, 0, 0)
        private set

    /** 宿主显式状态。 */
    var stage: BandStage = BandStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BandMark = BandMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChronobandStats = ChronobandStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ChronobandEvent): BandState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is ChronobandEvent.Build -> onBuild(event.range)
            is ChronobandEvent.DataMissing -> onDataMissing(event.reason)
            ChronobandEvent.Reset -> onReset()
        }
        return state
    }

    private fun onBuild(range: BandRange) {
        if (range.endYear < range.startYear || range.widthPx < MIN_WIDTH_PX) {
            stage = BandStage.Failed
            reason = reasonFor(range)
            lastMark = BandMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            state = BandState(emptyList(), range.startYear, range.endYear, 1, 0, 0)
            return
        }
        val span = range.endYear - range.startYear
        val step = chooseStep(span, range.widthPx)
        val years = collectYears(range.startYear, range.endYear, step)
        val ticks = mutableListOf<BandTick>()
        var clamped = 0
        for (year in years) {
            val rawX = if (span == 0) {
                range.widthPx / 2
            } else {
                (year - range.startYear) * range.widthPx / span
            }
            val x = rawX.coerceIn(0, range.widthPx)
            if (x != rawX) {
                clamped += 1
            }
            ticks.add(
                BandTick(
                    year = year,
                    xPx = x,
                    label = yearLabel(year),
                    kept = true,
                ),
            )
        }
        val maxLabels = max(1, range.widthPx / MIN_LABEL_GAP_PX)
        val kept = thin(ticks, maxLabels)
        val keptCount = kept.count { it.kept }
        val thinnedCount = kept.size - keptCount
        state = BandState(
            ticks = kept,
            startYear = range.startYear,
            endYear = range.endYear,
            step = step,
            keptCount = keptCount,
            thinnedCount = thinnedCount,
        )
        stats = stats.copy(
            thinnedCount = stats.thinnedCount + thinnedCount,
            clampedCount = stats.clampedCount + clamped,
        )
        reason = null
        if (thinnedCount > 0) {
            stage = BandStage.Degraded
            lastMark = BandMark.DEGRADED
        } else {
            stage = BandStage.Ready
            lastMark = BandMark.PLAIN
        }
    }

    private fun onDataMissing(reason: String) {
        state = BandState(emptyList(), 0, 0, 1, 0, 0)
        stage = BandStage.Failed
        this.reason = reason
        lastMark = BandMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = BandState(emptyList(), 0, 0, 1, 0, 0)
        stage = BandStage.Empty
        reason = null
        lastMark = BandMark.PLAIN
    }

    private fun chooseStep(span: Int, widthPx: Int): Int {
        val maxTicks = max(1, widthPx / MIN_LABEL_PX)
        return STEPS.firstOrNull { span / it + 1 <= maxTicks } ?: STEPS.last()
    }

    private fun collectYears(start: Int, end: Int, step: Int): List<Int> {
        val years = mutableListOf(start)
        var cursor = start + step
        while (cursor <= end) {
            years.add(cursor)
            cursor += step
        }
        if (years.last() != end) {
            years.add(end)
        }
        return years
    }

    private fun thin(ticks: List<BandTick>, maxLabels: Int): List<BandTick> {
        if (ticks.size <= maxLabels) {
            return ticks
        }
        var gap = 2
        while (ceil(ticks.size.toDouble() / gap).toInt() > maxLabels && gap < ticks.size) {
            gap *= 2
        }
        return ticks.mapIndexed { index, tick ->
            tick.copy(kept = index % gap == 0)
        }
    }

    private fun reasonFor(range: BandRange): String =
        if (range.endYear < range.startYear) {
            REASON_INVERTED
        } else {
            REASON_TOO_NARROW
        }

    private fun yearLabel(year: Int): String =
        if (year < 0) {
            "公元前${-year}"
        } else {
            "$year"
        }

    companion object {
        /** 屏宽下限（像素）；低于此值刻度无法排布。 */
        const val MIN_WIDTH_PX: Int = 32

        /** 相邻刻度最小像素间距（决定步长选取）。 */
        const val MIN_LABEL_PX: Int = 64

        /** 相邻保留标签最小像素间距（决定抽稀密度）。 */
        const val MIN_LABEL_GAP_PX: Int = 96

        /** 起止倒置原因码。 */
        const val REASON_INVERTED: String = "INVERTED_RANGE"

        /** 屏宽过小原因码。 */
        const val REASON_TOO_NARROW: String = "TOO_NARROW"

        /** 候选步长序列（年）：1 / 2 / 5 十进制进位。 */
        private val STEPS: List<Int> = listOf(1, 2, 5, 10, 20, 25, 50, 100, 200, 250, 500, 1000, 2000, 5000)
    }
}
