package io.legado.app.core.a2.rrm2

/**
 * rrm2 统计画像只读快照：合并轮次、入账路数、命中数、跨榜合并数、空榜数与三态分桶。
 *
 * 为什么用不可变快照：合并链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新状态；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param sourceCount 累计入账榜单路数
 * @param hitCount 累计命中候选数
 * @param mergedCount 累计跨榜合并候选数
 * @param missingSources 累计空榜路数
 * @param assumedCount 推定态结果数（跨榜对齐合并）
 * @param clampedCount 钳制态结果数（存在空榜缺侧）
 * @param invalidCount 非法态结果数（全空 / k 非正 / 负权重）
 */
data class Rrm2Stats2(
    val rounds: Int,
    val sourceCount: Int,
    val hitCount: Int,
    val mergedCount: Int,
    val missingSources: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Rrm2Stats2 = Rrm2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：合并回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；RRF 计分、跨榜去重、稳定保序归 [RrmKernel2]。
 */
class Rrm2Stats2Recorder {

    private var rounds = 0
    private var sources = 0
    private var hits = 0
    private var merged = 0
    private var missing = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Rrm2Mark2) {
        when (mark) {
            Rrm2Mark2.ASSUMED -> assumed++
            Rrm2Mark2.CLAMPED -> clamped++
            Rrm2Mark2.INVALID -> invalid++
            Rrm2Mark2.PLAIN -> Unit
        }
    }

    /** 上报一次 RRM 合并回执。 */
    fun recordResult(result: Rrm2Result2) {
        rounds++
        sources += result.sourceCount
        hits += result.hits.size
        merged += result.mergedCount
        missing += result.missingSources
        bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Rrm2Stats2 = Rrm2Stats2(
        rounds = rounds,
        sourceCount = sources,
        hitCount = hits,
        mergedCount = merged,
        missingSources = missing,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
