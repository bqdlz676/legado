package io.legado.app.core.host.cordbundleweight

/**
 * 双权重批次统计宿主。
 *
 * 统计基于原始藏品与榜单两段：保存状态按类计数，
 * 总分均值与极值只算入榜藏品，空榜记零不除零。
 */
class CordBundleWeightStats {

    /** 批次汇总：藏品数、各保存状态计数、入榜均分与最高总分。 */
    data class WeightBatchStats(
        val itemCount: Int,
        val intactCount: Int,
        val damagedCount: Int,
        val lostCount: Int,
        val rankedCount: Int,
        val averageTotal: Double,
        val maxTotal: Double,
        val minTotal: Double
    )

    /**
     * 汇总藏品清单与榜单。
     *
     * 适用条件：items 与 ranking 均可为空；空榜时均分、极值记 0。
     */
    fun summarize(items: List<WeightItem>, ranking: WeightRanking): WeightBatchStats {
        val intact = items.count { it.preservation == Preservation.INTACT }
        val damaged = items.count { it.preservation == Preservation.DAMAGED }
        val lost = items.count { it.preservation == Preservation.LOST }
        val totals = ranking.scores.map { it.total }
        val average = if (totals.isEmpty()) 0.0 else totals.average()
        val maxTotal = if (totals.isEmpty()) 0.0 else totals.max()
        val minTotal = if (totals.isEmpty()) 0.0 else totals.min()
        return WeightBatchStats(
            itemCount = items.size,
            intactCount = intact,
            damagedCount = damaged,
            lostCount = lost,
            rankedCount = totals.size,
            averageTotal = average,
            maxTotal = maxTotal,
            minTotal = minTotal
        )
    }

    /** 字数贡献段均值：看篇幅驱动占比；入榜为空记 0。 */
    fun averageCharPart(ranking: WeightRanking): Double {
        if (ranking.scores.isEmpty()) return 0.0
        return ranking.scores.map { it.charPart }.average()
    }

    /** 保存贡献段均值：看保存驱动占比；入榜为空记 0。 */
    fun averagePreservePart(ranking: WeightRanking): Double {
        if (ranking.scores.isEmpty()) return 0.0
        return ranking.scores.map { it.preservePart }.average()
    }

    /** 字数段整体占比：两段均值之和为分母，空榜记 0。 */
    fun charShare(ranking: WeightRanking): Double {
        val char = averageCharPart(ranking)
        val preserve = averagePreservePart(ranking)
        val sum = char + preserve
        if (sum <= 0.0) return 0.0
        return char / sum
    }

    /** 保存段整体占比：与字数段互补，和为 1（非空榜时）。 */
    fun preserveShare(ranking: WeightRanking): Double {
        val char = averageCharPart(ranking)
        val preserve = averagePreservePart(ranking)
        val sum = char + preserve
        if (sum <= 0.0) return 0.0
        return preserve / sum
    }

    /** 保存状态占比全表：藏品为空时各状态记 0。 */
    fun preservationRatio(items: List<WeightItem>): Map<Preservation, Double> {
        if (items.isEmpty()) return Preservation.values().associateWith { 0.0 }
        return Preservation.values().associateWith { state ->
            items.count { it.preservation == state }.toDouble() / items.size
        }
    }

    /** 贡献分解核对：每件两段之和应等于总分，供验收逐条比对。 */
    fun decomposeCheck(ranking: WeightRanking): Map<String, Boolean> {
        return ranking.scores.associate { score ->
            val sum = score.charPart + score.preservePart
            score.itemId to (kotlin.math.abs(sum - score.total) < 1.0E-4)
        }
    }

    /** 入榜覆盖率：入榜件数占藏品数比例；无藏品记 0。 */
    fun coverage(items: List<WeightItem>, ranking: WeightRanking): Double {
        if (items.isEmpty()) return 0.0
        return ranking.rankedCount.toDouble() / items.size
    }

    /** 各状态计数全表：与枚举顺序一致。 */
    fun preservationCounts(items: List<WeightItem>): Map<Preservation, Int> {
        return Preservation.values().associateWith { state ->
            items.count { it.preservation == state }
        }
    }

    /** 入榜总分跨度：榜首减榜末；入榜不足两件记 0。 */
    fun scoreSpread(ranking: WeightRanking): Double {
        if (ranking.scores.size < 2) return 0.0
        return ranking.scores.maxByOrNull { it.total }!!.total -
            ranking.scores.minByOrNull { it.total }!!.total
    }

    /** 完璧藏品清单：供优先刊印或修复排期。 */
    fun intactItems(items: List<WeightItem>): List<WeightItem> {
        return items.filter { it.preservation == Preservation.INTACT }
    }

    /** 散佚藏品清单：只存著录，供补录核对。 */
    fun lostItems(items: List<WeightItem>): List<WeightItem> {
        return items.filter { it.preservation == Preservation.LOST }
    }

    /** 入榜编号集合：供与原清单对账，缺漏可查。 */
    fun rankedIdSet(ranking: WeightRanking): Set<String> {
        return ranking.scores.map { it.itemId }.toSet()
    }

    /** 各状态藏品清单：状态到藏品列表，供分层刊印。 */
    fun itemsByState(items: List<WeightItem>): Map<Preservation, List<WeightItem>> {
        return Preservation.values().associateWith { state ->
            items.filter { it.preservation == state }
        }
    }

    /** 藏品字数总和：负字数已在藏品侧兜底为零。 */
    fun totalChars(items: List<WeightItem>): Long {
        return items.sumOf { it.safeChars }
    }
}
