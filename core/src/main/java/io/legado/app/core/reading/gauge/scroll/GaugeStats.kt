package io.legado.app.core.reading.gauge.scroll

/**
 * 一次进度条展示留痕：刻度数、合并数、标签数与平均刻度间隙；空样本不除零。
 *
 * 〔口径〕
 * - [tickCount] 取刻度表长度；[collapsedCount] / [labelCount] 负值钳到 0。
 * - 平均间隙只在相邻刻度均为有限值时计入；刻度少于 2 个或全部非有限，均值返 0.0。
 * - [Empty] 全零基线，供首轮展示前占位。
 */
data class GaugeStats(
    val tickCount: Int,
    val collapsedCount: Int,
    val labelCount: Int,
    val avgTickGapPx: Double,
) {

    companion object {
        /** 全零空基线。 */
        val Empty: GaugeStats = GaugeStats(0, 0, 0, 0.0)

        /** 由本轮刻度表、合并条数、标签条数快照；空样本均值 0.0，不做除数 0 运算。 */
        fun snapshot(ticks: List<Double>, collapsed: Int, labels: Int): GaugeStats {
            val tickCount = ticks.size
            val gap = if (tickCount >= 2) {
                var finitePairs = 0
                var sum = 0.0
                for (i in 1 until tickCount) {
                    val a = ticks[i - 1]
                    val b = ticks[i]
                    if (a.isFinite() && b.isFinite()) {
                        sum += Math.abs(b - a)
                        finitePairs++
                    }
                }
                if (finitePairs > 0) sum / finitePairs else 0.0
            } else {
                0.0
            }
            return GaugeStats(
                tickCount = tickCount,
                collapsedCount = collapsed.coerceAtLeast(0),
                labelCount = labels.coerceAtLeast(0),
                avgTickGapPx = gap,
            )
        }
    }
}
