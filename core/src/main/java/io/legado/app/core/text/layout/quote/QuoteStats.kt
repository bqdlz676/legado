package io.legado.app.core.text.layout.quote

/**
 * 引文块统计：块数、各层计数、钳制次数、回缩次数、识别失败数。
 * 纯计数器汇总，不复制行内容；供自检与上层看板对账。
 *
 * @property quoteCount 引文块总数。
 * @property depthCounts 各嵌套层（1..3）块数，键为层号。
 * @property clampedCount 深度越界被钳制的块数。
 * @property narrowedCount 版心过窄、缩进被逐档回缩的块数。
 * @property failedCount 形似引文起始但证据不足、未能成块的候选数。
 */
data class QuoteStats(
    val quoteCount: Int,
    val depthCounts: Map<Int, Int>,
    val clampedCount: Int,
    val narrowedCount: Int,
    val failedCount: Int,
) {

    companion object {
        /** 空统计：全零、空映射，避免 0 被误读成「第 0 块有内容」。 */
        val Empty: QuoteStats = QuoteStats(0, emptyMap(), 0, 0, 0)

        /** 单批汇总；[narrowedCount] 由缩排结果回写，[failedCount] 来自扫描器。 */
        fun ofMany(
            blocks: List<QuoteBlock>,
            failedCount: Int = 0,
            narrowedCount: Int = 0,
        ): QuoteStats {
            val depthCounts = mutableMapOf<Int, Int>()
            var clamped = 0
            for (block in blocks) {
                depthCounts[block.depth] = (depthCounts[block.depth] ?: 0) + 1
                if (block.clamped) clamped += 1
            }
            return QuoteStats(
                quoteCount = blocks.size,
                depthCounts = depthCounts,
                clampedCount = clamped,
                narrowedCount = narrowedCount,
                failedCount = failedCount,
            )
        }
    }
}
