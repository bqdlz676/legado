package io.legado.app.core.a2.trend2

/**
 * trend2 统计画像只读快照。
 *
 * @param rounds 拟合 / 滑动窗口上报总次数
 * @param sampleCount 累计参与拟合的样本条数
 * @param forecastStepCount 累计外推步数
 * @param plainCount 正常拟合计次
 * @param assumedCount 样本不足兜底推定态次数
 * @param clampedCount 越界钳制态次数
 * @param invalidCount 非法输入态次数
 */
data class Trend2Stats2(
    val rounds: Long,
    val sampleCount: Long,
    val forecastStepCount: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Trend2Stats2 = Trend2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：趋势回执与滑动窗口回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；拟合与外推口径归 [Trend2]。
 */
class Trend2Stats2Recorder {

    private var rounds = 0L
    private var sampleCount = 0L
    private var forecastStepCount = 0L
    private var plainCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L

    /** 上报一条趋势拟合 / 外推回执。 */
    fun recordTrend(result: Trend2Result) {
        rounds++
        sampleCount += result.sampleCount
        forecastStepCount += result.forecast.size
        bucket(result.mark)
    }

    /** 上报一条滑动窗口回执。 */
    fun recordWindow(window: TrendWindow2) {
        rounds++
        bucket(window.mark)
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
    fun snapshot(): Trend2Stats2 =
        Trend2Stats2(
            rounds = rounds,
            sampleCount = sampleCount,
            forecastStepCount = forecastStepCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
}
