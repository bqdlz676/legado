package io.legado.app.core.a2.stat2

/**
 * 阅读统计画像只读快照：会话数、split/emptyRange/clamped 计数、总时长与日均。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param sessionCount 有效上报会话数
 * @param splitCount 跨零点会话数
 * @param emptyRangeCount 空区间聚合次数
 * @param clampedCount 超长区间被钳制次数
 * @param totalDurationMillis 有效会话净时长合计
 * @param avgDurationPerDay 日均时长（总时长 / 有阅读的不同天数）；无活动日为 0
 */
data class StatStats(
    val sessionCount: Long,
    val splitCount: Long,
    val emptyRangeCount: Long,
    val clampedCount: Long,
    val totalDurationMillis: Long,
    val avgDurationPerDay: Double,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: StatStats = StatStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：会话与聚合边界事件就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，会话判定与聚合归桶分别归 [Session]、[SessionAggregate]。
 */
class StatStatsRecorder {

    private var sessionCount = 0L
    private var splitCount = 0L
    private var emptyRangeCount = 0L
    private var clampedCount = 0L
    private var totalDurationMillis = 0L
    private val activeDays = HashSet<Long>()

    /**
     * 上报一次会话。
     *
     * invalid 会话不计入会话数与时长，也不占活动日——脏数据不进画像；
     * split 标记单独累计，便于识别跨天阅读习惯。
     */
    fun record(session: Session) {
        if (session.invalid) return
        sessionCount++
        if (session.split) splitCount++
        totalDurationMillis += session.durationMillis
        activeDays.add(Session.epochDay(session.startMillis))
    }

    /** 上报一次空区间聚合事件。 */
    fun recordEmptyRange() { emptyRangeCount++ }

    /** 上报一次超长区间被钳制事件。 */
    fun recordClamped() { clampedCount++ }

    /** 取当前计数只读快照；日均按有阅读的不同天数摊，无活动日返 0 不除零。 */
    fun snapshot(): StatStats {
        val avg = if (activeDays.isEmpty()) 0.0 else totalDurationMillis.toDouble() / activeDays.size
        return StatStats(
            sessionCount = sessionCount,
            splitCount = splitCount,
            emptyRangeCount = emptyRangeCount,
            clampedCount = clampedCount,
            totalDurationMillis = totalDurationMillis,
            avgDurationPerDay = avg,
        )
    }
}
