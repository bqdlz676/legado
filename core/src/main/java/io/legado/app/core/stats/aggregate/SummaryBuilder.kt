package io.legado.app.core.stats.aggregate

import io.legado.app.core.stats.model.DailyBucket
import io.legado.app.core.stats.model.StatsSummary
import kotlin.math.max

/**
 * 日桶列表 → [StatsSummary] 摘要组装器。
 *
 * 汇总口径：总分钟数 / 总字数逐项求和；单日最高分钟数取各日桶最大值（空表为 0）；连续
 * 天数委托 [StreakCounter]；累计书籍数由入参 [books] 给定——日桶只统计当日出现的书号，
 * 跨日去重后的累计册数属上层口径，本件不在这里重算。
 *
 * 纯函数：不读时钟、不查库、不持有会话；同一批日桶反复汇总结论恒定。
 */
object SummaryBuilder {

    /**
     * 组装摘要。
     *
     * @param buckets 日桶列表；顺序不限，内部自行排序后汇总。
     * @param books 累计读过的去重书籍数。
     */
    fun summarize(buckets: List<DailyBucket>, books: Int): StatsSummary {
        val totalMinutes = buckets.sumOf { it.minutes }
        val totalChars = buckets.sumOf { it.chars.toLong() }
        val bestDayMinutes = buckets.maxOfOrNull { it.minutes } ?: 0
        val streakDays = StreakCounter.streak(buckets)
        return StatsSummary(
            totalMinutes = totalMinutes,
            totalChars = totalChars,
            totalBooks = books,
            streakDays = streakDays,
            bestDayMinutes = max(0, bestDayMinutes),
        )
    }
}
