package io.legado.app.core.a2.cardx2

/**
 * 卡片画像只读快照：布局次数、三类截断标记计数、平均保留行数。
 *
 * 为什么用不可变快照：计数在卡片渲染链路持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param layoutCount 已上报布局求解次数
 * @param overflowCount 总高不足触发溢出次数
 * @param ellipsisCount 追加省略号的截断次数
 * @param cleanCutCount 断点落在标点收尾处的次数
 * @param invalidCount 布局负高与截断上限非正合计次数
 * @param avgKeptLines 平均每次截断保留行数；无截断为 0
 */
data class CardStats(
    val layoutCount: Long,
    val overflowCount: Long,
    val ellipsisCount: Long,
    val cleanCutCount: Long,
    val invalidCount: Long,
    val avgKeptLines: Double,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: CardStats = CardStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：布局结果与截断结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值；高度分配归 [Layout]，截断归 [Truncate]。
 */
class CardStatsRecorder {

    private var layoutCount = 0L
    private var overflowCount = 0L
    private var ellipsisCount = 0L
    private var cleanCutCount = 0L
    private var invalidCount = 0L
    private var keptSum = 0L
    private var truncateCount = 0L

    /** 上报一次布局求解；overflow 与 invalid 分别入账。 */
    fun recordLayout(result: LayoutResult) {
        layoutCount++
        if (result.overflow) overflowCount++
        if (result.invalid) invalidCount++
    }

    /**
     * 上报一次截断结果。
     *
     * invalid 截断（上限非正）不进保留行数口径，只累计 invalid；
     * ellipsis 与 cleanCut 分开计数，便于区分「截了」与「截得干净」。
     */
    fun recordTruncate(result: TruncateResult) {
        if (result.invalid) {
            invalidCount++
            return
        }
        truncateCount++
        keptSum += result.keptLines
        if (result.ellipsis) ellipsisCount++
        if (result.cleanCut) cleanCutCount++
    }

    /** 取当前计数只读快照；均值按截断次数摊，无截断返 0 不除零。 */
    fun snapshot(): CardStats {
        val avg = if (truncateCount == 0L) 0.0 else keptSum.toDouble() / truncateCount
        return CardStats(
            layoutCount = layoutCount,
            overflowCount = overflowCount,
            ellipsisCount = ellipsisCount,
            cleanCutCount = cleanCutCount,
            invalidCount = invalidCount,
            avgKeptLines = avg,
        )
    }
}
