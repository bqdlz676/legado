package io.legado.app.core.a2.voiceuse2

/**
 * 语音画像只读快照：合成次数、clamped/invalid 计数、平均语速。
 *
 * @param synthesisCount 上报的合成（音高/语速映射）次数
 * @param clamped 越界被钳制的次数（参数钳制与停顿负收口都计入）
 * @param invalid 非有限输入判 invalid 的次数
 * @param rateSamples 有效语速样本条数（invalid 不计入分母）
 * @param averageRate 有效样本的平均语速；无样本为 0，不除零
 */
data class VoiceUseStats(
    val synthesisCount: Long,
    val clamped: Long,
    val invalid: Long,
    val rateSamples: Long,
    val averageRate: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: VoiceUseStats = VoiceUseStats(0, 0, 0, 0, 0.0)
    }

    /** 未越界也未非法的合成条数 = 有效样本；clamped 与 invalid 都不占该分母。 */
    val cleanCount: Long get() = rateSamples
}

/**
 * 可变累加器：合成参数与停顿结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，参数钳制归 [Pitch]、停顿收口归 [Pause]。
 */
class VoiceUseStatsRecorder {

    private var synthesis = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var samples = 0L
    private var rateSum = 0.0

    /** 上报一次合成参数：invalid 不进语速均值；clamped 单独计数，仍进样本分母。 */
    fun recordParams(params: VoiceParams) {
        synthesis++
        if (params.invalid) {
            invalid++
            return
        }
        if (params.clamped) clamped++
        samples++
        rateSum += params.rate
    }

    /** 上报一次停顿结果：负停顿收口计入 clamped，不占语速样本。 */
    fun recordPause(pause: PauseResult) {
        if (pause.clamped) clamped++
    }

    /** 取当前计数只读快照；平均语速按有效样本摊，无样本返 0 不除零。 */
    fun snapshot(): VoiceUseStats {
        val avg = if (samples == 0L) 0.0 else rateSum / samples
        return VoiceUseStats(
            synthesisCount = synthesis,
            clamped = clamped,
            invalid = invalid,
            rateSamples = samples,
            averageRate = avg,
        )
    }
}
