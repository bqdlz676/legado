package io.legado.app.core.a2.chapteridx2

/**
 * 章节索引内核：章节标题偏移表构建、二分定位、重复标题消歧、缺失标题补位。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 偏移口径为半开字符下标，与排版层切片口径对齐；本层不做正文切分。
 */
object ChapterIndex2 {

    /**
     * 由原始章节列表构建偏移表。
     *
     * 口径：
     * - 标题空白 / null：补位「第 N 章」（N 从 1 起），标 [Mark2.ASSUMED]。
     * - 偏移 < 0 钳回 0；偏移 > textLength 钳回 textLength，标 [Mark2.CLAMPED]。
     * - 偏移早于上一条有效偏移：条目保留留痕并标 [Mark2.INVALID]，不踢出表。
     *
     * @param raw 原始章节序列；空列表返空表
     * @param textLength 全文长度；负值按 0 计
     */
    fun build(raw: List<RawChapter2>, textLength: Int): ChapterTable2 {
        val bound = textLength.coerceAtLeast(0)
        val entries = ArrayList<ChapterEntry2>(raw.size)
        var prevOffset = 0
        raw.forEachIndexed { i, r ->
            var mark = Mark2.PLAIN
            val rawTitle = r.title?.trim().orEmpty()
            val finalTitle: String
            if (rawTitle.isEmpty()) {
                finalTitle = "第${i + 1}章"
                mark = Mark2.ASSUMED
            } else {
                finalTitle = rawTitle
            }

            var off = r.offset
            if (off < 0 || off > bound) {
                off = off.coerceIn(0, bound)
                mark = worst(mark, Mark2.CLAMPED)
            }
            if (i > 0 && off < prevOffset) {
                mark = Mark2.INVALID
            }
            prevOffset = off
            entries.add(ChapterEntry2(i, finalTitle, off, mark))
        }
        val duplicates = entries
            .groupBy { normalize(it.title) }
            .filterValues { it.size > 1 }
        return ChapterTable2(entries, duplicates)
    }

    /**
     * 二分定位：返回偏移 <= query 的最后一条目；query 早于首条偏移返 null。
     * 命中回执带同名内序号与同名总数，供上层做重复标题消歧展示。
     */
    fun locate(table: ChapterTable2, query: Int): ChapterHit2? {
        val entries = table.entries
        if (entries.isEmpty()) return null
        var lo = 0
        var hi = entries.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (entries[mid].offset <= query) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (ans < 0) return null
        val entry = entries[ans]
        val group = table.duplicates[normalize(entry.title)] ?: listOf(entry)
        val ordinal = group.indexOfFirst { it.index == entry.index }
        return ChapterHit2(
            entry = entry,
            ordinal = if (ordinal < 0) 0 else ordinal,
            total = group.size,
            mark = entry.mark,
        )
    }

    /**
     * 按归一化标题取第 ordinal 个同名条目；标题无匹配或 ordinal 越界返 null。
     */
    fun resolveOrdinal(table: ChapterTable2, title: String, ordinal: Int): ChapterEntry2? {
        val key = normalize(title)
        val group = table.duplicates[key]
            ?: table.entries.filter { normalize(it.title) == key }
        if (ordinal < 0 || ordinal >= group.size) return null
        return group[ordinal]
    }

    /** 重复标题分组视图（仅 size > 1）。 */
    fun duplicateGroups(table: ChapterTable2): Map<String, List<ChapterEntry2>> =
        table.duplicates

    /** 归一化：去首尾空白、内部空白折叠为单空格；标题比对与分组共用同一口径。 */
    internal fun normalize(title: String): String =
        title.trim().replace(Regex("\\s+"), " ")

    /** 标记合并：非法 > 钳制 > 推定 > 正常。 */
    private fun worst(left: Mark2, right: Mark2): Mark2 {
        val rank = mapOf(
            Mark2.PLAIN to 0,
            Mark2.ASSUMED to 1,
            Mark2.CLAMPED to 2,
            Mark2.INVALID to 3,
        )
        return if ((rank[left] ?: 0) >= (rank[right] ?: 0)) left else right
    }
}
