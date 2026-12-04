package io.legado.app.core.a2.render2

/**
 * 绘制参数画像只读快照。
 *
 * @param derivationCount 累计参数推导套数
 * @param assumedCount 记 Assumed 的套数（干净路径）
 * @param clampedCount 记 Clamped 的套数（边界夹取）
 * @param invalidCount 记 Invalid 的套数（退化输入）
 * @param avgLineWidth 已推导线宽的算术平均；无记录为 0，不除零
 * @param minSampleStep 出现过的最小采样步长；无记录为 0
 */
data class RenderStats(
    val derivationCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val avgLineWidth: Double,
    val minSampleStep: Double,
) {
    /** 退化套数合计：被夹取与判非法的参数套数之和。 */
    val degradedCount: Long get() = clampedCount + invalidCount

    /** 干净套数占比：Assumed / 推导总数；无记录为 0，不除零。 */
    val cleanRatio: Double
        get() = if (derivationCount == 0L) 0.0 else assumedCount.toDouble() / derivationCount

    companion object {
        /** 空基线：计数归零、均值与最小步长归零，供初始帧与测试断言对账。 */
        val Empty: RenderStats = RenderStats(0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 绘制参数画像累加器：每套描边参数到达后就地递增，取快照时冻结一帧只读画像。
 *
 * 为什么均值在快照时算而不是每步滚动：线宽样本量小，滚动均值要额外存平方和与样本
 * 校正量；快照时一次性摊算更直白，也避免长期滚动带来的浮点累积误差。
 */
class RenderStatsRecorder {

    private var derivationCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var widthSum = 0.0
    private var minSampleStep = 0.0

    /** 上报一套描边参数：按三态归类，累计线宽并刷新最小步长。 */
    fun recordSpec(spec: StrokeSpec) {
        derivationCount++
        widthSum += spec.lineWidth
        when (spec.state) {
            PaintState.Assumed -> assumedCount++
            PaintState.Clamped -> clampedCount++
            PaintState.Invalid -> invalidCount++
        }
        if (minSampleStep == 0.0 || spec.sampleStep < minSampleStep) {
            minSampleStep = spec.sampleStep
        }
    }

    /** 取当前计数只读快照；无记录时均值与最小步长均为 0，不做除法。 */
    fun snapshot(): RenderStats {
        val avgWidth = if (derivationCount == 0L) 0.0 else widthSum / derivationCount
        return RenderStats(
            derivationCount = derivationCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            avgLineWidth = avgWidth,
            minSampleStep = minSampleStep,
        )
    }

    /** 清空累计计数，供同一累加器在新一轮绘制周期复用，不必新建对象。 */
    fun reset() {
        derivationCount = 0L
        assumedCount = 0L
        clampedCount = 0L
        invalidCount = 0L
        widthSum = 0.0
        minSampleStep = 0.0
    }
}
