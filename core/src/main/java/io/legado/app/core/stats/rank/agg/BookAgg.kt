package io.legado.app.core.stats.rank.agg

/**
 * 逐次读数按书累加器：同书合并、未知书建条、读数非正忽略。
 *
 * 合并口径：以 [BookRead.bookId] 为键；已存在的书把本次字数累进累计读数、时长累进累计时长，
 * 最后阅读时刻取较晚者，进度取最晚一次那条；书名快照只留第一次见到的，后续同书上报不覆盖。
 * `chars <= 0` 的条目整条忽略，不建条、不在此留痕（异常留痕归 [AggGuard]）。
 *
 * 纯度：不读时钟、不碰 IO、不打日志、不引随机；内部可变映射不外露，出口重新组装为新列表。
 */
class BookAgg {

    /** 入表先后保序；排序归 order 层，本件不排。 */
    private val byBook = LinkedHashMap<String, Acc>()

    /**
     * 上报一条阅读记录；chars 非正直接忽略。
     */
    fun add(record: BookRead) {
        if (record.chars <= 0) return
        val acc = byBook.getOrPut(record.bookId) { Acc(record.bookName) }
        acc.totalChars += record.chars.coerceAtLeast(0)
        acc.totalMs += record.durationMs.coerceAtLeast(0L)
        if (record.readMs >= acc.lastReadMs) {
            acc.lastReadMs = record.readMs
            acc.progress = record.progress
        }
    }

    /**
     * 出口书维统计；按入表先后排列，不排序。
     */
    fun stats(): List<BookStat> = byBook.map { (id, acc) ->
        BookStat.create(
            bookId = id,
            bookName = acc.bookName,
            totalChars = acc.totalChars,
            totalMs = acc.totalMs,
            lastReadMs = acc.lastReadMs,
            progress = acc.progress,
        )
    }

    /**
     * 单书快照；未建条返 null。出口为新对象，内部累加器不外露。
     */
    fun get(bookId: String): BookStat? = byBook[bookId]?.let {
        BookStat.create(
            bookId = bookId,
            bookName = it.bookName,
            totalChars = it.totalChars,
            totalMs = it.totalMs,
            lastReadMs = it.lastReadMs,
            progress = it.progress,
        )
    }

    /** 单书内部累加器；首见书名固定，不被后续上报覆盖。 */
    private class Acc(val bookName: String) {
        var totalChars: Long = 0L
        var totalMs: Long = 0L
        var lastReadMs: Long = Long.MIN_VALUE
        var progress: Int = 0
    }
}
