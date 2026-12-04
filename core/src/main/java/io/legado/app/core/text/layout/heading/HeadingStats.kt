package io.legado.app.core.text.layout.heading

/**
 * 一条可统计记录：标题模型 + 另页判定 + 块度量。三者由排版链路在同一点汇总，
 * 统计层一趟遍历累加，不复制文本内容。
 */
data class HeadingRecord(
    val heading: Heading,
    val decision: BreakDecision,
    val metrics: HeadingMetrics,
)

/**
 * 标题统计：各级标题数、另页次数、补空白页次数、降级次数。
 * 纯计数器汇总，供自检与上层看板对账。
 *
 * @property levelCounts 各 [HeadingLevel] 条数，序按枚举登记。
 * @property pageBreakCount 另起一页的标题次数。
 * @property insertedBlankCount 因右页要求补空白页的次数。
 * @property degradedCount 命中降级（含缩空白 / 缩字号 / 允许跨页）的标题次数。
 */
data class HeadingStats(
    val levelCounts: Map<HeadingLevel, Int>,
    val pageBreakCount: Int,
    val insertedBlankCount: Int,
    val degradedCount: Int,
) {
    companion object {
        /** 空统计：全零、空映射，避免 0 被误读成「第 0 条有内容」。 */
        val Empty: HeadingStats = HeadingStats(emptyMap(), 0, 0, 0)

        /** 单条汇总。 */
        fun of(record: HeadingRecord): HeadingStats = ofMany(listOf(record))

        /** 批量汇总：单趟遍历累加计数器；不改动入参模型。 */
        fun ofMany(records: List<HeadingRecord>): HeadingStats {
            val levelCounts = mutableMapOf<HeadingLevel, Int>()
            var pageBreak = 0
            var insertedBlank = 0
            var degraded = 0
            for (record in records) {
                levelCounts[record.heading.level] =
                    (levelCounts[record.heading.level] ?: 0) + 1
                if (record.decision.startNewPage) pageBreak += 1
                if (record.decision.insertedBlank) insertedBlank += 1
                if (record.metrics.downgraded) degraded += 1
            }
            return HeadingStats(
                levelCounts = levelCounts,
                pageBreakCount = pageBreak,
                insertedBlankCount = insertedBlank,
                degradedCount = degraded,
            )
        }
    }
}
