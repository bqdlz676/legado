package io.legado.app.core.stats.aggregate

import io.legado.app.core.stats.model.DailyBucket
import io.legado.app.core.stats.model.ReadingSpan
import kotlin.math.max
import kotlin.math.min

/**
 * 日桶归并：把阅读区间按自然日切片汇总成 [DailyBucket] 列表。
 *
 * 为什么跨天按毫秒切片：一条区间可能跨过零点（深夜读到凌晨），整段计入单一会把某天的
 * 分钟数与打卡串算虚。切片口径是先把区间落到所跨的每个日界 `[dayIndex * dayLengthMs,
 * (dayIndex + 1) * dayLengthMs)` 内取交，再把交段毫秒累加进当日；字数按毫秒比例分摊，
 * 零头字数留给最后一段，避免整段字数记到首日。
 *
 * 日序由毫秒整除日长得来，纯算术；不调系统日历、不读默认时区，日界偏移由上层在构造
 * 毫秒时刻时处理。出口按 [DailyBucket.dayIndex] 升序；当日无阅读则不出现该日桶（补零由
 * 图表序列层负责）。
 */
object DailyRollup {

    /** 一分钟毫秒数：日桶分钟数由此折算。 */
    private const val MINUTE_MS: Long = 60_000L

    /**
     * 区间列表 → 日桶列表。
     *
     * @param spans 阅读区间；顺序不限，出口日桶一律升序。
     * @param dayLengthMs 一日毫秒数，默认 86_400_000L；须 > 0。
     * @throws IllegalArgumentException [dayLengthMs] 非正时抛出。
     */
    fun rollup(
        spans: List<ReadingSpan>,
        dayLengthMs: Long = 86_400_000L,
    ): List<DailyBucket> {
        if (dayLengthMs <= 0L) {
            throw IllegalArgumentException("日长非法：dayLengthMs=$dayLengthMs，须为正数")
        }
        val byDay = HashMap<Int, DayAcc>()
        for (span in spans) {
            val duration = span.durationMs
            if (duration <= 0L) continue
            val startDay = Math.floorDiv(span.startMs, dayLengthMs)
            val endDay = Math.floorDiv(span.endMs, dayLengthMs)
            var charsLeft = span.chars.coerceAtLeast(0)
            var day = startDay
            while (day <= endDay) {
                val dayStart = day * dayLengthMs
                val dayEnd = dayStart + dayLengthMs
                val portionStart = max(span.startMs, dayStart)
                val portionEnd = min(span.endMs, dayEnd)
                val portionMs = portionEnd - portionStart
                if (portionMs > 0L) {
                    // 除最后一段外按毫秒比例取整；最后一段拿走剩余字数，保证字数守恒。
                    val share = if (day == endDay) {
                        charsLeft
                    } else {
                        (span.chars.coerceAtLeast(0).toLong() * portionMs / duration).toInt()
                    }
                    charsLeft -= share
                    val dayIndex = day.toInt()
                    val acc = byDay.getOrPut(dayIndex) { DayAcc() }
                    acc.minutesMs += portionMs
                    acc.chars += share
                    acc.books.add(span.bookId)
                }
                day++
            }
        }
        return byDay.entries.sortedBy { it.key }.map { (day, acc) ->
            DailyBucket(
                dayIndex = day,
                minutes = (acc.minutesMs / MINUTE_MS).toInt(),
                chars = acc.chars,
                books = acc.books.size,
            )
        }
    }

    /** 单日累加器：毫秒先累加，出口再折算分钟；书号按集合去重。 */
    private class DayAcc {
        var minutesMs: Long = 0L
        var chars: Int = 0
        val books: HashSet<String> = HashSet()
    }
}
