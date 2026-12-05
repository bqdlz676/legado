package io.legado.app.core.a2.sent2

/**
 * 句子切分画像只读快照：轮次 + 三类回执计数 + 句 / 边界 / 引号 / 省略号 / 缩写点计数 + 三态分桶。
 *
 * 为什么用不可变快照：切分链路可能被上层反复调用，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（每条回执计一轮）
 * @param sentenceCount 累计产出句数
 * @param paraBreakCount 累计段落换行强制句界数
 * @param closingQuoteCount 累计并入句尾的收尾引号 / 括号条数
 * @param ellipsisCount 累计识别省略号个数
 * @param abbrevDotCount 累计未切分的缩写点 / 小数点个数
 * @param assumedCount 推定态回执条数
 * @param clampedCount 钳制态回执条数
 * @param invalidCount 非法态回执条数
 */
data class SentStats2(
    val rounds: Int,
    val sentenceCount: Int,
    val paraBreakCount: Int,
    val closingQuoteCount: Int,
    val ellipsisCount: Int,
    val abbrevDotCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: SentStats2 = SentStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：切分回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；句界规划归 [SentenceKernel2]。
 */
class SentStats2Recorder {

    private var rounds = 0
    private var sentences = 0
    private var paraBreaks = 0
    private var closingQuotes = 0
    private var ellipses = 0
    private var abbrevDots = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: SentMark2) {
        when (mark) {
            SentMark2.ASSUMED -> assumed++
            SentMark2.CLAMPED -> clamped++
            SentMark2.INVALID -> invalid++
            SentMark2.PLAIN -> Unit
        }
    }

    /** 上报一次句子切分回执。 */
    fun recordSplit(report: SentReport2) {
        rounds++
        sentences += report.sentences.size
        paraBreaks += report.paragraphBreaks
        closingQuotes += report.closingQuoteCount
        ellipses += report.ellipsisCount
        abbrevDots += report.abbrevDotCount
        bump(report.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SentStats2 =
        SentStats2(
            rounds = rounds,
            sentenceCount = sentences,
            paraBreakCount = paraBreaks,
            closingQuoteCount = closingQuotes,
            ellipsisCount = ellipses,
            abbrevDotCount = abbrevDots,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
