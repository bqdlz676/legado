package io.legado.app.core.host.letterfitweight

/**
 * 双权重排序主机：按所选权重方案计算匾品总分，输出降序名次、TopK 与双段贡献分解。
 * 口径约定：分数先钳制到 0–1；总分接近零时贡献占比平分；空输入返回空表，不抛异常。
 */
class LetterfitWeightHost {

    /**
     * 按方案计算单条总分。
     * 均衡段直接取均衡度；金箔段取用量反向值，用量越低得分越高，符合省金取向。
     */
    fun scoreOf(item: LetterfitWeightItem, scheme: WeightScheme): Double {
        val (balanceWeight, goldWeight) = weightsOf(scheme)
        val balancePart = balanceWeight * clamp01(item.balance)
        val goldPart = goldWeight * goldGoodness(item.gold)
        return balancePart + goldPart
    }

    /**
     * 排序主入口。
     * @param items 待排匾品
     * @param k 取前 K 条；越界自动钳到条目数
     * @param scheme 权重方案
     * @return 排序后的名次列表；空输入返回空表。
     */
    fun rank(items: List<LetterfitWeightItem>, k: Int, scheme: WeightScheme): List<LetterfitWeightRank> {
        // 空输入短路：不产生名次，也不做除零计算。
        if (items.isEmpty()) return emptyList()
        // 先逐条算总分与贡献占比，排序只在结果列表上进行。
        val scored = items.map { item ->
            val total = scoreOf(item, scheme)
            val (balanceShare, goldShare) = shareOf(item, scheme, total)
            LetterfitWeightRank(
                id = item.id,
                totalScore = total,
                balanceShare = balanceShare,
                goldShare = goldShare,
                rank = 0,
                balance = clamp01(item.balance),
                gold = clamp01(item.gold)
            )
        }
        // 总分降序；同分按标识升序兜底，保证重复排序结果稳定可复现。
        val ordered = scored.sortedWith(
            compareByDescending<LetterfitWeightRank> { it.totalScore }.thenBy { it.id }
        )
        // 名次从 1 起连续编号，便于下游按名次取 TopK。
        val withRank = ordered.mapIndexed { index, rank -> rank.copy(rank = index + 1) }
        // K 值钳制：负数归 0，超过条目数归全部条目。
        val limit = k.coerceIn(0, withRank.size)
        return if (limit == 0) emptyList() else withRank.take(limit)
    }

    /** 取 TopK 的语义化入口，内部复用同一套排序口径。 */
    fun topK(items: List<LetterfitWeightItem>, k: Int, scheme: WeightScheme): List<LetterfitWeightRank> {
        return rank(items, k, scheme)
    }

    /**
     * 对比两套方案的名次反转对数：相对顺序在两方案之间不一致的条目对数量。
     * 用途：判断换方案是否会大幅改动推荐顺序；反转越多说明两取向分歧越大。
     */
    fun inversionBetweenSchemes(items: List<LetterfitWeightItem>): Int {
        // 空或单条无对可比，反转数为零。
        if (items.size < 2) return 0
        val orderA = rank(items, items.size, WeightScheme.BALANCE_FIRST).map { it.id }
        val orderB = rank(items, items.size, WeightScheme.GOLD_SAVER).map { it.id }
        // 记录每个 id 在方案 B 中的名次，便于按方案 A 顺序逐对比较。
        val positionB = orderB.mapIndexed { index, id -> id to index }.toMap()
        var inversions = 0
        // 双重循环数逆序对：A 中靠前的条目在 B 中反而靠后，记一次反转。
        for (i in orderA.indices) {
            for (j in i + 1 until orderA.size) {
                val posI = positionB[orderA[i]] ?: 0
                val posJ = positionB[orderA[j]] ?: 0
                if (posI > posJ) inversions += 1
            }
        }
        return inversions
    }

    /** 逐条得分明细：返回两段加权分与合计，等价于排序所用总分，便于对账。 */
    fun breakdown(item: LetterfitWeightItem, scheme: WeightScheme): ScoreBreakdown {
        val (balanceWeight, goldWeight) = weightsOf(scheme)
        val balancePart = balanceWeight * clamp01(item.balance)
        val goldPart = goldWeight * goldGoodness(item.gold)
        return ScoreBreakdown(balancePart = balancePart, goldPart = goldPart, total = balancePart + goldPart)
    }

    /** 金箔节约量：用量系数越低节约越多，取值零到一，供省金口径单独参考。 */
    fun goldSaving(item: LetterfitWeightItem): Double {
        return LetterfitWeightSpec.SCORE_CEIL - clamp01(item.gold)
    }

    /** 两条名次之差的绝对值：名次越接近，两匾品推荐位序越接近。 */
    fun rankDelta(left: LetterfitWeightRank, right: LetterfitWeightRank): Int {
        return kotlin.math.abs(left.rank - right.rank)
    }

    /** 一批条目中的最高分；空列表回零。 */
    fun topScore(items: List<LetterfitWeightItem>, scheme: WeightScheme): Double {
        if (items.isEmpty()) return 0.0
        return items.maxOf { scoreOf(it, scheme) }
    }

    /** 方案中文标签：用于结果展示与日志留痕，不参与打分。 */
    fun schemeLabel(scheme: WeightScheme): String {
        return when (scheme) {
            WeightScheme.BALANCE_FIRST -> "均衡优先"
            WeightScheme.GOLD_SAVER -> "省金优先"
        }
    }

    /** 分数越界钳制后的条目副本：保留原标识，分数边界归一，供入库前清洗。 */
    fun clampItem(item: LetterfitWeightItem): LetterfitWeightItem {
        return LetterfitWeightItem(
            id = item.id,
            balance = clamp01(item.balance),
            gold = clamp01(item.gold)
        )
    }

    /** 一批条目的得分序列：与排序总分同源，供统计侧逐分核对。 */
    fun scoreList(items: List<LetterfitWeightItem>, scheme: WeightScheme): List<Double> {
        return items.map { scoreOf(it, scheme) }
    }

    /** 一批条目平均分：空列表回零，供方案间横向比较。 */
    fun averageScore(items: List<LetterfitWeightItem>, scheme: WeightScheme): Double {
        if (items.isEmpty()) return 0.0
        return scoreList(items, scheme).average()
    }

    /** 判断某条目是否为当前方案第一名：空列表返回假。 */
    fun isTopItem(item: LetterfitWeightItem, items: List<LetterfitWeightItem>, scheme: WeightScheme): Boolean {
        val top = rank(items, 1, scheme).firstOrNull() ?: return false
        return top.id == item.id
    }

    /** 方案权重表：返回均衡段与金箔段权重，供展示层标注当前取向。 */
    fun weightTable(scheme: WeightScheme): Pair<Double, Double> {
        return weightsOf(scheme)
    }

    /** 金箔耗量：钳制后的用量系数，越高越费金，与节约度互为反向。 */
    fun goldWaste(item: LetterfitWeightItem): Double {
        return clamp01(item.gold)
    }

    /** 得分极差：最高分减最低分，反映这批匾品的得分拉开程度。 */
    fun scoreRange(items: List<LetterfitWeightItem>, scheme: WeightScheme): Double {
        val scores = scoreList(items, scheme)
        if (scores.isEmpty()) return 0.0
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /** 按方案取双段权重；新增方案只需在此补分支。 */
    private fun weightsOf(scheme: WeightScheme): Pair<Double, Double> {
        return when (scheme) {
            WeightScheme.BALANCE_FIRST -> Pair(
                LetterfitWeightSpec.BALANCE_FIRST_BALANCE_WEIGHT,
                LetterfitWeightSpec.BALANCE_FIRST_GOLD_WEIGHT
            )
            WeightScheme.GOLD_SAVER -> Pair(
                LetterfitWeightSpec.GOLD_SAVER_BALANCE_WEIGHT,
                LetterfitWeightSpec.GOLD_SAVER_GOLD_WEIGHT
            )
        }
    }

    /** 金箔反向得分：用量越低越好，故取 1 减用量系数。 */
    private fun goldGoodness(gold: Double): Double {
        return LetterfitWeightSpec.SCORE_CEIL - clamp01(gold)
    }

    /** 贡献占比分解：各段加权得分除以总分；总分接近零时两段平分，禁止除零。 */
    private fun shareOf(item: LetterfitWeightItem, scheme: WeightScheme, total: Double): Pair<Double, Double> {
        val (balanceWeight, goldWeight) = weightsOf(scheme)
        val balancePart = balanceWeight * clamp01(item.balance)
        val goldPart = goldWeight * goldGoodness(item.gold)
        // 总分小于等于容差时无法按比例切分，两段各记一半，避免占比为 NaN。
        if (total <= 1e-12) return Pair(0.5, 0.5)
        return Pair(balancePart / total, goldPart / total)
    }

    /** 分数钳制到 0–1：越界输入不截断成异常，而是按边界值参与计算。 */
    private fun clamp01(value: Double): Double {
        if (!value.isFinite()) return LetterfitWeightSpec.SCORE_FLOOR
        return value.coerceIn(LetterfitWeightSpec.SCORE_FLOOR, LetterfitWeightSpec.SCORE_CEIL)
    }
}
