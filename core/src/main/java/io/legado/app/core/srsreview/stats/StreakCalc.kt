package io.legado.app.core.srsreview.stats

/**
 * 连续天数计算：按固定 86_400_000L 划自然日，从今天往前数连续有记录的天数。
 * 纯函数：nowMs 外部传入，不读系统时钟；时间线可乱序、可重复。
 */
object StreakCalc {

    private const val DAY_MS: Long = 86_400_000L // 固定一天毫秒数：不依赖日历 API，跨时区也按固定日界

    /**
     * @param timestamps 历史复习时间戳列表（毫秒），可乱序、可重复、可含未来时间
     * @param nowMs      当前时间戳（毫秒），外部传入
     * @return 从今天起向前连续有记录的天数；今天没记录则从昨天起算；遇到断档即停
     */
    fun streak(timestamps: List<Long>, nowMs: Long): Int {
        if (timestamps.isEmpty()) return 0 // 空时间线：无连续天数，直接兜底
        // 归一成天序号：整除固定日长；用集合去重，重复记录不影响计数
        val todayDay = nowMs / DAY_MS
        val daysWithRecord = timestamps.map { it / DAY_MS }.toHashSet()

        var streak = 0
        var cursor = todayDay
        // 今天无记录时先回退一天再开始数：避免把「今日尚未复习」误判成断档
        if (!daysWithRecord.contains(cursor)) cursor -= 1

        while (daysWithRecord.contains(cursor)) {
            streak++
            cursor -= 1
        }
        return streak
    }
}
