package io.legado.app.core.heatcal.grid

/**
 * 网格统计结果：总天数、有记录天数、最长连续阅读天数、活跃日均值。
 * avgPerActiveDay 仅在活跃日 >0 时有意义，空表回 0f。
 */
data class GridStats(
    val totalDays: Int,
    val activeDays: Int,
    val maxStreak: Int,
    val avgPerActiveDay: Float
)
