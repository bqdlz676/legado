package io.legado.app.core.search.orchestra.merge

/**
 * 命中上限裁剪（纯函数）：每书命中上限 + 全局上限，超限按得分裁。
 *
 * 〔裁剪口径〕
 * 1. 每书上限：按 bookId 分组，组内按 [HitItem.rawScore] 降序、同分按首次出现次序稳定兜底，
 *    尾部条目裁掉；先保证单书不刷屏，再谈全局。
 * 2. 全局上限：每书裁剪之后，跨书再按 rawScore 降序、同分稳定，尾部条目裁掉。
 * 3. 上限 ≤ 0 视为不限制（不按该档裁）；负数同 0，避免误配把结果清空。
 *
 * 〔留痕〕被裁条数分两档回填进 [MergeTrace]：[MergeTrace.trimmedByBook] 与
 * [MergeTrace.trimmedGlobal]，不静默丢条目。本件不改写入参，不重排未被裁的相对次序。
 *
 * 〔边界〕空输入原样返回；纯函数同参同果；不读时钟 / IO / 随机。
 */
object MergeLimit {

    /**
     * 应用两档上限。
     *
     * @param items 已去重条目（来自 [MergeHits.merge]）
     * @param perBookCap 每书保留上限；≤ 0 不限制
     * @param globalCap 全局保留上限；≤ 0 不限制
     * @param trace 合并阶段留痕，裁剪计数在其副本上回填
     * @return 裁剪后条目与更新后的留痕
     */
    fun apply(
        items: List<HitItem>,
        perBookCap: Int,
        globalCap: Int,
        trace: MergeTrace,
    ): Pair<List<HitItem>, MergeTrace> {
        var alive = items.withIndex().toList()
        var trimmedByBook = 0

        // 第一档：每书上限。被裁的只是原始下标，保留条目仍按原出现次序留存。
        if (perBookCap > 0) {
            val droppedIdx = mutableSetOf<Int>()
            for ((_, entries) in alive.groupBy { it.value.bookId }) {
                if (entries.size > perBookCap) {
                    val sorted = entries.sortedWith(
                        compareByDescending<IndexedValue<HitItem>> { it.value.rawScore }
                            .thenBy { it.index },
                    )
                    sorted.drop(perBookCap).forEach { droppedIdx += it.index }
                    trimmedByBook += entries.size - perBookCap
                }
            }
            alive = alive.filter { it.index !in droppedIdx }
        }

        // 第二档：全局上限。跨书按得分降序、同分稳定，尾部裁掉。
        var trimmedGlobal = 0
        if (globalCap > 0 && alive.size > globalCap) {
            val sorted = alive.sortedWith(
                compareByDescending<IndexedValue<HitItem>> { it.value.rawScore }
                    .thenBy { it.index },
            )
            trimmedGlobal = alive.size - globalCap
            alive = sorted.take(globalCap)
        }

        return alive.map { it.value } to trace.withTrim(trimmedByBook, trimmedGlobal)
    }
}
