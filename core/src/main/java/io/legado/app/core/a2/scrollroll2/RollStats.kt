package io.legado.app.core.a2.scrollroll2

/**
 * 卷轴批次画像只读快照。
 *
 * 为什么用不可变快照：卷动事件在阅读链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rollCount 卷动事件总数（含非法件，用于分母对账）
 * @param overRolledCount 卷起越过总长次数
 * @param clampedCount 卷起比例越界被钳制次数
 * @param invalidCount 非法件条数（卷轴与轴心两路合计）
 * @param averageVisibleRatio 平均可见比例（可见长 / 卷起前全长）；无事件记 0，不除零
 */
data class RollStats(
    val rollCount: Int,
    val overRolledCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val averageVisibleRatio: Double,
) {

    companion object {
        /** 空基线：计数归零、均值记 0，避免下游对 null 快照拆字段。 */
        val Empty: RollStats = RollStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 卷轴画像装配器：卷起结果与轴心结果各取一口径，拼成一张对账快照。
 *
 * 本层不重算可见比例，只做归拢与均值换算；同一标记不在两层各算一遍，避免口径漂移。
 */
object RollStatsBuilder {

    /**
     * 由卷起清单 [rolls] 与轴心清单 [axes] 生成画像。
     *
     * 可见比例按单卷 可见长 /（可见长 + 已卷长）折算；全长为 0 的卷记 0，不做除零。
     */
    fun build(rolls: List<RollResult>, axes: List<AxisResult>): RollStats {
        val ratios = rolls.map {
            val denom = it.visibleLength + it.rolledLength
            if (denom <= 0) 0.0 else it.visibleLength.toDouble() / denom
        }
        val averageVisibleRatio = if (ratios.isEmpty()) 0.0 else ratios.average()
        return RollStats(
            rollCount = rolls.size,
            overRolledCount = rolls.count { it.overRolled },
            clampedCount = axes.count { it.clamped },
            invalidCount = rolls.count { it.invalid } + axes.count { it.invalid },
            averageVisibleRatio = averageVisibleRatio,
        )
    }
}
