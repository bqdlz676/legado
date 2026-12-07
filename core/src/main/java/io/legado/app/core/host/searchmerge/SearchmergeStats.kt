package io.legado.app.core.host.searchmerge

/** 归并计数只读快照：纳入条目数、归并书目数、副本总数、涉及来源数、剔除非法数。 */
data class SearchmergeStats(
    val entries: Long,
    val books: Int,
    val copies: Int,
    val sources: Int,
    val invalid: Int,
) {

    companion object {

        /** 空基线：计数归零，monoid 单位元。 */
        val Empty: SearchmergeStats = SearchmergeStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "entries" to entries.toInt(),
        "books" to books,
        "copies" to copies,
        "sources" to sources,
        "invalid" to invalid,
    )
}

class SearchmergeStatsRecorder {

    private var entries = 0L
    private var books = 0
    private var copies = 0
    private var sources = 0
    private var invalid = 0

    fun recordEvent() {
    }

    fun recordEntries(count: Int) {
        entries += count.toLong()
    }

    fun recordInvalid(count: Int) {
        invalid += count
    }

    fun recordBooks(bookCount: Int, copyCount: Int, sourceCount: Int) {
        books = bookCount
        copies = copyCount
        sources = sourceCount
    }

    fun snapshot(): SearchmergeStats = SearchmergeStats(
        entries,
        books,
        copies,
        sources,
        invalid,
    )
}
