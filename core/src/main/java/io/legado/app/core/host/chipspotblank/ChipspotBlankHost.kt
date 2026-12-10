package io.legado.app.core.host.chipspotblank

/**
 * 镇纸兜底 Host：包装纯模型收口，逐结论累计统计快照。
 *
 * 为什么 Host 只做收口与计数：兜底口径收敛在 Model，Host 不另立算法，
 * 保证单测对 Model 的逐条断言同样约束 Host 行为；纯 JVM，不读系统钟、不做 IO。
 */
class ChipspotBlankHost {

    /** 最近一次兜底结论（不可变，外部只读；初始为全空兜底结论）。 */
    var state: ChipspotBlankResult = ChipspotBlankResult()
        private set

    /** 累计统计：私有可变，对外只吐快照副本。 */
    private var stats: ChipspotBlankStats = ChipspotBlankStats.Empty

    /**
     * 入口收口：三项入参原样交模型，结论回写 state 并按归因码累加统计。
     * 适用条件：入参可为空、零、负、NaN、极巨、极微；本方法不抛异常。
     */
    fun evaluate(areaMm2: Double, heightMm: Double, density: Double): ChipspotBlankResult {
        val result = ChipspotBlankModel.compute(areaMm2, heightMm, density)
        state = result
        stats = bump(stats, result)
        return result
    }

    /** 取当前统计快照：返回累计值的只读副本，外部改不动内部计数。 */
    fun stats(): ChipspotBlankStats = stats

    /** 按归因码累加对应计数；READY 进 ready，其余六种兜底各落独立计数；致命情形再叠加 fatal 计数。 */
    private fun bump(s: ChipspotBlankStats, result: ChipspotBlankResult): ChipspotBlankStats {
        val base = s.copy(eventTotal = s.eventTotal + 1)
        val split = when (result.reason) {
            ChipspotBlankReason.READY -> base.copy(readyCount = base.readyCount + 1)
            ChipspotBlankReason.EMPTY -> base.copy(emptyCount = base.emptyCount + 1)
            ChipspotBlankReason.ZERO_AREA -> base.copy(zeroAreaCount = base.zeroAreaCount + 1)
            ChipspotBlankReason.NEGATIVE_HEIGHT -> base.copy(
                negativeHeightCount = base.negativeHeightCount + 1,
            )
            ChipspotBlankReason.ALL_NAN -> base.copy(allNanCount = base.allNanCount + 1)
            ChipspotBlankReason.OVERSIZE -> base.copy(oversizeCount = base.oversizeCount + 1)
            ChipspotBlankReason.UNDERSIZE -> base.copy(undersizeCount = base.undersizeCount + 1)
            ChipspotBlankReason.INVALID -> base.copy(invalidCount = base.invalidCount + 1)
        }
        val fatalBumped = if (result.fatal) split.copy(fatalCount = split.fatalCount + 1) else split
        return fatalBumped.copy(recoveredFieldTotal = fatalBumped.recoveredFieldTotal + result.recoveredCount)
    }
}
