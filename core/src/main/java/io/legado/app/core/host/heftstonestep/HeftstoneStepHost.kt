package io.legado.app.core.host.heftstonestep

/**
 * 磨石分阶 Host：包装纯模型判定，逐结论累计统计快照。
 *
 * 为什么 Host 只做收口与计数：分阶口径收敛在 Model，Host 不另立算法，
 * 保证单测对 Model 的逐条断言同样约束 Host 行为；纯 JVM，不读系统钟、不做 IO。
 */
class HeftstoneStepHost {

    /** 最近一次分阶结论（不可变，外部只读；初始为全空兜底结论）。 */
    var state: HeftstoneStepResult = HeftstoneStepResult()
        private set

    /** 累计统计：私有可变，对外只吐快照副本。 */
    private var stats: HeftstoneStepStats = HeftstoneStepStats.Empty

    /**
     * 入口判定：粗糙度原样交模型，结论回写 state 并按归因码累加统计。
     * 每条结论先回写不可变 state，再按归因码挂统计槽，非法件只进 invalid 不计工序档，保证分档计数不漏不错。
     * 适用条件：入参可为非法值；本方法不抛异常，非法口径见模型归因枚举。
     */
    fun evaluate(ra: Double): HeftstoneStepResult {
        val result = HeftstoneStepModel.compute(ra)
        state = result
        stats = bump(stats, result)
        return result
    }

    /** 取当前统计快照：返回累计值的只读副本，外部改不动内部计数。 */
    fun stats(): HeftstoneStepStats = stats

    /** 按归因码累加对应计数；READY 再按落阶工序分档，其余非法归因一律先进 invalid 总数。 */
    private fun bump(s: HeftstoneStepStats, result: HeftstoneStepResult): HeftstoneStepStats {
        val base = s.copy(eventTotal = s.eventTotal + 1)
        return when (result.reason) {
            HeftstoneStepReason.READY -> base.copy(
                readyCount = base.readyCount + 1,
                readyForNextCount = base.readyForNextCount + if (result.readyForNext) 1 else 0,
                finalCount = base.finalCount + if (result.isFinal) 1 else 0,
                roughCount = base.roughCount + if (result.roughStage) 1 else 0,
            ).bumpStage(result.stage)
            HeftstoneStepReason.NAN_INPUT -> base.copy(
                invalidCount = base.invalidCount + 1,
                nanCount = base.nanCount + 1,
            )
            HeftstoneStepReason.NEGATIVE_RA -> base.copy(
                invalidCount = base.invalidCount + 1,
                negativeCount = base.negativeCount + 1,
            )
            HeftstoneStepReason.RANGE_INVALID -> base.copy(
                invalidCount = base.invalidCount + 1,
                rangeInvalidCount = base.rangeInvalidCount + 1,
            )
            HeftstoneStepReason.INVALID -> base.copy(invalidCount = base.invalidCount + 1)
        }
    }
}
