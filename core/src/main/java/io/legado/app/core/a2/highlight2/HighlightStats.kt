package io.legado.app.core.a2.highlight2

/**
 * 高亮画像只读快照：词条数、命中数、合并 / 平局计数、平均命中长度。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param termCount 参与扫描的词条条数（合并去重后）
 * @param hitCount 扫描产出的命中条数
 * @param mergedCount 同词多条合并为一的词面数
 * @param tieCount 等长重叠、按先入裁决的命中数
 * @param avgHitLength 平均命中长度；无记录时为 0，不除零
 */
data class HighlightStats(
    val termCount: Long,
    val hitCount: Long,
    val mergedCount: Long,
    val tieCount: Long,
    val avgHitLength: Double,
) {
    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: HighlightStats = HighlightStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：词条支路与命中支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个 record 入口：词条数与合并数来自合并报告，命中数、平局与长度来自扫描
 * 结果，两路数据在不同时机到达；合在一个入口会强迫上层先凑齐再上报。
 */
class HighlightStatsRecorder {

    private var termCount = 0L
    private var hitCount = 0L
    private var mergedCount = 0L
    private var tieCount = 0L
    private var lengthSum = 0L

    /** 上报一次合并报告：计词条数与合并词面数。 */
    fun record(report: TermMergeReport) {
        termCount += report.terms.size.toLong()
        mergedCount += report.mergedCount.toLong()
    }

    /** 上报一批扫描命中：计命中条数、平局数与命中长度合计。 */
    fun record(hits: List<Hit>) {
        hitCount += hits.size.toLong()
        for (hit in hits) {
            if (hit.tie) tieCount++
            lengthSum += hit.length.toLong()
        }
    }

    /** 取当前计数只读快照；平均长度按命中条数摊，零记录返 0。 */
    fun snapshot(): HighlightStats {
        val avg = if (hitCount == 0L) 0.0 else lengthSum.toDouble() / hitCount
        return HighlightStats(
            termCount = termCount,
            hitCount = hitCount,
            mergedCount = mergedCount,
            tieCount = tieCount,
            avgHitLength = avg,
        )
    }
}
