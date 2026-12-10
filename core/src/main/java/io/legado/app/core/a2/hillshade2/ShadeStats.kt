package io.legado.app.core.a2.hillshade2

/**
 * 坡影画像只读快照。
 *
 * @param computeCount 有效光照计算次数
 * @param flatCount 平地格数
 * @param backlitCount 背光格数
 * @param wrappedCount 光源方位角被归一的次数
 * @param invalidCount 非法坡度事件次数
 * @param avgBrightness 平均亮度；无样本为 0，不除零
 * @param brightest 最亮格亮度；无样本为 0
 * @param darkest 最暗格亮度；无样本为 0
 * @param peakRatio 最亮 / 最暗比；最暗近似 0 时取 0，不除零
 */
data class ShadeStats(
    val computeCount: Long,
    val flatCount: Long,
    val backlitCount: Long,
    val wrappedCount: Long,
    val invalidCount: Long,
    val avgBrightness: Double,
    val brightest: Double,
    val darkest: Double,
    val peakRatio: Double,
) {

    companion object {
        /** 空基线：计数归零、亮度与比值取 0，避免下游对 null 快照拆字段。 */
        val Empty: ShadeStats = ShadeStats(0, 0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0)
    }
}

/**
 * 坡影统计可变累加器：坡度与光照结果就地上报，取 [snapshot] 冻结一帧。
 * 坡度判定归 [Slope]，明暗判定归 [Shade]，本层只计数、求均值与亮暗比。
 */
class ShadeStatsRecorder {

    private var computeCount = 0L
    private var flatCount = 0L
    private var backlitCount = 0L
    private var wrappedCount = 0L
    private var invalidCount = 0L
    private var brightnessSum = 0.0
    private var brightest = 0.0
    private var darkest = 0.0
    private var hasBrightness = false

    /** 上报一格的坡度 [slope] 与光照 [shade]；非法坡度不计入有效次数。 */
    fun record(slope: SlopeResult, shade: ShadeResult) {
        if (slope.invalid) {
            invalidCount++
            return
        }
        computeCount++
        if (slope.flat) flatCount++
        if (shade.backlit) backlitCount++
        if (shade.wrapped) wrappedCount++
        foldBrightness(shade.brightness)
        brightnessSum += shade.brightness
    }

    private fun foldBrightness(value: Double) {
        if (!value.isFinite()) return
        if (!hasBrightness) {
            brightest = value
            darkest = value
            hasBrightness = true
            return
        }
        if (value > brightest) brightest = value
        if (value < darkest) darkest = value
    }

    /** 取当前计数只读快照；亮暗比在最暗近似 0 时取 0，不除零。 */
    fun snapshot(): ShadeStats {
        val avg = if (computeCount == 0L) 0.0 else brightnessSum / computeCount
        val ratio = if (darkest > 1e-9) brightest / darkest else 0.0
        return ShadeStats(
            computeCount = computeCount,
            flatCount = flatCount,
            backlitCount = backlitCount,
            wrappedCount = wrappedCount,
            invalidCount = invalidCount,
            avgBrightness = avg,
            brightest = if (hasBrightness) brightest else 0.0,
            darkest = if (hasBrightness) darkest else 0.0,
            peakRatio = ratio,
        )
    }
}
