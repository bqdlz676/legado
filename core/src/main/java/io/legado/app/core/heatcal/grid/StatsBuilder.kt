package io.legado.app.core.heatcal.grid

/**
 * 统计构建：从网格单元汇总总天数、活跃天数、最长连续与活跃日均值。
 */
object StatsBuilder {

    /**
     * 空表全 0，均值回 0f（除零保护）。
     * 连续天数按 dayIndex 相邻判定：相邻两天 dayIndex 差 1 才算同一连续段；
     * 活跃定义为 count>0；cells 未排序时先按 dayIndex 排序再扫连续段。
     */
    fun build(cells: List<HeatCell>): GridStats {
        // 空表直接归零，避免后续除零或空迭代。
        if (cells.isEmpty()) {
            return GridStats(0, 0, 0, 0f)
        }
        // 先按日序排序，保证相邻判定不受入参顺序影响。
        val ordered = cells.sortedBy { it.dayIndex }
        var activeDays = 0
        var streak = 0
        var maxStreak = 0
        var activeSum = 0L
        var prev: Long? = null

        for (cell in ordered) {
            if (cell.count > 0) {
                activeDays += 1
                activeSum += cell.count
                val p = prev
                // 与前一天相邻则连续段 +1，否则另起一段；前一天缺失时从 1 开始。
                streak = if (p != null && cell.dayIndex == p + 1) streak + 1 else 1
                if (streak > maxStreak) maxStreak = streak
            } else {
                // 非活跃日打断连续段。
                streak = 0
            }
            prev = cell.dayIndex
        }

        // 均值只按活跃日摊；活跃日为 0 时回 0f，杜绝除零得到 NaN/∞。
        val avg = if (activeDays > 0) activeSum.toFloat() / activeDays else 0f
        return GridStats(
            totalDays = ordered.size,
            activeDays = activeDays,
            maxStreak = maxStreak,
            avgPerActiveDay = avg
        )
    }
}
