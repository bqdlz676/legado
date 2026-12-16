package io.legado.app.core.text.layout.sentbreak

/**
 * 句读切分只读快照：原文长度、句数、各标记次数、平均 / 最长句长、被并入句数。
 *
 * 统计只汇总量级，不回写句序列；不可变值对象。空输入各项归 0，不除零。
 */
data class SentBreakStats(
    val sourceLength: Int,
    val sentenceCount: Int,
    val unclosedCount: Int,
    val clampedCount: Int,
    val atStartCount: Int,
    val shortMergedCount: Int,
    val refusedCount: Int,
    val averageLength: Double,
    val longestLength: Int,
    val mergedIntoCount: Int,
) {

    /** 是否无任何句子（空串 / 全切空兜底）。 */
    val isEmpty: Boolean get() = sentenceCount == 0

    companion object {

        /** 零统计口径；空输入兜底用。 */
        val Empty: SentBreakStats = SentBreakStats(
            sourceLength = 0,
            sentenceCount = 0,
            unclosedCount = 0,
            clampedCount = 0,
            atStartCount = 0,
            shortMergedCount = 0,
            refusedCount = 0,
            averageLength = 0.0,
            longestLength = 0,
            mergedIntoCount = 0,
        )

        /**
         * 由原文、句序列、锚点命中与合并结果汇总统计。
         *
         * [anchorHits] 为反查调用产生的命中序列，供累加 [AnchorFlag.CLAMPED] /
         * [AnchorFlag.AT_START]；[mergeResult] 缺省视为未做归并。
         */
        fun from(
            source: String,
            sentences: List<Sentence>,
            anchorHits: List<AnchorHit> = emptyList(),
            mergeResult: MergeResult? = null,
        ): SentBreakStats {
            if (sentences.isEmpty()) return Empty.copy(sourceLength = source.length)

            val totalLength = sentences.sumOf { it.length }
            return SentBreakStats(
                sourceLength = source.length,
                sentenceCount = sentences.size,
                unclosedCount = sentences.count { SentenceFlag.UNCLOSED in it.flags },
                clampedCount = anchorHits.count { AnchorFlag.CLAMPED in it.flags },
                atStartCount = anchorHits.count { AnchorFlag.AT_START in it.flags },
                shortMergedCount = sentences.count { SentenceFlag.SHORT_MERGED in it.flags },
                refusedCount = sentences.count { SentenceFlag.REFUSED in it.flags },
                averageLength = totalLength.toDouble() / sentences.size,
                longestLength = sentences.maxOf { it.length },
                mergedIntoCount = mergeResult?.mergedIntoCount ?: 0,
            )
        }
    }
}
