package io.legado.app.core.a2.batch2

/**
 * 调度计数只读快照：排程轮次、批次数、已排入条目、截尾条目、非法轮次、环路条数、未解析依赖。
 *
 * 为什么用不可变快照：分批与拓扑两条支路持续累加计数，暴露可变字段会让上层读到
 * 半更新状态；冻结一帧后，占比与对账基于同一组数字。
 */
data class SchedulingStats(
    val runs: Long,
    val batches: Long,
    val placed: Long,
    val dropped: Long,
    val invalid: Long,
    val cycles: Long,
    val unresolved: Long,
) {

    companion object {
        /** 空基线：七项归零，避免下游对 null 快照拆字段。 */
        val Empty: SchedulingStats = SchedulingStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 已处理条目口径：排入与截尾之和，供对账入集总量是否守恒。 */
    val accountedEntries: Long
        get() = placed + dropped

    /** 截尾占比：分母取已处理条目，空基线归 0，不除零。 */
    val droppedRatio: Double
        get() = if (accountedEntries == 0L) 0.0 else dropped.toDouble() / accountedEntries

    /** 非法轮次占比：分母取排程轮次，空基线归 0。 */
    val invalidRatio: Double
        get() = if (runs == 0L) 0.0 else invalid.toDouble() / runs

    /** 环路密度：每批平均挂着多少拆环条目，上层据此判断依赖图是否需要解耦。 */
    val cyclePerBatch: Double
        get() = if (batches == 0L) 0.0 else cycles.toDouble() / batches
}
