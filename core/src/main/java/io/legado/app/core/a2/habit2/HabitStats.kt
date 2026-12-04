package io.legado.app.core.a2.habit2

/**
 * 习惯画像只读快照：连续天数、趋势边界计数、日均时长。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param currentStreak 当前连续阅读天数
 * @param longestStreak 全程最长连续天数
 * @param brokenCount 断档超阈值清零次数
 * @param sparseCount 趋势样本不足未判方向的次数
 * @param invalidCount 趋势窗口参数非法的次数
 * @param avgMinutesPerActiveDay 日均时长 = 总分钟 / 有阅读天数；无活动日记 0
 */
data class HabitStats(
    val currentStreak: Int,
    val longestStreak: Int,
    val brokenCount: Int,
    val sparseCount: Int,
    val invalidCount: Int,
    val avgMinutesPerActiveDay: Double,
) {

    companion object {
        /** 空基线：计数归零、日均记 0，避免下游对 null 快照拆字段。 */
        val Empty: HabitStats = HabitStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 习惯画像装配器：连续段结果与多轮趋势判定结果归拢成一张对账快照。
 *
 * 连续口径归 [Streak]，趋势口径归 [Trend]；本层不重判规则，只做计数归拢与
 * 日均换算，避免同一标记在两层各算一遍出现口径漂移。
 */
object HabitStatsBuilder {

    /**
     * 由连续段结果 [streak] 与趋势判定清单 [trends] 生成画像。
     *
     * 稀疏与非法计数遍历趋势结果累计；日均按有阅读的不同天数摊，无活动日记 0。
     */
    fun build(streak: StreakResult, trends: List<TrendResult>): HabitStats {
        val sparseCount = trends.count { it.sparse }
        val invalidCount = trends.count { it.invalid }
        val avg = if (streak.activeDays == 0) {
            0.0
        } else {
            streak.totalMinutes.toDouble() / streak.activeDays
        }
        return HabitStats(
            currentStreak = streak.currentStreak,
            longestStreak = streak.longestStreak,
            brokenCount = streak.brokenCount,
            sparseCount = sparseCount,
            invalidCount = invalidCount,
            avgMinutesPerActiveDay = avg,
        )
    }
}
