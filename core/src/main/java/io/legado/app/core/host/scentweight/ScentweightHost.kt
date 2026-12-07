package io.legado.app.core.host.scentweight

/**
 * 双权重排序 Host：持有当前权重方案，包装模型打分并累计排序统计。
 *
 * 为什么 Host 只持方案与计数：归一化与加权口径收敛在 Model，Host 不另立分数，
 * 保证单测对 Model 的排序与占比断言同样约束 Host；纯 JVM，不读钟、不做 IO。
 */
class ScentweightHost {

    /** 当前权重方案：默认均衡，可由接线方切换为留香优先。 */
    private var scheme: WeightScheme = WeightScheme.BALANCED

    /** 最近一次排序结论（不可变，外部只读；初始为空结论）。 */
    var state: RankingResult = RankingResult()
        private set

    /** 最近一次批面报告：随每次 rank 更新，供壳层直接取均值与榜首。 */
    private var lastReport: WeightReport = WeightReport()

    /** 累计统计：私有可变，对外只吐快照。 */
    private var stats: ScentweightStats = ScentweightStats.Empty

    /** 读取当前方案：供测试与壳层核对，不另立可变副本。 */
    fun scheme(): WeightScheme = scheme

    /** 切换权重方案：只改标记，下一次 rank 才按新方案重算。 */
    fun setScheme(next: WeightScheme) {
        scheme = next
    }

    /** 方案文案键：委托模型取对应方案标签，避免外部摸枚举权重。 */
    fun schemeLabel(): String = ScentweightModel.schemeLabel(scheme)

    /**
     * 入口排序：条目原样交模型打分，结论回写 state 并累计批次/条目/方案计数。
     * 适用条件：items 可为空列表；非法条目由模型剔出，本方法不抛异常。
     */
    fun rank(items: List<ScentItem>, k: Int): RankingResult {
        val result = ScentweightModel.rank(items, scheme, k)
        state = result
        lastReport = ScentweightModel.report(result)
        stats = bump(stats, items.size, result.invalidIds.size, scheme, k, result)
        return result
    }

    /** 取最近批面报告：均值、合法条数与榜首标识一次读出。 */
    fun report(): WeightReport = lastReport

    /** 上榜标识列表：委托结论按名次返回，供壳层直接铺榜单。 */
    fun topIds(): List<String> = ScentweightModel.topIds(state)

    /** 最近一批分数极差：委托模型取末位/榜首分，空批回 0–0。 */
    fun scoreRange(): Pair<Double, Double> = ScentweightModel.scoreRange(state.ranked)

    /** 最近一批榜首条目：空批由模型回占位条目，Host 不另造默认对象。 */
    fun topItem(): ScoredItem = ScentweightModel.topItem(state)

    /** 全量名次标识：委托结论按名次返回，供壳层对照名次表。 */
    fun rankedIds(): List<String> = state.rankedIds()

    /** 单条性价比：委托模型算留香/工时，工时为零回 0。 */
    fun efficiency(item: ScentItem): Double = ScentweightModel.efficiency(item)

    /** 合法条目清单：委托模型剔非法后按原序返回。 */
    fun validItems(items: List<ScentItem>): List<ScentItem> = ScentweightModel.validItems(items)

    /** 非法标识清单：委托模型返回，供预检标注坏条目。 */
    fun invalidItemIds(items: List<ScentItem>): List<String> = ScentweightModel.invalidItemIds(items)

    /** 方案标签清单：委托模型列出两套方案文案键，供壳层铺切换选项。 */
    fun schemeLabels(): List<String> = ScentweightModel.schemeLabels()

    /** 评分入围判定：委托模型按分数是否大于 0 判定。 */
    fun hasScore(item: ScoredItem): Boolean = ScentweightModel.hasScore(item)

    /** 取当前统计快照：返回累计值副本。 */
    fun stats(): ScentweightStats = stats

    /** 按本次批次累加；方案次数按当前方案分列；K>0 才计一次 TopK 调用；分数并入聚合列。 */
    private fun bump(
        s: ScentweightStats,
        inputCount: Int,
        invalidCount: Int,
        used: WeightScheme,
        k: Int,
        result: RankingResult,
    ): ScentweightStats {
        val base = s.copy(
            batchCount = s.batchCount + 1,
            itemCount = s.itemCount + inputCount,
            invalidItemCount = s.invalidItemCount + invalidCount,
        )
        val withScheme = when (used) {
            WeightScheme.BALANCED -> base.copy(balancedRuns = base.balancedRuns + 1)
            WeightScheme.DURATION_FIRST -> base.copy(durationFirstRuns = base.durationFirstRuns + 1)
        }
        val batchScore = result.ranked.sumOf { it.score }
        val batchBest = result.ranked.maxOfOrNull { it.score } ?: 0.0
        val withScore = withScheme.copy(
            scoreSum = withScheme.scoreSum + batchScore,
            bestScore = maxOf(withScheme.bestScore, batchBest),
        )
        return if (k > 0) withScore.copy(topKCalls = withScore.topKCalls + 1) else withScore
    }
}
