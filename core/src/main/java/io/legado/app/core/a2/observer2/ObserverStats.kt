package io.legado.app.core.a2.observer2

/**
 * 观测侧计数只读快照：窗口数、兜底次数、夹回次数、非法次数、累计偏离幅度。
 *
 * 为什么用不可变快照：计数在内核与门面两条支路持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照冻结一帧，占比与均值基于同一帧数字对账。
 */
data class ObserverStats(
    val windows: Long,
    val assumed: Long,
    val clamped: Long,
    val invalid: Long,
    val totalDeviation: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: ObserverStats = ObserverStats(0, 0, 0, 0, 0.0)
    }

    /** 已裁决总次数：内核窗口数与门面痕迹数分别入账，总口径取两者之和。 */
    val totalRuns: Long
        get() = windows + assumed + clamped + invalid

    /** 非法占比：分母为总裁决次数，空基线归 0，不除零。 */
    val invalidRatio: Double
        get() = if (totalRuns == 0L) 0.0 else invalid.toDouble() / totalRuns

    /** 兜底占比：上层据此判断观测窗口配置是否长期样本不足。 */
    val assumedRatio: Double
        get() = if (totalRuns == 0L) 0.0 else assumed.toDouble() / totalRuns

    /** 平均偏离幅度：按窗口数作分母；兜底与非法窗口不进偏离均值。 */
    val avgDeviation: Double
        get() = if (windows == 0L) 0.0 else totalDeviation / windows
}
