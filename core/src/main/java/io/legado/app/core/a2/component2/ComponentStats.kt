package io.legado.app.core.a2.component2

/**
 * 组件参数计数只读快照：推导次数、兜底次数、夹回次数、非法次数、累计圆角值。
 *
 * 为什么用不可变快照：推导与对齐两条支路持续累加计数，暴露可变字段会让上层读到
 * 半更新状态；冻结一帧后，圆角均值与占比基于同一组数字对账。
 */
data class ComponentStats(
    val derived: Long,
    val assumed: Long,
    val clamped: Long,
    val invalid: Long,
    val totalRadius: Int,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: ComponentStats = ComponentStats(0, 0, 0, 0, 0)
    }

    /** 已处理总次数：四路出口之和，供对账调用总量。 */
    val totalRuns: Long
        get() = derived + assumed + clamped + invalid

    /** 非法占比：分母取总次数，空基线归 0，不除零。 */
    val invalidRatio: Double
        get() = if (totalRuns == 0L) 0.0 else invalid.toDouble() / totalRuns

    /** 兜底占比：上层据此判断角色标注覆盖率是否不足。 */
    val assumedRatio: Double
        get() = if (totalRuns == 0L) 0.0 else assumed.toDouble() / totalRuns

    /** 平均圆角：按推导次数作分母；兜底与非法出口不进圆角均值。 */
    val avgRadius: Double
        get() = if (derived == 0L) 0.0 else totalRadius.toDouble() / derived
}
