package io.legado.app.core.sky.anomaly.omen

/**
 * 异象判定统计画像（批号 W617 · 纯 JVM；不可变快照 + 私有累加器）。
 *
 * 画像按等级桶累计，不持有单次观测；快照 [OmenProfile] 只读不可变。
 */
data class OmenProfile(
    val total: Long,
    val perLevel: Map<String, Long>,
    val avgScore: Double,
) {
    companion object {
        /** 空基线：全零，供首轮对账与未接流量场景兜底。 */
        val Empty: OmenProfile = OmenProfile(0L, emptyMap(), 0.0)

        /**
         * 快照组装；均值 = 累计分 / 总轮次，零轮次兜底 0.0，不除零。
         */
        fun snapshot(total: Long, perLevel: Map<String, Long>, scoreSum: Long): OmenProfile {
            val safeTotal = total.coerceAtLeast(0L)
            val avg = if (safeTotal == 0L) 0.0 else scoreSum.toDouble() / safeTotal
            return OmenProfile(safeTotal, perLevel, avg)
        }
    }
}

/** 逐轮回放异象归约结果的私有累加器；调用方单线程使用，本层不承诺线程安全。 */
class OmenProfileRecorder {

    private var total: Long = 0L
    private var scoreSum: Long = 0L
    private val perLevel: LinkedHashMap<String, Long> = LinkedHashMap()

    /** 回放一条归约结果；等级名入桶，分数累加进均值分子。 */
    fun record(outcome: OmenOutcome) {
        total += 1L
        scoreSum += outcome.score.toLong()
        val label = outcome.level.label
        perLevel[label] = perLevel.getOrDefault(label, 0L) + 1L
    }

    /** 出只读快照；累加器本身不外露。 */
    fun snapshot(): OmenProfile =
        OmenProfile.snapshot(total, perLevel.toMap(), scoreSum)
}
