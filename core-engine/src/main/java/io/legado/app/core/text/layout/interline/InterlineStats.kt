package io.legado.app.core.text.layout.interline

/**
 * 双行夹注统计：注条数、槽对数、各类回收 / 续排 / 降级 / 嵌套计数。
 * 纯计数器汇总，不复制行内容；供自检与上层看板对账。
 *
 * @property noteCount 落位注条数（空注 / 纯空白不计）。
 * @property pairCount 落位槽对总数（降级单行按行计对，右槽空）。
 * @property tightenedCount 度量回收过的注条数（双行总高超正文行高）。
 * @property continuedCount 跨页后续排重起的槽对数。
 * @property degradedSingleCount 超整页降级单行的注条数。
 * @property nestedCount 注中注条数。
 */
data class InterlineStats(
    val noteCount: Int,
    val pairCount: Int,
    val tightenedCount: Int,
    val continuedCount: Int,
    val degradedSingleCount: Int,
    val nestedCount: Int,
) {

    companion object {

        /** 空统计：全零、空口径，避免 0 被误读成「第 0 条有注」。 */
        val Empty: InterlineStats = InterlineStats(0, 0, 0, 0, 0, 0)

        /** 从分页结果汇总；只读快照，不回写排布裁决。 */
        fun of(result: InterlinePagerResult): InterlineStats {
            val entries = result.entries
            return InterlineStats(
                noteCount = entries.count { it.span.contentLength > 0 },
                pairCount = entries.sumOf { it.pairs.size },
                tightenedCount = entries.count { it.tightened },
                continuedCount = result.pages.flatMap { it.pairs }.count { it.continued },
                degradedSingleCount = entries.count { it.degradedSingle },
                nestedCount = entries.count { it.span.nested },
            )
        }
    }
}
