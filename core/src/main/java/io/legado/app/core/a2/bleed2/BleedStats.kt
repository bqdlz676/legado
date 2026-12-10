package io.legado.app.core.a2.bleed2

/**
 * 晕染画像只读快照。
 *
 * @param spreadCount 扩散次数
 * @param clipped 被边界截断次数
 * @param outOfBounds 存在越界像素的次数
 * @param clamped 合成 alpha 越界钳制次数
 * @param transparent 全透明跳过层数
 * @param invalid 非法扩散次数
 * @param averageCoverage 单次扩散平均覆盖像素；无扩散记录为 0，不除零
 */
data class BleedStats(
    val spreadCount: Long,
    val clipped: Long,
    val outOfBounds: Long,
    val clamped: Long,
    val transparent: Long,
    val invalid: Long,
    val averageCoverage: Double,
) {

    companion object {
        /** 空基线：全部归零，避免下游对 null 快照拆字段。 */
        val Empty: BleedStats = BleedStats(0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：扩散结果与合成结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，栅格膨胀归 [Spread]、逐层合成归 [Stack]。
 */
class BleedStatsRecorder {

    private var spreadCount = 0L
    private var clipped = 0L
    private var outOfBounds = 0L
    private var clamped = 0L
    private var transparent = 0L
    private var invalid = 0L
    private var coverageSum = 0

    /** 上报一次扩散：累计扩散次数与截断/越界/非法标记，并把覆盖像素纳入均值。 */
    fun record(spread: SpreadResult) {
        spreadCount++
        if (spread.clipped) clipped++
        if (spread.outOfBounds) outOfBounds++
        if (spread.invalid) invalid++
        coverageSum += spread.covered
    }

    /** 上报一次合成：累计钳制与透明跳过层数。 */
    fun record(stack: StackResult) {
        transparent += stack.transparent
        clamped += stack.clamped
    }

    /** 取当前计数只读快照；平均覆盖按扩散次数摊，无记录返 0 不除零。 */
    fun snapshot(): BleedStats {
        val avg = if (spreadCount == 0L) 0.0 else coverageSum.toDouble() / spreadCount
        return BleedStats(
            spreadCount = spreadCount,
            clipped = clipped,
            outOfBounds = outOfBounds,
            invalid = invalid,
            clamped = clamped,
            transparent = transparent,
            averageCoverage = avg,
        )
    }
}
