package io.legado.app.core.host.paperweightform

/**
 * 镇纸形制 Host：包装纯模型判定，逐结论累计统计快照。
 *
 * 为什么 Host 只做收口与计数：形制口径收敛在 Model，Host 不另立算法，
 * 保证单测对 Model 的逐条断言同样约束 Host 行为；纯 JVM，不读系统钟、不做 IO。
 */
class PaperweightFormHost {

    /** 最近一次形制结论（不可变，外部只读；初始为全空兜底结论）。 */
    var state: PaperweightFormResult = PaperweightFormResult()
        private set

    /** 累计统计：私有可变，对外只吐快照副本。 */
    private var stats: PaperweightFormStats = PaperweightFormStats.Empty

    /**
     * 入口判定：入参原样交模型，结论回写 state 并按归因码累加统计。
     * 适用条件：三次入参均可为非法值；本方法不抛异常，非法口径见模型归因枚举。
     */
    fun evaluate(areaMm2: Double, heightMm: Double, density: Double): PaperweightFormResult {
        val result = PaperweightFormModel.compute(areaMm2, heightMm, density)
        state = result
        stats = bump(stats, result)
        return result
    }

    /** 取当前统计快照：返回累计值的只读副本，外部改不动内部计数。 */
    fun stats(): PaperweightFormStats = stats

    /** 按归因码累加对应计数；READY 再按抗风等级分档，其余非法归因一律先进 invalid 总数。 */
    private fun bump(s: PaperweightFormStats, result: PaperweightFormResult): PaperweightFormStats {
        val base = s.copy(eventTotal = s.eventTotal + 1)
        return when (result.reason) {
            PaperweightFormReason.READY -> base.copy(readyCount = base.readyCount + 1)
                .bumpRank(result.windRank)
                .bumpStable(result.stable)
            PaperweightFormReason.NAN_INPUT -> base.copy(
                invalidCount = base.invalidCount + 1,
                nanCount = base.nanCount + 1,
            )
            PaperweightFormReason.AREA_INVALID -> base.copy(
                invalidCount = base.invalidCount + 1,
                areaInvalidCount = base.areaInvalidCount + 1,
            )
            PaperweightFormReason.HEIGHT_INVALID -> base.copy(
                invalidCount = base.invalidCount + 1,
                heightInvalidCount = base.heightInvalidCount + 1,
            )
            PaperweightFormReason.DENSITY_INVALID -> base.copy(
                invalidCount = base.invalidCount + 1,
                densityInvalidCount = base.densityInvalidCount + 1,
            )
            PaperweightFormReason.ZERO_AREA -> base.copy(
                invalidCount = base.invalidCount + 1,
                zeroAreaCount = base.zeroAreaCount + 1,
            )
            PaperweightFormReason.INVALID -> base.copy(invalidCount = base.invalidCount + 1)
        }
    }
}
