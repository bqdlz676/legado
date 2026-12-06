package io.legado.app.core.stats.aggregate

import io.legado.app.core.stats.model.DailyBucket
import kotlin.math.max

/**
 * 连续阅读天数计数器。
 *
 * 口径：日桶按 [DailyBucket.dayIndex] 升序后逐段扫描；当日分钟数 > 0 记为活跃，相邻日序
 * 差恰为 1 才算相接，分钟数为 0 或出现缺日都把当前串打断。返回历史最长连续活跃天数——
 * 里程碑「连读」奖励的是累计达成过的最长段；「截至今天的当前连续段」需要现在时刻锚点，
 * 属上层带 nowMs 的口径，本件不读系统钟，不出当前段。
 *
 * 空表返回 0；表内全是零分钟桶也返回 0，不凭书数或字数反推活跃。
 */
object StreakCounter {

    /**
     * 计算最长连续阅读天数。
     */
    fun streak(buckets: List<DailyBucket>): Int {
        if (buckets.isEmpty()) return 0
        val sorted = buckets.sortedBy { it.dayIndex }
        var best = 0
        var run = 0
        var prevDay: Int? = null
        for (bucket in sorted) {
            val active = bucket.minutes > 0
            val adjacent = prevDay != null && bucket.dayIndex == prevDay!! + 1
            run = when {
                active && adjacent -> run + 1
                active -> 1
                else -> 0
            }
            prevDay = bucket.dayIndex
            best = max(best, run)
        }
        return best
    }
}
