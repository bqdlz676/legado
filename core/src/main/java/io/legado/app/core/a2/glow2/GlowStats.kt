package io.legado.app.core.a2.glow2

/**
 * 辉光链路只读统计快照。
 *
 * 为什么用不可变快照：计数在衰减与叠加链路里持续累加，直接暴露可变字段
 * 会让上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param lightCount 累计参与叠加的光源条数
 * @param overflow 叠加溢出（通道 >1）次数
 * @param merged 同点位同色重复光源次数
 * @param invalid 非法半径衰减次数
 * @param averageRadius 合法衰减请求的平均辉光半径；无合法请求为 0，不除零
 * @param peakBrightness 链路出现过的峰值亮度（衰减系数与叠加原始峰值取大）
 */
data class GlowStats(
    val lightCount: Long,
    val overflow: Long,
    val merged: Long,
    val invalid: Long,
    val averageRadius: Double,
    val peakBrightness: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: GlowStats = GlowStats(0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 可变累加器：衰减结果与叠加结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值/极值，衰减归 [Falloff]、叠加归 [Accum]。
 */
class GlowStatsRecorder {

    private var lightCount = 0L
    private var overflow = 0L
    private var merged = 0L
    private var invalid = 0L
    private var radiusSum = 0.0
    private var radiusCalls = 0L
    private var peak = 0.0

    /** 上报一次衰减：非法半径只计 invalid，不进半径均值。 */
    fun recordFalloff(result: FalloffResult) {
        if (result.invalid) {
            invalid++
            return
        }
        radiusSum += result.radius
        radiusCalls++
        if (result.factor > peak) peak = result.factor
    }

    /** 上报一次叠加：光源条数入账，溢出/重复标记分别计数。 */
    fun recordAccum(result: AccumResult) {
        lightCount += result.lightCount.toLong()
        if (result.overflow) overflow++
        if (result.merged) merged++
        if (result.rawPeak > peak) peak = result.rawPeak
    }

    /** 取当前计数只读快照；平均半径按合法衰减次数摊，无请求返 0 不除零。 */
    fun snapshot(): GlowStats {
        val avgRadius = if (radiusCalls == 0L) 0.0 else radiusSum / radiusCalls
        return GlowStats(
            lightCount = lightCount,
            overflow = overflow,
            merged = merged,
            invalid = invalid,
            averageRadius = avgRadius,
            peakBrightness = peak,
        )
    }
}
