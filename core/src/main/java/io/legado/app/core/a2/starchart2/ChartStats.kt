package io.legado.app.core.a2.starchart2

/**
 * 星图画像只读快照：投影次数、星官数、degenerate/shared/clamped/invalid 计数与平均成员数。
 *
 * 为什么用不可变快照：计数在投影与连星链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param projectionCount 投影回执次数
 * @param asterismCount 入账星官数
 * @param degenerateCount 成员不足 2 未连星的星官数
 * @param sharedCount 共星留痕条数
 * @param clampedCount 赤纬越界被钳制次数
 * @param invalidCount 非法投影次数
 * @param avgMembers 平均星官成员数；无星官时为 0，不除零
 */
data class ChartStats(
    val projectionCount: Long,
    val asterismCount: Long,
    val degenerateCount: Long,
    val sharedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val avgMembers: Double,
) {

    /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
    companion object {
        val Empty: ChartStats = ChartStats(0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：投影、星官、共星事件就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，投影判定归 [Projection]，连星判定归 [Link]。
 */
class ChartStatsRecorder {

    private var projectionCount = 0L
    private var asterismCount = 0L
    private var degenerateCount = 0L
    private var sharedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var totalMembers = 0L

    /** 上报一次投影回执；clamped / invalid 标记按回执分别归集。 */
    fun recordProjection(clamped: Boolean, invalid: Boolean) {
        projectionCount++
        if (clamped) clampedCount++
        if (invalid) invalidCount++
    }

    /** 上报一个星官；成员数只计非负值，degenerate 单独累计。 */
    fun recordAsterism(memberCount: Int, degenerate: Boolean) {
        asterismCount++
        totalMembers += memberCount.coerceAtLeast(0)
        if (degenerate) degenerateCount++
    }

    /** 上报一条共星留痕。 */
    fun recordShared() {
        sharedCount++
    }

    /** 取当前计数只读快照；平均成员数按入账星官摊，无星官返 0 不除零。 */
    fun snapshot(): ChartStats {
        val avg = if (asterismCount == 0L) 0.0 else totalMembers.toDouble() / asterismCount
        return ChartStats(
            projectionCount = projectionCount,
            asterismCount = asterismCount,
            degenerateCount = degenerateCount,
            sharedCount = sharedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            avgMembers = avg,
        )
    }
}
