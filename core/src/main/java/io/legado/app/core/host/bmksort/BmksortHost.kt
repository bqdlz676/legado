package io.legado.app.core.host.bmksort

/**
 * 书签规范排序宿主。
 * 为什么单独成类：拖拽列表与目录侧栏都要同一套顺序口径，放在一处避免两处实现漂移。
 * 适用条件：入参是内存中的书签快照，不做 IO，不做持久化。
 */
class BmksortHost {

    fun sort(entries: List<BmksortEntry>): BmksortResult {
        if (entries.isEmpty()) {
            return BmksortResult.Empty(KEY_EMPTY)
        }
        // 非法位置一律拒绝，不猜用户意图：负章节或负偏移若被夹紧会静默改变书签语义。
        for (e in entries) {
            if (e.id < 0 || e.chapter < 0 || e.offset < 0) {
                return BmksortResult.Failed(CODE_ILLEGAL, KEY_ILLEGAL)
            }
        }
        if (entries.size > MAX_ENTRIES) {
            val head = entries.subList(0, MAX_ENTRIES)
            return BmksortResult.Degraded(sortedIds(head), entries.size - MAX_ENTRIES)
        }
        // 同一 (chapter, offset) 只保留首次出现的条目，后续的 id 记为重复：
        // 若按 id 过滤会连首个一起删掉，所以必须按位置键判断。
        val seenKeys = mutableSetOf<Long>()
        val kept = mutableListOf<BmksortEntry>()
        val duplicates = mutableListOf<Int>()
        for (e in entries) {
            if (seenKeys.add(keyOf(e))) kept.add(e) else duplicates.add(e.id)
        }
        duplicates.sort()
        val sorted = kept.sortedWith(ORDER)
        val order = sorted.map { it.id }
        val original = kept.map { it.id }
        var moved = 0
        for (i in original.indices) {
            if (original[i] != order[i]) moved += 1
        }
        return BmksortResult.Ready(
            order = order,
            duplicates = duplicates,
            wasUnsorted = moved > 0,
            moved = moved
        )
    }

    /** 位置键：章节与偏移打包成一个 Long，避免新建对象。 */
    private fun keyOf(e: BmksortEntry): Long = e.chapter.toLong() * 1000000L + e.offset.toLong()

    private fun sortedIds(entries: List<BmksortEntry>): List<Int> =
        entries.sortedWith(ORDER).map { it.id }

    /**
     * 分页切片：书签多到几百条时侧栏只渲染一屏，切片口径必须与排序一致。
     * page 从 0 起；越界页给空列表而不是异常，空态由统计层判。
     */
    fun slice(entries: List<BmksortEntry>, page: Int, pageSize: Int): List<Int> {
        if (pageSize <= 0 || pageSize > MAX_PAGE_SIZE || page < 0 || entries.isEmpty()) return emptyList()
        val sorted = entries.sortedWith(ORDER).map { it.id }
        val start = page.toLong() * pageSize.toLong()
        if (start >= sorted.size) return emptyList()
        val from = start.toInt()
        val to = if (from + pageSize > sorted.size) sorted.size else from + pageSize
        return sorted.subList(from, to)
    }

    /** 总页数，向上取整；pageSize 非法给 0 页，避免除零。 */
    fun pageCount(entries: List<BmksortEntry>, pageSize: Int): Int {
        if (pageSize <= 0 || pageSize > MAX_PAGE_SIZE || entries.isEmpty()) return 0
        return (entries.size + pageSize - 1) / pageSize
    }

    companion object {
        const val MAX_ENTRIES = 200
        const val MAX_PAGE_SIZE = 500
        const val CODE_ILLEGAL = 1
        const val KEY_EMPTY = "bmk.sort.empty"
        const val KEY_ILLEGAL = "bmk.sort.illegal"

        /** 章节升序、偏移升序、id 升序，三级稳定比较。 */
        val ORDER: Comparator<BmksortEntry> = Comparator { a, b ->
            when {
                a.chapter != b.chapter -> a.chapter - b.chapter
                a.offset != b.offset -> a.offset - b.offset
                else -> a.id - b.id
            }
        }
    }
}
