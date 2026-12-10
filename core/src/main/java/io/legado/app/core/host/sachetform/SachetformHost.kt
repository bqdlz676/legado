package io.legado.app.core.host.sachetform

/**
 * 香囊形制 Host：包装纯模型判定，逐结论累计统计快照。
 *
 * 为什么 Host 只做收口与计数：形制口径收敛在 Model，Host 不另立算法，
 * 保证单测对 Model 的逐条断言同样约束 Host 行为；纯 JVM，不读系统钟、不做 IO。
 */
class SachetformHost {

    /** 最近一次形制结论（不可变，外部只读；初始为全空兜底结论）。 */
    var state: SachetformResult = SachetformResult()
        private set

    /** 累计统计：私有可变，对外只吐快照副本。 */
    private var stats: SachetformStats = SachetformStats.Empty

    /**
     * 入口判定：入参原样交模型，结论回写 state 并按归因码累加统计。
     * 适用条件：四次入参均可为非法值；本方法不抛异常，非法口径见模型归因枚举。
     */
    fun evaluate(
        lengthMm: Double,
        widthMm: Double,
        porosity: Double,
        spiceWeightG: Double,
    ): SachetformResult {
        val result = SachetformModel.compute(lengthMm, widthMm, porosity, spiceWeightG)
        state = result
        stats = bump(stats, result)
        return result
    }

    /** 取当前统计快照：返回累计值的只读副本，外部改不动内部计数。 */
    fun stats(): SachetformStats = stats

    /** 最近结论的派生指标映射：空结论各项为 0，供壳层直接渲染。 */
    fun describeLast(): Map<String, Double> = SachetformModel.describe(state)

    /** 按归因码累加对应计数；READY 额外累加派生总量，其余非法归因一律先进 invalid 总数。 */
    private fun bump(s: SachetformStats, r: SachetformResult): SachetformStats {
        val base = s.copy(eventTotal = s.eventTotal + 1)
        return when (r.reason) {
            SachetformReason.READY -> base.copy(
                readyCount = base.readyCount + 1,
                readyAreaTotal = base.readyAreaTotal + r.breathAreaMm2,
                readyVolumeTotal = base.readyVolumeTotal + r.fillVolumeMm3,
                readyHoursTotal = base.readyHoursTotal + r.durationHours,
            )
            SachetformReason.NAN_INPUT -> base.copy(
                invalidCount = base.invalidCount + 1,
                nanCount = base.nanCount + 1,
            )
            SachetformReason.LENGTH_INVALID -> base.copy(
                invalidCount = base.invalidCount + 1,
                lengthInvalidCount = base.lengthInvalidCount + 1,
            )
            SachetformReason.WIDTH_INVALID -> base.copy(
                invalidCount = base.invalidCount + 1,
                widthInvalidCount = base.widthInvalidCount + 1,
            )
            SachetformReason.POROSITY_INVALID -> base.copy(
                invalidCount = base.invalidCount + 1,
                porosityInvalidCount = base.porosityInvalidCount + 1,
            )
            SachetformReason.WEIGHT_INVALID -> base.copy(
                invalidCount = base.invalidCount + 1,
                weightInvalidCount = base.weightInvalidCount + 1,
            )
            SachetformReason.ZERO_AREA -> base.copy(
                invalidCount = base.invalidCount + 1,
                zeroAreaCount = base.zeroAreaCount + 1,
            )
            SachetformReason.INVALID -> base.copy(invalidCount = base.invalidCount + 1)
        }
    }
}
