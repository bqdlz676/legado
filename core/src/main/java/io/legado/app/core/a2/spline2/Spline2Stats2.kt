package io.legado.app.core.a2.spline2

/**
 * spline2 统计画像只读快照。
 *
 * @param rounds 取点 / 重采样上报总次数
 * @param sampleCount 累计取点调用次数
 * @param resampleCount 累计产出的重采样点数
 * @param plainCount 正常态次数
 * @param assumedCount 兜底推定态次数
 * @param clampedCount 越界钳制态次数
 * @param invalidCount 非法输入态次数
 */
data class Spline2Stats2(
    val rounds: Long,
    val sampleCount: Long,
    val resampleCount: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Spline2Stats2 = Spline2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：取点回执与重采样回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；平滑与重采样口径归 [Spline2]。实例私有状态，不构成可变全局。
 */
class Spline2Stats2Recorder {

    private var rounds = 0L
    private var sampleCount = 0L
    private var resampleCount = 0L
    private var plainCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L

    /** 上报一条单点取点回执。 */
    fun recordSample(sample: SplineSample2) {
        rounds++
        sampleCount++
        bucket(sample.mark)
    }

    /** 上报一条重采样回执。 */
    fun recordResample(result: Resample2) {
        rounds++
        resampleCount += result.points.size
        bucket(result.mark)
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
    fun snapshot(): Spline2Stats2 =
        Spline2Stats2(
            rounds = rounds,
            sampleCount = sampleCount,
            resampleCount = resampleCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
}
