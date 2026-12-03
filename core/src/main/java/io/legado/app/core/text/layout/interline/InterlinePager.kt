package io.legado.app.core.text.layout.interline

import kotlin.math.min

/**
 * 一页落位的一对双行槽：归属注条目、续排标记、降级标记。
 *
 * @property spanOrdinal 所属注条目序（与入参列表序一致，0 起）。
 * @property pair 左右槽文本；降级单行时右槽恒空。
 * @property continued 本对是注文跨页后在下一页重起的一对；同页内后继对不标。
 * @property degradedSingle 所属注超整页、已降级为单行小字落位。
 */
data class PlacedPair(
    val spanOrdinal: Int,
    val pair: InterlinePair,
    val continued: Boolean = false,
    val degradedSingle: Boolean = false,
)

/**
 * 一页落位：页序号与本页槽对序列。
 *
 * @property pageIndex 页序号，0 起。
 * @property pairs 本页落位槽对，序与排版顺序一致。
 */
data class InterlinePage(
    val pageIndex: Int,
    val pairs: List<PlacedPair>,
)

/**
 * 单条注的分页裁决：双行对序列、是否超整页降级单行、是否被度量回收过。
 *
 * @property span 注条目原文（只读引用，不复制注文）。
 * @property pairs 落位槽对；降级单行时每对右槽为空。
 * @property degradedSingle 单条注双行对数超一页容量，降级为单行小字。
 * @property tightened 度量层双行总高超正文行高、已按比例回收。
 */
data class PlannedEntry(
    val span: InterlineSpan,
    val pairs: List<InterlinePair>,
    val degradedSingle: Boolean,
    val tightened: Boolean,
)

/**
 * 分页结果：条目裁决 + 页序列；统计由 [InterlineStats] 派生。
 */
data class InterlinePagerResult(
    val entries: List<PlannedEntry>,
    val pages: List<InterlinePage>,
) {

    /** 总页数；空排版为 0。 */
    val pageCount: Int get() = pages.size
}

/** 落位中间记录：槽对归属页序号；页分组与 continued 标记在两趟扫描写完。 */
private data class LaidRecord(
    val spanOrdinal: Int,
    val pair: InterlinePair,
    val degradedSingle: Boolean,
    val page: Int,
)

/**
 * 双行夹注分页器：双行同页断开，注文超整页降级单行。
 *
 * 〔分页口径〕
 * 1. 双行原子：一对左右槽必须同页，不允许左槽在上页、右槽在下页；余量放不下整对，
 *    整对下推新页，不留半对缝。
 * 2. 跨页续排：注文跨页后，下一页重起的首对标 continued；同页内后继对不标。
 * 3. 超整页降级：一条注的双行对数 > 一页容量时，降级为单行小字顺排，标 degradedSingle；
 *    单行不再成对，右槽恒空，可按单行容量跨页流动。
 * 4. 空注不产页；容量非正按 1 兜底，不除零、不崩。
 */
class InterlinePager(
    private val pairsPerPage: Int,
    private val singleRowsPerPage: Int,
    private val singleCharsPerRow: Int,
) {

    /**
     * 执行分页。
     *
     * @param spans 注条目，序即落位序。
     * @param split 切槽函数（同包 [InterlineSplit] 注入）；空注返空表。
     * @param tightened 各注度量回收标记，与 [spans] 等长；缺省按 false。
     */
    fun paginate(
        spans: List<InterlineSpan>,
        split: (InterlineSpan) -> List<InterlinePair>,
        tightened: List<Boolean>,
    ): InterlinePagerResult {
        if (spans.isEmpty()) return InterlinePagerResult(emptyList(), emptyList())

        val pairCap = pairsPerPage.coerceAtLeast(1)
        val rowCap = singleRowsPerPage.coerceAtLeast(1)
        val rowChars = singleCharsPerRow.coerceAtLeast(1)

        // 先逐条裁决：双行对数超一页容量即降级单行；注文一字不删，只改成单行顺排。
        val entries = spans.mapIndexed { index, span ->
            val rawPairs = split(span)
            val tight = tightened.getOrNull(index) ?: false
            if (rawPairs.isNotEmpty() && rawPairs.size > pairCap) {
                val rows = splitSingleRows(span.text, rowChars)
                PlannedEntry(
                    span = span,
                    pairs = rows.map { InterlinePair(it, "") },
                    degradedSingle = true,
                    tightened = tight,
                )
            } else {
                PlannedEntry(
                    span = span,
                    pairs = rawPairs,
                    degradedSingle = false,
                    tightened = tight,
                )
            }
        }

        // 第一趟：原子落页。双行对整对下推；降级单行按行顺排，行可跨页。
        val records = mutableListOf<LaidRecord>()
        entries.forEachIndexed { ordinal, entry ->
            if (entry.pairs.isEmpty()) return@forEachIndexed
            val cap = if (entry.degradedSingle) rowCap else pairCap
            var page = records.lastOrNull()?.page ?: 0
            var used = records.lastOrNull()?.let { last ->
                records.count { it.page == last.page }
            } ?: 0
            entry.pairs.forEach { pair ->
                if (used >= cap) {
                    page += 1
                    used = 0
                }
                records += LaidRecord(ordinal, pair, entry.degradedSingle, page)
                used += 1
            }
        }

        // 第二趟：按页分组；continued = 本对所在页晚于该注首对所在页。
        val firstPagePerEntry = mutableMapOf<Int, Int>()
        records.forEach { rec ->
            firstPagePerEntry.putIfAbsent(rec.spanOrdinal, rec.page)
        }
        val pages = records.groupBy { it.page }
            .toSortedMap()
            .entries
            .mapIndexed { index, entry ->
                val (_, list) = entry
                val placed = list.map { rec ->
                    PlacedPair(
                        spanOrdinal = rec.spanOrdinal,
                        pair = rec.pair,
                        continued = rec.page > (firstPagePerEntry[rec.spanOrdinal] ?: rec.page),
                        degradedSingle = rec.degradedSingle,
                    )
                }
                InterlinePage(index, placed)
            }

        return InterlinePagerResult(entries, pages)
    }

    /** 降级单行：按单行容量硬切；降级路径本就是兜底，不再做句读避让。 */
    private fun splitSingleRows(text: String, rowChars: Int): List<String> {
        if (text.isBlank()) return emptyList()
        val rows = mutableListOf<String>()
        var rest = text
        while (rest.isNotEmpty()) {
            val cut = min(rest.length, rowChars)
            rows += rest.substring(0, cut)
            rest = rest.substring(cut)
        }
        return rows
    }
}
