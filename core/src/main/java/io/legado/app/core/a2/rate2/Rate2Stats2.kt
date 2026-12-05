package io.legado.app.core.a2.rate2

/**
 * rate2 统计画像只读快照。
 *
 * @param rounds 比率 / 增长上报总次数
 * @param ratioCount 线性比率（环比 / 同比 / 复合）上报条数
 * @param proportionCount 占比归一上报条数
 * @param assumedCount 负基兜底推定态次数
 * @param clampedCount 负项钳制次数（按占比批次计）
 * @param invalidCount 非法输入态次数
 * @param negativePartCount 累计被钳 0 的负分项条数
 */
data class Rate2Stats2(
    val rounds: Long,
    val ratioCount: Long,
    val proportionCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val negativePartCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Rate2Stats2 = Rate2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：比率与占比回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；比率与归一公式归 [Rate2]。
 */
class Rate2Stats2Recorder {

    private var rounds = 0L
    private var ratioCount = 0L
    private var proportionCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var negativePartCount = 0L

    /** 上报一条线性比率 / 复合增长回执。 */
    fun recordRate(result: Rate2Result) {
        rounds++
        ratioCount++
        when (result.mark) {
            Mark2.PLAIN -> Unit
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.INVALID -> invalidCount++
        }
    }

    /** 上报一条占比归一回执，累计被钳负分项条数。 */
    fun recordProportion(prop: Proportion2) {
        rounds++
        proportionCount++
        negativePartCount += prop.parts.count { it < 0.0 }
        when (prop.mark) {
            Mark2.PLAIN -> Unit
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Rate2Stats2 =
        Rate2Stats2(
            rounds = rounds,
            ratioCount = ratioCount,
            proportionCount = proportionCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            negativePartCount = negativePartCount,
        )
}
