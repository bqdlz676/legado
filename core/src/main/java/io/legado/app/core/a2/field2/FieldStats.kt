package io.legado.app.core.a2.field2

/**
 * 标量场画像只读快照。
 *
 * 为什么用不可变快照：采样与微分在渲染链路里持续累加，直接暴露可变字段会让
 * 上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param sampleCount 有效采样次数
 * @param clampedCount 越界钳位次数
 * @param renormalizedCount 权重重归一化次数
 * @param oneSidedCount 使用单侧差分的网格点数
 * @param invalidCount 非法采样/微分次数
 * @param fieldMax 已记录场值最大值；无有效值为 0
 * @param fieldMin 已记录场值最小值；无有效值为 0
 * @param avgGradientMagnitude 全体网格点梯度模长均值；无梯度为 0
 */
data class FieldStats(
    val sampleCount: Long,
    val clampedCount: Long,
    val renormalizedCount: Long,
    val oneSidedCount: Long,
    val invalidCount: Long,
    val fieldMax: Double,
    val fieldMin: Double,
    val avgGradientMagnitude: Double,
) {

    companion object {
        /** 空基线：计数归零、极值与均值记 0，避免下游对 null 快照拆字段。 */
        val Empty: FieldStats = FieldStats(0, 0, 0, 0, 0, 0.0, 0.0, 0.0)
    }
}

/**
 * 采样/微分事件累加器：就地计数与求均值，[snapshot] 冻结一帧。
 * 本件只做统计，采样口径归 [BilinearSampler]，微分口径归 [FieldGradient]。
 */
class FieldStatsRecorder {

    private var sampleCount = 0L
    private var clampedCount = 0L
    private var renormalizedCount = 0L
    private var oneSidedCount = 0L
    private var invalidCount = 0L
    private var fieldMax = Double.NEGATIVE_INFINITY
    private var fieldMin = Double.POSITIVE_INFINITY
    private var gradMagnitudeSum = 0.0
    private var gradPointCount = 0L

    /** 上报一次采样结果；invalid 采样不计入有效次数，只累计 invalid。 */
    fun recordSample(result: SampleResult) {
        if (result.invalid) {
            invalidCount++
            return
        }
        sampleCount++
        if (result.clamped) clampedCount++
        if (result.renormalized) renormalizedCount++
    }

    /** 上报一整张场：抽取最大/最小值；空场与非有限值不入极值。 */
    fun recordField(field: List<List<Double>>) {
        for (row in field) {
            for (value in row) {
                if (!value.isFinite()) continue
                if (value > fieldMax) fieldMax = value
                if (value < fieldMin) fieldMin = value
            }
        }
    }

    /** 上报一次微分结果：累计单侧点数与梯度模长均值；invalid 微分只计 invalid。 */
    fun recordGradient(result: GradResult) {
        if (result.invalid) {
            invalidCount++
            return
        }
        if (result.oneSided) {
            oneSidedCount += countBorderPoints(result.gradX)
        }
        val rows = result.gradX.size
        for (i in 0 until rows) {
            val xs = result.gradX[i]
            val ys = result.gradY[i]
            for (j in xs.indices) {
                gradMagnitudeSum += FieldGradient.magnitude(xs[j], ys[j])
                gradPointCount++
            }
        }
    }

    /** 边界点数：首末行 + 首末列；内部点中心差分不占单侧名额。 */
    private fun countBorderPoints(gradX: List<List<Double>>): Long {
        val rows = gradX.size
        if (rows == 0) return 0L
        val cols = gradX[0].size
        if (rows == 1 && cols == 1) return 1L
        var count = 0L
        for (i in 0 until rows) {
            for (j in 0 until cols) {
                if (i == 0 || i == rows - 1 || j == 0 || j == cols - 1) count++
            }
        }
        return count
    }

    /** 取只读快照；无有效场值时极值记 0，无梯度时均值记 0，均不除零。 */
    fun snapshot(): FieldStats {
        val hasField = fieldMax.isFinite() && fieldMin.isFinite()
        val avgGrad = if (gradPointCount == 0L) 0.0 else gradMagnitudeSum / gradPointCount
        return FieldStats(
            sampleCount = sampleCount,
            clampedCount = clampedCount,
            renormalizedCount = renormalizedCount,
            oneSidedCount = oneSidedCount,
            invalidCount = invalidCount,
            fieldMax = if (hasField) fieldMax else 0.0,
            fieldMin = if (hasField) fieldMin else 0.0,
            avgGradientMagnitude = avgGrad,
        )
    }
}
