package io.legado.app.core.text.layout.linemap

/**
 * 单块行号区间：0 基块序号 + 起止全局行号（1 基闭区间）。
 *
 * @property blockIndex 块在入参表中的 0 基序号。
 * @property kind 块种类，供反查时判图 / 注不可选中区。
 * @property startLine 块首全局行号（≥1）。
 * @property endLine 块末全局行号（≥ [startLine]）。
 */
data class BlockSpan(
    val blockIndex: Int,
    val kind: BlockKind,
    val startLine: Int,
    val endLine: Int,
)

/**
 * 全局行号编排结果：逐块起止行号、总行数、空集 / 超上限留痕。
 *
 * 〔口径〕行号从 1 起连续累加，相邻块首尾相接（上一块末行 +1 = 下一块首行），
 * 全程不出现 0 或负数；空块列表标 [empty] 返空；块数超可注入上限标 [overCap]，
 * 但行号照算完，不截断——截断会让跨章连续滚动的书签基准整体错位。
 */
data class Numbering(
    val spans: List<BlockSpan>,
    val totalLines: Int,
    val empty: Boolean,
    val overCap: Boolean,
) {

    companion object {
        /** 可注入块数上限；超出标 [overCap] 但不截断行号。 */
        const val DEFAULT_BLOCK_CAP: Int = 200_000

        /**
         * 给每块编排起止全局行号。
         *
         * @param blocks 排版块表。
         * @param cap 块数上限，缺省 [DEFAULT_BLOCK_CAP]。
         */
        fun number(blocks: List<Block>, cap: Int = DEFAULT_BLOCK_CAP): Numbering {
            if (blocks.isEmpty()) {
                return Numbering(spans = emptyList(), totalLines = 0, empty = true, overCap = false)
            }

            val overCap = blocks.size > cap
            val spans = mutableListOf<BlockSpan>()
            var cursor = 1
            blocks.forEachIndexed { index, block ->
                val start = cursor
                val end = start + block.lineCost - 1
                spans.add(BlockSpan(blockIndex = index, kind = block.kind, startLine = start, endLine = end))
                cursor = end + 1
            }
            // 不变量：首块起始必为 1；构造路径已保证，这里再守一道供后续改坏时及早暴露。
            check(spans.first().startLine == 1) { "首块起始行号必须为 1" }
            return Numbering(spans = spans, totalLines = cursor - 1, empty = false, overCap = overCap)
        }
    }
}
