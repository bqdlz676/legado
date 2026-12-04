package io.legado.app.core.a2.quotex2

/**
 * 摘录画像只读快照：摘录数、三类边界计数、平均摘录长度。
 *
 * 为什么用不可变快照：计数在摘录链路持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param excerptCount 已上报摘录批次（invalid 批次不计入）
 * @param resplitCount 单句超上限被迫硬切的批次数
 * @param noPageCount 出处缺页码次数
 * @param invalidCount 切分非法与出处主体缺失合计次数
 * @param avgExcerptLength 平均摘录段字数（总字数 / 段数）；无段为 0
 */
data class QuoteStats(
    val excerptCount: Long,
    val resplitCount: Long,
    val noPageCount: Long,
    val invalidCount: Long,
    val avgExcerptLength: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: QuoteStats = QuoteStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：切分结果与出处就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值；切句归 [Excerpt]，出处裁决归 [Attach]。
 */
class QuoteStatsRecorder {

    private var excerptCount = 0L
    private var resplitCount = 0L
    private var noPageCount = 0L
    private var invalidCount = 0L
    private var totalChars = 0L
    private var partCount = 0L

    /**
     * 上报一次切分结果。
     *
     * invalid 切分（上限非正 / 原文空白）不进摘录数与字数口径，只累计 invalid；
     * resplit 标记单独入账，便于识别超长摘录的占比。
     */
    fun record(split: ExcerptSplit) {
        if (split.invalid) {
            invalidCount++
            return
        }
        excerptCount++
        if (split.resplit) resplitCount++
        totalChars += split.parts.sumOf { it.length }
        partCount += split.parts.size
    }

    /** 上报一次出处；invalid 出处只累计 invalid，不计 noPage。 */
    fun record(attach: Attach) {
        if (attach.invalid) {
            invalidCount++
            return
        }
        if (attach.noPage) noPageCount++
    }

    /** 取当前计数只读快照；均值按摘录段摊，无段返 0 不除零。 */
    fun snapshot(): QuoteStats {
        val avg = if (partCount == 0L) 0.0 else totalChars.toDouble() / partCount
        return QuoteStats(
            excerptCount = excerptCount,
            resplitCount = resplitCount,
            noPageCount = noPageCount,
            invalidCount = invalidCount,
            avgExcerptLength = avg,
        )
    }
}
