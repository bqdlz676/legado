package io.legado.app.core.a2.interp2

/**
 * interp2 统计画像只读快照。
 *
 * @param rounds 插值 / 拟合上报总次数
 * @param sampleCount 累计参与拟合的样本条数
 * @param plainCount 正常态次数
 * @param assumedCount 兜底推定态次数
 * @param clampedCount 越界钳制态次数
 * @param invalidCount 非法输入态次数
 */
data class Interp2Stats2(
    val rounds: Long,
    val sampleCount: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Interp2Stats2 = Interp2Stats2(0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：插值回执与拟合回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；插值与拟合口径归 [Interp2]。实例私有状态，不构成可变全局。
 */
class Interp2Stats2Recorder {

    private var rounds = 0L
    private var sampleCount = 0L
    private var plainCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L

    /** 上报一条单点插值 / 拟合求值回执。 */
    fun recordSample(sample: InterpSample2) {
        rounds++
        bucket(sample.mark)
    }

    /** 上报一条最小二乘拟合回执。 */
    fun recordFit(fit: FitLine2) {
        rounds++
        sampleCount += fit.sampleCount
        bucket(fit.mark)
    }

    private fun bucket(mark: Mark2) {
        when (mark) {
            Mark2.PLAIN -> plainCount++
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Interp2Stats2 =
        Interp2Stats2(
            rounds = rounds,
            sampleCount = sampleCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
}
