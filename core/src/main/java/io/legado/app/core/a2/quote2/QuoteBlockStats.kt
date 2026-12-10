package io.legado.app.core.a2.quote2

/**
 * 摘句切分统计快照（只读不可变，纯 JVM）。
 *
 * 为什么与切分 / 配对分件：统计回答「切了多少段、出了多少句、折行多少、配对多少、
 * 坏输入多少」，是跨批次回显口径；累计内聚在 [Recorder]，出账拷成 [Snapshot]，
 * 外部拿不到可变状态。
 */
object QuoteBlockStats {

    /**
     * 只读统计快照（不可变纯数据）。
     *
     * @param splitCount 计入的切分段数。
     * @param sentenceCount 切出的摘句总数。
     * @param wrappedCount 超长折行片数。
     * @param pairedCount 配对成功的引号对数。
     * @param invalidCount 切分 / 配对失败次数。
     * @param emptyCount 空段兜底次数。
     */
    data class Snapshot(
        val splitCount: Int,
        val sentenceCount: Int,
        val wrappedCount: Int,
        val pairedCount: Int,
        val invalidCount: Int,
        val emptyCount: Int,
    )

    /** 全零基线：空批次出账用，无记录时不猜句长、不猜配对率。 */
    val EMPTY: Snapshot = Snapshot(0, 0, 0, 0, 0, 0)

    /**
     * 累计记录器：逐条吃切分 / 配对回执，出账时拷成快照。
     * 为什么不用全局单例：不同摘句集合独立起止，多份记录互不串账。
     */
    class Recorder {

        private var splits = 0
        private var sentences = 0
        private var wrapped = 0
        private var paired = 0
        private var invalid = 0
        private var empty = 0

        /** 计入一条切分回执；Clamped 的折行数并入 wrapped 桶，成功句数并入 sentenceCount。 */
        fun recordSplit(outcome: QuoteSplitter.SplitOutcome) {
            splits += 1
            when (outcome) {
                is QuoteSplitter.SplitOutcome.Assumed -> sentences += outcome.sentences.size
                is QuoteSplitter.SplitOutcome.Clamped -> {
                    sentences += outcome.sentences.size
                    wrapped += outcome.wrappedCount
                }
                is QuoteSplitter.SplitOutcome.Invalid -> invalid += 1
            }
        }

        /** 计入一条配对回执；成功对数并入 paired，配不平与空文本分别归集。 */
        fun recordPair(outcome: QuotePairing.PairOutcome) {
            when (outcome) {
                is QuotePairing.PairOutcome.Assumed -> paired += outcome.pairs.size
                is QuotePairing.PairOutcome.Clamped -> invalid += 1
                is QuotePairing.PairOutcome.Invalid -> empty += 1
            }
        }

        /** 手工补记折行片数；与切分回执自带的折行数并入同一桶。 */
        fun recordWrapped(count: Int) {
            if (count > 0) wrapped += count
        }

        /** 是否有过有效切分落点；空记录返回 false。 */
        fun hasValidEntry(): Boolean = sentences + paired > 0

        /** 出只读快照；无记录时各桶归零，不补猜测值。 */
        fun snapshot(): Snapshot = Snapshot(
            splitCount = splits,
            sentenceCount = sentences,
            wrappedCount = wrapped,
            pairedCount = paired,
            invalidCount = invalid,
            emptyCount = empty,
        )
    }
}
