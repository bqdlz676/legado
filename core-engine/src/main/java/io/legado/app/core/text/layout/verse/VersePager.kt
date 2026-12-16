package io.legado.app.core.text.layout.verse

/**
 * 一页落位：页序号、本页行、本页被迫跨页的片序号。
 *
 * @property pageIndex 页序号，0 起。
 * @property lines 本页落位行，序与排版顺序一致。
 * @property splitStanzas 本页触发跨页降级的片序号；正常整片落页为空。
 */
data class VersePage(
    val pageIndex: Int,
    val lines: List<LaidLine>,
    val splitStanzas: List<Int>,
)

/**
 * 分页结果：排版回指 + 页高 + 页列；统计由 [VerseStats] 派生。
 */
data class VersePagerResult(
    val layout: VerseLayoutResult,
    val pageHeight: Int,
    val pages: List<VersePage>,
) {
    /** 总页数；空排版为 0。 */
    val pageCount: Int get() = pages.size
}

/**
 * 韵文分页器：片不跨页。
 *
 * 〔分页口径〕
 * 1. 整片优先：当前页余量放不下一整片时，整片下推新页，不留半片缝。
 * 2. 超页高降级：片本身高于页高时，允许跨页拆分，并在模型片上标
 *    [VerseStanza.stanzaSplit]；不缩行高、不删行。
 * 3. 题行绑定首页：题先于正文落首页，题本身单行不拆。
 * 4. 空排版直出零页；页高 ≤0 时按单行容量兜底，不除零、不崩。
 */
class VersePager {

    /** 执行分页；同一输入重复调用结果一致（无随机、无状态残留）。 */
    fun paginate(layout: VerseLayoutResult, pageHeight: Int): VersePagerResult {
        val lines = layout.lines
        if (lines.isEmpty()) return VersePagerResult(layout, pageHeight, emptyList())

        val lineHeight = layout.spec.lineHeight.coerceAtLeast(1)
        val titleLines = lines.filter { it.stanzaIndex < 0 }
        val bodyGroups = lines.filter { it.stanzaIndex >= 0 }
            .groupBy { it.stanzaIndex }
            .toSortedMap()

        val groups = buildList {
            if (titleLines.isNotEmpty()) add(-1 to titleLines)
            bodyGroups.forEach { (idx, group) -> add(idx to group) }
        }

        val pages = mutableListOf<VersePage>()
        var current = mutableListOf<LaidLine>()
        var used = 0
        var pageSplits = mutableListOf<Int>()

        fun flush() {
            if (current.isNotEmpty()) {
                pages += VersePage(pages.size, current.toList(), pageSplits.toList())
            }
            current = mutableListOf()
            used = 0
            pageSplits = mutableListOf()
        }

        for ((index, group) in groups) {
            var rest = group
            while (rest.isNotEmpty()) {
                val groupHeight = rest.size * lineHeight
                when {
                    // 余量放得下：整片落本页。
                    used + groupHeight <= pageHeight -> {
                        current += rest
                        used += groupHeight
                        rest = emptyList()
                    }
                    current.isEmpty() -> {
                        // 本页空：整片放得下就整落；超页高则降级跨页并标记。
                        if (groupHeight <= pageHeight) {
                            current += rest
                            used += groupHeight
                            rest = emptyList()
                        } else {
                            val capacity = (pageHeight / lineHeight).coerceAtLeast(1)
                            val fit = rest.take(capacity)
                            current += fit
                            used += fit.size * lineHeight
                            rest = rest.drop(capacity)
                            markSplit(layout, index)
                            pageSplits += index
                            flush()
                        }
                    }
                    // 片不跨页：本页已有内容且整片放不下，整片下推新页。
                    else -> flush()
                }
            }
        }
        flush()
        return VersePagerResult(layout, pageHeight, pages.toList())
    }

    /** 回写片级跨页标记；题行组（index=-1）不参与标记。 */
    private fun markSplit(layout: VerseLayoutResult, index: Int) {
        if (index >= 0) {
            layout.verse.stanzas.getOrNull(index)?.stanzaSplit = true
        }
    }
}
