package io.legado.app.core.a2.budget2

/**
 * 预算计数只读快照：估算次数、淘汰条数、未知类型条数、非法配置次数、估算总字节。
 *
 * 为什么用不可变快照：计数在估算与淘汰两条支路里持续累加，直接暴露可变字段
 * 会让上层读到半更新状态；取快照冻结一帧，平均条目体积基于同一帧数字对账。
 */
data class BudgetStats(
    val estimates: Long,
    val trimmed: Long,
    val unknown: Long,
    val invalid: Long,
    val totalBytes: Long,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: BudgetStats = BudgetStats(0, 0, 0, 0, 0)
    }

    /**
     * 平均条目体积（字节）。
     * 分母只取估算次数：淘汰是旁路事件，混进分母会把平均体积算小；
     * 上层要看的是「估一条平均多大」，据此定条目上限档位。
     */
    val avgEntryBytes: Double
        get() = if (estimates == 0L) 0.0 else totalBytes.toDouble() / estimates

    /** 未知类型占比：上层据此判断估算口径是否被引用类型拖偏、要不要补实测。 */
    val unknownRatio: Double
        get() = if (estimates == 0L) 0.0 else unknown.toDouble() / estimates
}
