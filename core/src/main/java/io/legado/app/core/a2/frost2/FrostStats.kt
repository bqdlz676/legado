package io.legado.app.core.a2.frost2

/**
 * 毛玻璃链路只读统计快照。
 *
 * 为什么用不可变快照：计数在模糊与着色链路里持续累加，直接暴露可变字段
 * 会让上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param applyCalls 模糊与着色累计应用次数
 * @param identity 恒等核（半径 0）次数
 * @param capped 半径超上限被钳制次数
 * @param clamped 底色 alpha 越界被钳次数
 * @param clear 透传底层（不透明度 0）次数
 * @param invalid 非法半径次数
 * @param averageKernelWidth 合法核平均宽度；无合法核为 0，不除零
 */
data class FrostStats(
    val applyCalls: Long,
    val identity: Long,
    val capped: Long,
    val clamped: Long,
    val clear: Long,
    val invalid: Long,
    val averageKernelWidth: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: FrostStats = FrostStats(0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：模糊核与着色结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求平均核宽，核生成归 [Blur]、着色合成归 [Tint]。
 */
class FrostStatsRecorder {

    private var applyCalls = 0L
    private var identity = 0L
    private var capped = 0L
    private var clamped = 0L
    private var clear = 0L
    private var invalid = 0L
    private var widthSum = 0
    private var widthCalls = 0L

    /** 上报一次模糊核：非法核只计 invalid，不进核宽均值。 */
    fun recordBlur(kernel: BlurKernel) {
        applyCalls++
        if (kernel.invalid) {
            invalid++
            return
        }
        if (kernel.identity) identity++
        if (kernel.capped) capped++
        widthSum += kernel.weights.size
        widthCalls++
    }

    /** 上报一次着色：钳制与透传支路分别计数。 */
    fun recordTint(result: TintResult) {
        applyCalls++
        if (result.clamped) clamped++
        if (result.clear) clear++
    }

    /** 取当前计数只读快照；平均核宽按合法核次数摊，无合法核返 0 不除零。 */
    fun snapshot(): FrostStats {
        val avgWidth = if (widthCalls == 0L) 0.0 else widthSum.toDouble() / widthCalls
        return FrostStats(
            applyCalls = applyCalls,
            identity = identity,
            capped = capped,
            clamped = clamped,
            clear = clear,
            invalid = invalid,
            averageKernelWidth = avgWidth,
        )
    }
}
