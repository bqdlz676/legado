package io.legado.app.core.host.tiecord

/**
 * 系绳兜底 Host：包装纯模型收口，逐结论累计缺陷类别计数快照。
 *
 * 为什么 Host 只收口计数：钳值口径收敛在 Model，Host 不另立默认值，
 * 保证单测对 Model 的六类断言同样约束 Host；纯 JVM，不读钟、不做 IO。
 */
class TiecordHost {

    /** 最近一次兜底结论（不可变，外部只读；初始为兜底结论）。 */
    var state: TiecordBlankResult = TiecordBlankResult()
        private set

    /** 累计统计：私有可变，对外只吐快照。 */
    private var stats: TiecordStats = TiecordStats.Empty

    /** 入口兜底：坏参数原样交模型，结论回写 state 并累加缺陷计数。 */
    fun resolveBlank(
        lengthMm: Double,
        widthMm: Double,
        porosity: Double,
        weightG: Double,
    ): TiecordBlankResult {
        val result = TiecordModel.resolve(lengthMm, widthMm, porosity, weightG)
        state = result
        stats = bump(stats, result)
        return result
    }

    /** 取当前统计快照：返回累计值副本。 */
    fun stats(): TiecordStats = stats

    /** 最近结论数值映射：钳后四项供壳层直接渲染，空结论取模型默认映射。 */
    fun describeLast(): Map<String, Double> = TiecordModel.describe(state)

    /** 六类缺陷样例目录：按类别各给一套确定兜底对象，供壳层预渲染空态清单。 */
    fun catalog(): Map<BlankKind, TiecordBlankResult> = BlankKind.values()
        .filter { it != BlankKind.NONE }
        .associateWith { TiecordModel.fallbackFor(it) }

    /** 缺陷类别标签：委托模型取文案键，避免 Host 直接摸枚举。 */
    fun kindLabel(kind: BlankKind): String = TiecordModel.kindLabel(kind)

    /** 缺省囊形：委托模型回一套全默认结论，供无输入场景先占位。 */
    fun defaultSash(): TiecordBlankResult = TiecordModel.defaultSash()

    /** 按缺陷类别累加单列；RECOVERED/FALLBACK 各进总览一列；NONE 不计缺陷。 */
    private fun bump(s: TiecordStats, r: TiecordBlankResult): TiecordStats {
        val base = s.copy(eventTotal = s.eventTotal + 1)
        val withReason = when (r.reason) {
            BlankReason.RECOVERED -> base.copy(recoveredCount = base.recoveredCount + 1)
            BlankReason.FALLBACK -> base.copy(fallbackCount = base.fallbackCount + 1)
        }
        return when (r.kind) {
            BlankKind.EMPTY_SHAPE -> withReason.copy(emptyShapeCount = withReason.emptyShapeCount + 1)
            BlankKind.ZERO_POROSITY -> withReason.copy(zeroPorosityCount = withReason.zeroPorosityCount + 1)
            BlankKind.NEGATIVE_WEIGHT -> withReason.copy(negativeWeightCount = withReason.negativeWeightCount + 1)
            BlankKind.ALL_NAN -> withReason.copy(allNanCount = withReason.allNanCount + 1)
            BlankKind.OVERSIZE -> withReason.copy(oversizeCount = withReason.oversizeCount + 1)
            BlankKind.UNDERSIZE -> withReason.copy(undersizeCount = withReason.undersizeCount + 1)
            BlankKind.NONE -> withReason
        }
    }
}
