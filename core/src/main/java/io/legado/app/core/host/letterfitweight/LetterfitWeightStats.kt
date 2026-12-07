package io.legado.app.core.host.letterfitweight

/**
 * 双权重排序统计主机：对排序结果做均分与占比汇总，并辅助核对方案分歧。
 * 统计只读排序结果；空结果给零值快照，禁止抛异常。
 */
class LetterfitWeightStats {

    /** 排序结果汇总快照。 */
    data class Snapshot(
        val count: Int,
        val top1Id: String,
        val avgScore: Double,
        val avgBalanceShare: Double,
        val avgGoldShare: Double,
        val sharesSumNearOne: Boolean
    )

    /**
     * 汇总一条排序列表。
     * 占比和接近一用于校核贡献分解是否自洽；容差内即视为通过。
     */
    fun summarize(ranks: List<LetterfitWeightRank>): Snapshot {
        // 空结果零值快照，top1 留空串。
        if (ranks.isEmpty()) {
            return Snapshot(0, "", 0.0, 0.0, 0.0, true)
        }
        // 平均分：全部名次条目的总分中枢。
        val avgScore = ranks.map { it.totalScore }.average()
        // 平均均衡段占比与金箔段占比，用于判断该方案偏向哪一段。
        val avgBalance = ranks.map { it.balanceShare }.average()
        val avgGold = ranks.map { it.goldShare }.average()
        // 逐条占比和都应接近一；任一偏差超限则标记不自洽。
        val nearOne = ranks.all {
            val sum = it.balanceShare + it.goldShare
            sum >= 1.0 - 1e-9 && sum <= 1.0 + 1e-9
        }
        return Snapshot(
            count = ranks.size,
            top1Id = ranks.first().id,
            avgScore = avgScore,
            avgBalanceShare = avgBalance,
            avgGoldShare = avgGold,
            sharesSumNearOne = nearOne
        )
    }

    /** 统计总分高于阈值的条目数：用于识别匾品中的上品。 */
    fun countAboveScore(ranks: List<LetterfitWeightRank>, threshold: Double): Int {
        return ranks.count { it.totalScore >= threshold }
    }

    /** 取指定名次区间的条目标识；名次越界返回空表。 */
    fun idsInRange(ranks: List<LetterfitWeightRank>, from: Int, to: Int): List<String> {
        return ranks.filter { it.rank in from..to }.map { it.id }
    }

    /**
     * 方案分歧核对：两方案反转对数越大，取向分歧越大；内部委托排序主机计算。
     */
    fun schemeDivergence(items: List<LetterfitWeightItem>): Int {
        return LetterfitWeightHost().inversionBetweenSchemes(items)
    }

    /** 平均原始均衡度：反映这批匾品布排均匀程度的中枢。 */
    fun avgBalanceScore(ranks: List<LetterfitWeightRank>): Double {
        if (ranks.isEmpty()) return 0.0
        return ranks.map { it.balance }.average()
    }

    /** 平均金箔节约度：一减平均用量，供省金口径汇总。 */
    fun avgGoldSaving(ranks: List<LetterfitWeightRank>): Double {
        if (ranks.isEmpty()) return 0.0
        return ranks.map { LetterfitWeightSpec.SCORE_CEIL - it.gold }.average()
    }

    /** 取前 K 条条目标识；K 越界自动钳到列表长度。 */
    fun topIds(ranks: List<LetterfitWeightRank>, k: Int): List<String> {
        if (ranks.isEmpty() || k <= 0) return emptyList()
        return ranks.take(k.coerceAtMost(ranks.size)).map { it.id }
    }

    /** 均衡段平均占比：判断当前方案的得分是否主要由均衡度支撑。 */
    fun balanceShareAverage(ranks: List<LetterfitWeightRank>): Double {
        if (ranks.isEmpty()) return 0.0
        return ranks.map { it.balanceShare }.average()
    }

    /** 低于阈值的条目数：与上品数互补，识别待改进匾品。 */
    fun belowScoreCount(ranks: List<LetterfitWeightRank>, threshold: Double): Int {
        return ranks.count { it.totalScore < threshold }
    }

    /** 结果条目标识集合：回源核对用，忽略名次顺序。 */
    fun idSet(ranks: List<LetterfitWeightRank>): Set<String> {
        return ranks.map { it.id }.toSet()
    }

    /** 名次跨度：最末名次减最出名次，反映结果名单的拉开程度。 */
    fun rankSpread(ranks: List<LetterfitWeightRank>): Int {
        if (ranks.isEmpty()) return 0
        return ranks.maxOf { it.rank } - ranks.minOf { it.rank }
    }

    /** 均衡段占优条目数：均衡段贡献大于金箔段的条目，偏向均匀布排。 */
    fun balanceBiasCount(ranks: List<LetterfitWeightRank>): Int {
        return ranks.count { it.balanceShare > it.goldShare }
    }

    /** 平均金箔耗量：钳制后用量系数的中枢，与节约度互为反向参考。 */
    fun averageGoldWaste(ranks: List<LetterfitWeightRank>): Double {
        if (ranks.isEmpty()) return 0.0
        return ranks.map { it.gold }.average()
    }

    /** 榜首名次标识：等价快照 top1Id，供名次侧单独取用。 */
    fun topRankId(ranks: List<LetterfitWeightRank>): String {
        return ranks.firstOrNull()?.id ?: ""
    }

    /** 两方案榜首标识对比：返回两个方案各自第一名，便于人工核对分歧。 */
    fun schemeTopPair(items: List<LetterfitWeightItem>): Pair<String, String> {
        val host = LetterfitWeightHost()
        val balanceTop = host.rank(items, 1, WeightScheme.BALANCE_FIRST).firstOrNull()?.id ?: ""
        val goldTop = host.rank(items, 1, WeightScheme.GOLD_SAVER).firstOrNull()?.id ?: ""
        return Pair(balanceTop, goldTop)
    }

    /** 两方案第一名是否一致：一致说明头号匾品在两种取向下都最稳。 */
    fun top1Agrees(items: List<LetterfitWeightItem>): Boolean {
        if (items.isEmpty()) return false
        val firstBalance = LetterfitWeightHost().rank(items, 1, WeightScheme.BALANCE_FIRST).firstOrNull()?.id
        val firstGold = LetterfitWeightHost().rank(items, 1, WeightScheme.GOLD_SAVER).firstOrNull()?.id
        return firstBalance != null && firstBalance == firstGold
    }

    /** 幂等核对：两快照各字段相等才视为重复汇总一致。 */
    fun sameSnapshot(a: Snapshot, b: Snapshot): Boolean {
        return a.count == b.count &&
            a.top1Id == b.top1Id &&
            a.avgScore == b.avgScore &&
            a.avgBalanceShare == b.avgBalanceShare &&
            a.avgGoldShare == b.avgGoldShare &&
            a.sharesSumNearOne == b.sharesSumNearOne
    }
}
