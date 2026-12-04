package io.legado.app.core.a2.perf2

/**
 * 帧性能计数只读快照：帧数、掉帧数、降级次数、稀疏样本数、三档分位与平均帧耗时。
 *
 * 为什么分位用可空类型：样本不足阈值时不外推，分位留 null，
 * 上层必须显式处理「数据不够」这条路，不能拿到一个拍脑袋的数字去调渲染参数。
 */
data class PerfStats(
    val frames: Long,
    val dropped: Long,
    val degrade: Long,
    val sparse: Long,
    val p50: Double?,
    val p90: Double?,
    val p99: Double?,
    val avgMs: Double,
) {

    companion object {
        /** 空基线：计数归零、分位全 null，避免下游对 null 快照拆字段。 */
        val Empty: PerfStats = PerfStats(0, 0, 0, 0, null, null, null, 0.0)
    }

    /** 掉帧占比：无样本时记 0，不除零；上层据此判断预算是否定得过宽。 */
    val droppedRatio: Double
        get() = if (frames == 0L) 0.0 else dropped.toDouble() / frames
}
