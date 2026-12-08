package io.legado.app.core.host.loadbearingweight

/**
 * 双权重排序门面：对外收条目列表与权重方案，出排序结果与 TopK。
 * Host 无可变状态；同条目同方案重复排序等值（幂等）。
 * 适用条件：批次内承重比口径一致；耗篾为同单位用料量，不归一化不可跨批比。
 */
class LoadbearingweightHost {

    /** 排序入口：方案可切，TopK 条数由调用方给定，越界自动截断。 */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, topK: Int): RankingResult {
        return WeightRankCalc.rank(items, scheme, topK)
    }

    /** 幂等自检：同条目同方案连排两次，全量条目结构等值。 */
    fun rankTwice(
        items: List<WeightItem>,
        scheme: WeightScheme,
        topK: Int
    ): Pair<RankingResult, RankingResult> {
        val first = rank(items, scheme, topK)
        val second = rank(items, scheme, topK)
        return first to second
    }

    /** 结果汇总：把一次排序结果交给统计层聚合。 */
    fun summarize(result: RankingResult): LoadbearingweightStats {
        return LoadbearingweightStats.from(result)
    }
}
