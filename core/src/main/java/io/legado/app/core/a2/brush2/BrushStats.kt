package io.legado.app.core.a2.brush2

/**
 * 笔锋画像只读快照：笔画数、hairline/degenerate/invalid 计数、平均笔宽、平均速度。
 *
 * 为什么用不可变快照：计数在运笔链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param strokeCount 已记录笔画（笔锋采样）次数
 * @param hairline 提笔发丝支路次数
 * @param degenerate 轨迹重合点被跳过的累计个数
 * @param invalid 构不成合法轨迹的次数
 * @param averageWidth 平均笔宽；无采样为 0，不除零
 * @param averageSpeed 平均速度；无采样为 0，不除零
 */
data class BrushStats(
    val strokeCount: Long,
    val hairline: Long,
    val degenerate: Long,
    val invalid: Long,
    val averageWidth: Double,
    val averageSpeed: Double,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: BrushStats = BrushStats(0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 可变累加器：笔锋回执与平滑回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，笔宽推算归 [Tip]、轨迹平滑归 [Stroke]。
 */
class BrushStatsRecorder {

    private var strokeCount = 0L
    private var hairline = 0L
    private var degenerate = 0L
    private var invalid = 0L
    private var widthSum = 0.0
    private var speedSum = 0.0

    /** 上报一次笔锋采样：累计笔画、hairline 支路与笔宽/速度均值分子。 */
    fun recordTip(r: TipWidth) {
        strokeCount++
        if (r.hairline) hairline++
        widthSum += r.width
        speedSum += r.speed
    }

    /** 上报一次轨迹平滑：累计重合点个数与 invalid 支路次数。 */
    fun recordSmooth(r: SmoothResult) {
        degenerate += r.degenerate.toLong()
        if (r.invalid) invalid++
    }

    /** 取当前计数只读快照；均值按采样次数摊，无采样返 0 不除零。 */
    fun snapshot(): BrushStats {
        val avgWidth = if (strokeCount == 0L) 0.0 else widthSum / strokeCount
        val avgSpeed = if (strokeCount == 0L) 0.0 else speedSum / strokeCount
        return BrushStats(
            strokeCount = strokeCount,
            hairline = hairline,
            degenerate = degenerate,
            invalid = invalid,
            averageWidth = avgWidth,
            averageSpeed = avgSpeed,
        )
    }
}
