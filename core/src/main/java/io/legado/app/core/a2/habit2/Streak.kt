package io.legado.app.core.a2.habit2

/**
 * 一日阅读活动：自然日序号 + 当日阅读分钟数。
 *
 * @param epochDay 自然日序号（向下取整的日界序号，与时钟时区无关）
 * @param minutes 当日阅读分钟数；同日多条活动在汇总时合并
 */
data class DayActivity(
    val epochDay: Long,
    val minutes: Long,
)

/**
 * 连续阅读天数结果：当前连续、最长连续、断档次数与活动日基数。
 *
 * @param currentStreak 截至最后一条活动的连续天数
 * @param longestStreak 全程最长连续天数
 * @param brokenCount 因断档超阈值清零的次数
 * @param activeDays 有阅读的不同天数
 * @param totalMinutes 全部活动日阅读分钟合计
 */
data class StreakResult(
    val currentStreak: Int,
    val longestStreak: Int,
    val brokenCount: Int,
    val activeDays: Int,
    val totalMinutes: Long,
)

/**
 * 连续天数计算器：按自然日相邻关系串连续段，断档超阈值即清零重计。
 *
 * 同日多次上报只算一天：连续段的粒度是自然日，同日重复记录不拉长连续天数；
 * 分钟数合并到当日，供日均口径使用。
 */
object Streak {

    /**
     * 默认断档容忍天数：漏 1 天以内仍算连续，连续缺席 2 天及以上判断档。
     *
     * 为什么取 1：习惯养成口径里偶发单日中断通常不视为习惯已断，连续两天
     * 缺席才说明节奏断开；阈值外露为常量，上层按严口径（漏一天即断）可传 0。
     */
    const val DEFAULT_GAP_THRESHOLD_DAYS: Long = 1

    /**
     * 计算连续天数。
     *
     * 口径：
     * 1. 同日多条活动合并为一天，分钟数累加；
     * 2. 按自然日序号升序遍历，相邻两天的缺席天数 = 日序差 − 1；
     * 3. 缺席天数 > [gapThreshold] → 断档标 broken，连续段从 1 重计；
     * 4. 空清单返回全零基线，不除零、不抛错。
     */
    fun compute(
        activities: List<DayActivity>,
        gapThreshold: Long = DEFAULT_GAP_THRESHOLD_DAYS,
    ): StreakResult {
        if (activities.isEmpty()) {
            return StreakResult(0, 0, 0, 0, 0)
        }

        val byDay = LinkedHashMap<Long, Long>()
        for (activity in activities) {
            byDay[activity.epochDay] = byDay.getOrDefault(activity.epochDay, 0) + activity.minutes
        }
        val days = byDay.keys.sorted()

        var current = 1
        var longest = 1
        var broken = 0
        var prev = days.first()
        for (day in days.drop(1)) {
            val missed = day - prev - 1
            if (missed > gapThreshold) {
                broken++
                current = 1
            } else {
                current++
            }
            if (current > longest) longest = current
            prev = day
        }

        return StreakResult(
            currentStreak = current,
            longestStreak = longest,
            brokenCount = broken,
            activeDays = days.size,
            totalMinutes = byDay.values.sum(),
        )
    }
}
