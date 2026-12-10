package io.legado.app.core.host.pressgridweight

/**
 * 双权重排序 Host：包装纯模型排序，逐批次累计统计快照。
 *
 * 为什么 Host 只做收口与计数：排序口径收敛在 Model，Host 不另立算法，
 * 保证单测对 Model 的逐条断言同样约束 Host 行为；纯 JVM，不读系统钟、不做 IO。
 */
class PressgridWeightHost {

    /** 最近一次排序结论（不可变，外部只读；初始为空表兜底结论）。 */
    var state: PressgridResult = PressgridResult()
        private set

    /** 累计统计：私有可变，对外只吐快照副本。 */
    private var stats: PressgridWeightStats = PressgridWeightStats.Empty

    /**
     * 入口排序：条目原样交模型，结论回写 state 并按方案与条数累加统计。
     * 适用条件：条目列表可为空、条目可含非法值；本方法不抛异常。
     */
    fun evaluate(items: List<PressgridItem>, scheme: WeightScheme, k: Int): PressgridResult {
        val result = PressgridWeightModel.rank(items, scheme, k)
        state = result
        stats = bump(stats, result)
        return result
    }

    /** 取当前统计快照：返回累计值的只读副本，外部改不动内部计数。 */
    fun stats(): PressgridWeightStats = stats

    /** 按方案累加批次；空批单独计数；条目与展示条目分别累计，不混在一个口径里。 */
    private fun bump(s: PressgridWeightStats, result: PressgridResult): PressgridWeightStats {
        val schemeBumped = when (result.scheme) {
            WeightScheme.BALANCED -> s.copy(balancedCount = s.balancedCount + 1)
            WeightScheme.PRESS_FIRST -> s.copy(pressFirstCount = s.pressFirstCount + 1)
        }
        val emptyBumped = if (result.validItems == 0) {
            schemeBumped.copy(emptyBatchCount = schemeBumped.emptyBatchCount + 1)
        } else {
            schemeBumped
        }
        return emptyBumped.copy(
            eventTotal = emptyBumped.eventTotal + 1,
            validItemTotal = emptyBumped.validItemTotal + result.validItems,
            invalidItemTotal = emptyBumped.invalidItemTotal + result.invalidItems,
            nanItemTotal = emptyBumped.nanItemTotal + result.nanItemTotal,
            negativeItemTotal = emptyBumped.negativeItemTotal + result.negativeItemTotal,
            blankIdTotal = emptyBumped.blankIdTotal + result.blankIdTotal,
            entryTotal = emptyBumped.entryTotal + result.entries.size,
        )
    }
}
