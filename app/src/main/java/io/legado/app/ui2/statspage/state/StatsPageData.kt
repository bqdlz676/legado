package io.legado.app.ui2.statspage.state

/**
 * 单日阅读点。纯 Kotlin 数据类，零 Compose 依赖，可在纯 JVM 单测里计算。
 *
 * @property dayIndex 相对锚点日的整数日序：0 = 锚点日，负 / 越界日序由切片层剔除。
 * @property minutes 当日阅读分钟；负值在汇总口径里按 0 计，不抛异常。
 */
data class DayPoint(
    val dayIndex: Int,
    val minutes: Int,
)

/**
 * 统计页就绪态数据。渲染层只读本件，不回写；序列缺日由上层补齐，本件只做兜底计算。
 *
 * @property totalMinutes 累计阅读分钟（当前区间内）。
 * @property totalDays 活跃天数：分钟 >0 的日数。
 * @property streak 当前连续活跃天数；历史最长连续段属内核口径，本件只透传结果。
 * @property daily 逐日序列，按 dayIndex 升序为佳，允许空表。
 * @property milestones 里程碑条目文案；空表表示尚未达成任何里程碑。
 */
data class StatsPageData(
    val totalMinutes: Int,
    val totalDays: Int,
    val streak: Int,
    val daily: List<DayPoint>,
    val milestones: List<String>,
) {

    /**
     * 序列内单日最大分钟，负值按 0 计。
     * 空表返回 1（而非 0）：热度分箱与折线高度以此为分母，返回 0 会触发除零，兜底恒为 1。
     */
    fun maxMinutes(): Int = daily.maxOfOrNull { it.minutes.coerceAtLeast(0) } ?: 1

    /**
     * 活跃日平均分钟（仅统计分钟 >0 的日）。空表或无活跃日返回 0f，不除零。
     * 口径备注：跨全量日历日的日均属上层汇总口径，本件只给活跃日均。
     */
    fun average(): Float {
        if (daily.isEmpty()) return 0f
        val active = daily.filter { it.minutes > 0 }
        if (active.isEmpty()) return 0f
        val sum = active.sumOf { it.minutes.coerceAtLeast(0) }
        return sum.toFloat() / active.size
    }
}
