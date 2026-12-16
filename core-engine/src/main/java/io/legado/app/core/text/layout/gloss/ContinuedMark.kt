package io.legado.app.core.text.layout.gloss

/** 续标种类：FIRST 块首现页；CONTINUED 前页已断、本页续排。 */
enum class ContinuedKind { FIRST, CONTINUED }

/**
 * 跨页续标结果。
 *
 * 为什么只出标记与块号：「注X（续）」的成串格式（圈码 / 中文数字 / 括号样式）归注号层，
 * 本层不拼展示串；上层按 [blockIndex] 取回块号，套自己的格式串注入页脚。
 *
 * @property blockIndex 被断块在输入列表中的序号（0 起）。
 * @property kind 首现 / 续排。
 * @property breakIndex 被断处在入参 pageBreaks 中的序号（0 起）；FIRST 无断点为 null。
 * @property orphanSplit 块被拆出单行段；本层只认「整块仅一行仍被跨页撕开」的可判定情形。
 */
data class ContinuedEntry(
    val blockIndex: Int,
    val kind: ContinuedKind,
    val breakIndex: Int?,
    val orphanSplit: Boolean,
)

/**
 * 注疏跨页续标：只判跨页、出首现 / 续标记与块号，不画页脚、不拼续标文本。
 */
object ContinuedMark {

    /**
     * @param blocks 注疏块；坏块不参与续标。
     * @param pageBreaks 页断点字符偏移（升序即可，不强制去重）；块 [charStart, charEnd)
     *   跨过任一断点即判跨页。
     */
    fun mark(blocks: List<GlossBlock>, pageBreaks: List<Int>): List<ContinuedEntry> {
        val out = ArrayList<ContinuedEntry>()
        blocks.forEachIndexed { index, block ->
            if (block.invalid) return@forEachIndexed
            val crossed = pageBreaks.indices.filter { b ->
                block.charStart <= pageBreaks[b] && pageBreaks[b] < block.charEnd
            }
            if (crossed.isEmpty()) return@forEachIndexed

            // 单行块被页断点撕开：续排侧只剩一行，属必须回并的孤段。
            val orphanSplit = block.lines <= 1
            out += ContinuedEntry(index, ContinuedKind.FIRST, breakIndex = null, orphanSplit)
            crossed.forEach { b ->
                out += ContinuedEntry(index, ContinuedKind.CONTINUED, breakIndex = b, orphanSplit)
            }
        }
        return out
    }
}
