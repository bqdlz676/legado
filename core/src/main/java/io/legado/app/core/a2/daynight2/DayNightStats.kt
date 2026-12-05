package io.legado.app.core.a2.daynight2

/**
 * 昼夜采样画像只读快照。
 *
 * @param sampleCalls 时段采样次数
 * @param boundary 交界时刻命中次数
 * @param clamped 色温/高度角越界被钳制次数
 * @param invalid 非法输入次数（非有限值、色温越界）
 * @param averageKelvin 时段基准色温平均值；无采样为 0，不除零
 * @param dayNightRatio 白昼时长 / 夜时长；夜时长为 0 时返 0
 */
data class DayNightStats(
    val sampleCalls: Long,
    val boundary: Long,
    val clamped: Long,
    val invalid: Long,
    val averageKelvin: Double,
    val dayNightRatio: Double,
) {

    companion object {
        /** 空基线：计数归零、平均色温与时长比为 0，避免下游拆 null。 */
        val Empty: DayNightStats = DayNightStats(0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 可变累加器：时段、色温钳制、曙暮混合三路结果就地上报，[snapshot] 冻结一帧。
 * 本层只计数与求比值，分段归 [Phase]、过渡归 [Blend]。
 */
class DayNightStatsRecorder {

    private var sampleCalls = 0L
    private var boundary = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var kelvinSum = 0
    private var dayHours = 0.0
    private var nightHours = 0.0

    /** 上报一次时段采样：累计标记、色温与昼夜时长。 */
    fun recordPhase(result: PhaseResult, durationHours: Double = 1.0) {
        sampleCalls++
        if (result.boundary) boundary++
        if (result.invalid) invalid++
        kelvinSum += result.kelvin
        // 交界采样只计入标记与色温基准，不累计白昼 / 夜时长：边界时刻归属下一段，
        // 时长台账按非交界采样摊，避免同一时刻被两段重复计入。
        if (!result.boundary) {
            when (result.phase) {
                Phase.DAY -> dayHours += durationHours
                Phase.NIGHT -> nightHours += durationHours
                Phase.DAWN, Phase.DUSK -> Unit
            }
        }
    }

    /** 上报一次色温钳制结果：只累计 clamped/invalid。 */
    fun recordKelvin(result: KelvinResult) {
        if (result.clamped) clamped++
        if (result.invalid) invalid++
    }

    /** 上报一次曙暮混合结果：只累计 clamped/invalid。 */
    fun recordBlend(result: BlendResult) {
        if (result.clamped) clamped++
        if (result.invalid) invalid++
    }

    /** 取当前画像快照；平均色温按采样次数摊，昼夜比在夜长为 0 时返 0 不除零。 */
    fun snapshot(): DayNightStats {
        val avgKelvin = if (sampleCalls == 0L) 0.0 else kelvinSum.toDouble() / sampleCalls
        val ratio = if (nightHours <= 0.0) 0.0 else dayHours / nightHours
        return DayNightStats(
            sampleCalls = sampleCalls,
            boundary = boundary,
            clamped = clamped,
            invalid = invalid,
            averageKelvin = avgKelvin,
            dayNightRatio = ratio,
        )
    }
}
