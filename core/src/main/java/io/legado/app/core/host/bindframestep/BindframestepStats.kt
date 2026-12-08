package io.legado.app.core.host.bindframestep

/**
 * 分阶批量统计：五阶各计一件数，另记有效/未定数量与径的极值、均值。
 * 空批量时计数与极值回落零，均值回落零值，保证对象确定。
 */
data class BindframestepStats(
    val total: Int,
    val settled: Int,
    val unsettled: Int,
    val pickCount: Int,
    val pressCount: Int,
    val cutCount: Int,
    val edgeCount: Int,
    val handleCount: Int,
    val minDiameter: Double,
    val maxDiameter: Double,
    val averageDiameter: Double
)

/**
 * 分阶统计归集器：按工序号累加件数；只统计已落阶条目的径均值与极值。
 * 均值分母先判零，避免空批除零。
 */
class BindframestepStatsCollector {

    fun tally(items: List<BindframestepModel>): BindframestepStats {
        val total = items.size
        var settled = 0
        var unsettled = 0
        var pick = 0
        var press = 0
        var cut = 0
        var edge = 0
        var handle = 0
        var sumDiameter = 0.0
        var minDiameter = Double.NaN
        var maxDiameter = Double.NaN

        for (item in items) {
            if (item.isSettled()) {
                settled += 1
                sumDiameter += item.diameter
                if (minDiameter.isNaN() || item.diameter < minDiameter) {
                    minDiameter = item.diameter
                }
                if (maxDiameter.isNaN() || item.diameter > maxDiameter) {
                    maxDiameter = item.diameter
                }
                when (item.stage) {
                    STAGE_PICK -> pick += 1
                    STAGE_PRESS -> press += 1
                    STAGE_CUT -> cut += 1
                    STAGE_EDGE -> edge += 1
                    STAGE_HANDLE -> handle += 1
                    else -> unsettled += 1
                }
            } else {
                unsettled += 1
            }
        }

        val averageDiameter = if (settled > 0) sumDiameter / settled else 0.0
        val minOut = if (minDiameter.isNaN()) 0.0 else minDiameter
        val maxOut = if (maxDiameter.isNaN()) 0.0 else maxDiameter

        return BindframestepStats(
            total = total,
            settled = settled,
            unsettled = unsettled,
            pickCount = pick,
            pressCount = press,
            cutCount = cut,
            edgeCount = edge,
            handleCount = handle,
            minDiameter = minOut,
            maxDiameter = maxOut,
            averageDiameter = averageDiameter
        )
    }

    /** 指定工序的件数：按阶号取计数，未登记阶号回落零，调用方不必判空。 */
    fun countOf(stats: BindframestepStats, stage: Int): Int {
        return when (stage) {
            STAGE_PICK -> stats.pickCount
            STAGE_PRESS -> stats.pressCount
            STAGE_CUT -> stats.cutCount
            STAGE_EDGE -> stats.edgeCount
            STAGE_HANDLE -> stats.handleCount
            else -> 0
        }
    }

    /** 工序负荷最满的一阶：并列时取工序号较小者，结果确定可复现，不随遍历次序漂移。 */
    fun busiestStage(stats: BindframestepStats): Int {
        val pairs = listOf(
            STAGE_PICK to stats.pickCount,
            STAGE_PRESS to stats.pressCount,
            STAGE_CUT to stats.cutCount,
            STAGE_EDGE to stats.edgeCount,
            STAGE_HANDLE to stats.handleCount
        )
        var best = STAGE_UNKNOWN
        var bestCount = 0
        for ((stage, count) in pairs) {
            if (count > bestCount) {
                best = stage
                bestCount = count
            }
        }
        return best
    }

    /** 单阶负荷率：该阶件数除以已落阶总数；空批回落零，分母先判零避免除零。 */
    fun loadRate(stats: BindframestepStats, stage: Int): Double {
        if (stats.settled == 0) return 0.0
        return countOf(stats, stage).toDouble() / stats.settled
    }

    /** 未定阶率：未落阶条目占批量比例；空批回落零，分母先判零。 */
    fun unsettledRate(stats: BindframestepStats): Double {
        if (stats.total == 0) return 0.0
        return stats.unsettled.toDouble() / stats.total
    }

    /** 五阶件数有序表：按工序先后排列，供看板逐阶取数与绘图。 */
    fun orderedCounts(stats: BindframestepStats): List<Int> {
        return listOf(
            stats.pickCount,
            stats.pressCount,
            stats.cutCount,
            stats.edgeCount,
            stats.handleCount
        )
    }
}
