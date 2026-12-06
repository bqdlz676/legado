package io.legado.app.core.chronicle.gene2

/**
 * 谱系批次只读统计快照。
 *
 * @param traceCount 回溯次数（每次 [Lineage.trace] 记一次）
 * @param cycleCount 命中成环的回溯次数
 * @param undecidableCount 消歧证据不足（返 null）次数
 * @param avgChainLen 平均链长（各回溯链节点数之和 / 回溯次数）；无回溯为 0，不除零
 */
data class GeneStats(
    val traceCount: Long,
    val cycleCount: Long,
    val undecidableCount: Long,
    val avgChainLen: Double,
) {
    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: GeneStats = GeneStats(0, 0, 0, 0.0)
    }
}

/**
 * 谱系统计累加器：回溯结果与消歧结论就地上报，[snapshot] 冻结一帧只读快照。
 *
 * 链长均值按回溯次数摊：链长反映「一次回溯摸出几代」，按候选人数摊会被宽表稀释。
 */
class GeneStatsRecorder {

    private var traceCount = 0L
    private var cycleCount = 0L
    private var undecidableCount = 0L
    private var totalLen = 0L

    /** 上报一次回溯结果；成环单独入账，链长并入均值口径。 */
    fun trace(result: LineageResult) {
        traceCount++
        if (result.cycle) cycleCount++
        totalLen += result.chain.size
    }

    /** 上报一次消歧证据不足（[Disambig.resolve] 返 null）。 */
    fun undecidable() {
        undecidableCount++
    }

    /** 取当前计数只读快照；无回溯时链长均值返 0。 */
    fun snapshot(): GeneStats {
        val avg = if (traceCount == 0L) 0.0 else totalLen.toDouble() / traceCount
        return GeneStats(
            traceCount = traceCount,
            cycleCount = cycleCount,
            undecidableCount = undecidableCount,
            avgChainLen = avg,
        )
    }
}
