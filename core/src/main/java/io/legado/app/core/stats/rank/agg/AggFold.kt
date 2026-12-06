package io.legado.app.core.stats.rank.agg

import kotlin.math.max

/**
 * 多日读数折叠成书维统计：同日重复取最大不叠加，跨日再累加。
 *
 * 口径：先按书分组；书内再按自然日（readMs 整除日长得日序数）分组。同一天内多条记录只取
 * 该日的字数最大值、时长最大值（不把同日几次读数叠成双倍）；不同日的日最大值再累加进书维
 * 累计。进度取全书最晚一次阅读时刻那条；最后阅读时刻取最大 readMs。
 *
 * 日界偏移由上层在构造 readMs 时处理，本件只做整数整除，不调系统日历、不读默认时区。
 */
object AggFold {

    /**
     * @param records 多日阅读记录；顺序不限，chars ≤ 0 的条目同样忽略。
     * @param dayLengthMs 一日毫秒数，默认 86_400_000L；须 > 0，非正抛 [IllegalArgumentException]。
     */
    fun fold(records: List<BookRead>, dayLengthMs: Long = 86_400_000L): List<BookStat> {
        if (dayLengthMs <= 0L) {
            throw IllegalArgumentException("日长非法：dayLengthMs=$dayLengthMs，须为正数")
        }

        // bookId -> 书内日序最大值表；书名只留首见。
        val byBook = LinkedHashMap<String, BookDay>()
        for (r in records) {
            if (r.chars <= 0) continue
            val book = byBook.getOrPut(r.bookId) { BookDay(r.bookName) }
            val dayIndex = Math.floorDiv(r.readMs, dayLengthMs)
            val day = book.days.getOrPut(dayIndex) { DailyMax() }
            day.chars = max(day.chars, r.chars.coerceAtLeast(0))
            day.ms = max(day.ms, r.durationMs.coerceAtLeast(0L))
            if (r.readMs >= book.latestMs) {
                book.latestMs = r.readMs
                book.latestProgress = r.progress
            }
        }

        return byBook.map { (id, book) ->
            BookStat.create(
                bookId = id,
                bookName = book.bookName,
                totalChars = book.days.values.sumOf { it.chars.toLong() },
                totalMs = book.days.values.sumOf { it.ms },
                lastReadMs = book.latestMs,
                progress = book.latestProgress,
            )
        }
    }

    /** 书内分组：日最大值表 + 最晚阅读时刻 / 进度。 */
    private class BookDay(val bookName: String) {
        val days = HashMap<Long, DailyMax>()
        var latestMs: Long = Long.MIN_VALUE
        var latestProgress: Int = 0
    }

    /** 单日最大值：同日多条只取最大，不叠加。 */
    private class DailyMax {
        var chars: Int = 0
        var ms: Long = 0L
    }
}
