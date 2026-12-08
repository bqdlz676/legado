package io.legado.app.core.host.cleanweight

import kotlin.math.max
import kotlin.math.min

/**
 * 双权重排序宿主。
 * 纯函数口径：空清单与非法数值返回确定对象，绝不抛异常；归一化分母判零，不做裸除。
 */
object CleanWeightHost {

    // 归一化零阈值：极差小于该值视为全体同值，避免除以一个极小分母放大噪声。
    private const val EPS = 1e-12

    // 清杂率清洗：非有限值置 0，再夹到 0–1；非法不直接丢样本，降级参与排序并打 302 标记。
    private fun sanitizeClean(v: Double): Double {
        if (!v.isFinite()) return 0.0
        return min(max(v, 0.0), 1.0)
    }

    // 耗篾清洗：非有限或负值置 0；负值说明记录有误，按最省篾的一端兜底，不抛异常。
    private fun sanitizeCost(v: Double): Double {
        if (!v.isFinite() || v < 0.0) return 0.0
        return v
    }

    // 合法性标记：原始值非有限或耗篾为负即记坏，供结果 code 落 302。
    private fun isBad(item: CleanItem): Boolean =
        !item.cleanliness.isFinite() || !item.stripCost.isFinite() || item.stripCost < 0.0

    /**
     * 耗篾极差归一化：(cost - min)/(max - min)，归一后越大越费篾。
     * 极差≤EPS 时全体记 0.5：同值样本不互相贬低，耗篾段给中性贡献。
     */
    internal fun normalizeCost(items: List<CleanItem>): Map<String, Double> {
        val costs = items.map { sanitizeCost(it.stripCost) }
        val minCost = costs.minOrNull() ?: 0.0
        val maxCost = costs.maxOrNull() ?: 0.0
        val range = maxCost - minCost
        val out = LinkedHashMap<String, Double>()
        items.forEachIndexed { i, item ->
            out[item.id] = if (range <= EPS) 0.5 else (costs[i] - minCost) / range
        }
        return out
    }

    /**
     * 主入口：按方案算双权重评分，输出全量排名与 TopK。
     * 清杂段=cleanWeight×清杂率；耗篾段=costWeight×(1-耗篾归一)，耗篾越低得分越高。
     * 贡献占比=本段/两段和；段和≤EPS 时两段各记 0.5，避免除零。
     * 名次平手按 id 字典序排，保证同清单重复计算结果一致（幂等）。
     */
    fun evaluate(items: List<CleanItem>, scheme: WeightScheme, k: Int): WeightRanking {
        if (items.isEmpty()) {
            // 空清单：code 301，行与 TopK 均为空表，不做任何归一化。
            return WeightRanking(scheme.name, emptyList(), emptyList(), WEIGHT_ERR_EMPTY)
        }
        val hasBad = items.any { isBad(it) }
        val code = if (hasBad) WEIGHT_ERR_BAD_VALUE else WEIGHT_OK

        val costNorm = normalizeCost(items)
        val scored = items.map { item ->
            val clean = sanitizeClean(item.cleanliness)
            val costN = costNorm[item.id] ?: 0.5
            val cleanPart = scheme.cleanWeight * clean
            val costPart = scheme.costWeight * (1.0 - costN)
            val segmentSum = cleanPart + costPart
            val cleanShare: Double
            val costShare: Double
            if (segmentSum <= EPS) {
                // 两段都接近零：占比对半，避免 0/0；分值仍记 0。
                cleanShare = 0.5
                costShare = 0.5
            } else {
                cleanShare = cleanPart / segmentSum
                costShare = costPart / segmentSum
            }
            ScoreRow(
                id = item.id,
                rank = 0,
                score = segmentSum,
                cleanPart = cleanPart,
                costPart = costPart,
                cleanShare = cleanShare,
                costShare = costShare
            )
        }

        // 排序：总分降序，平手 id 升序；rank 在排定后从 1 起编号。
        val sorted = scored.sortedWith(compareByDescending<ScoreRow> { it.score }.thenBy { it.id })
        val rows = sorted.mapIndexed { index, row -> row.copy(rank = index + 1) }

        // TopK：k 夹到 [0, 清单长度]；k≤0 表示不取前列。
        val safeK = min(max(k, 0), rows.size)
        val topK = rows.take(safeK)
        return WeightRanking(scheme.name, rows, topK, code)
    }

    /**
     * 样本问题清单：逐条标注非有限与负耗篾，不丢样本、不抛异常。
     * 清杂率超出 0–1 会被夹回，不算坏值；只有非有限与负耗篾进问题表。
     */
    fun issuesOf(items: List<CleanItem>): List<ItemIssue> {
        val out = mutableListOf<ItemIssue>()
        for (item in items) {
            if (!item.cleanliness.isFinite()) {
                out.add(ItemIssue(item.id, "清杂率非有限值"))
            }
            if (!item.stripCost.isFinite()) {
                out.add(ItemIssue(item.id, "耗篾非有限值"))
            } else if (item.stripCost < 0.0) {
                out.add(ItemIssue(item.id, "耗篾为负"))
            }
        }
        return out
    }

    /** 评分明细：归一化原值与两段实得分平行列出，供贡献分解复核。 */
    fun detailOf(items: List<CleanItem>, scheme: WeightScheme): List<ScoreDetail> {
        val costNorm = normalizeCost(items)
        return items.map { item ->
            val clean = sanitizeClean(item.cleanliness)
            val costN = costNorm[item.id] ?: 0.5
            ScoreDetail(
                id = item.id,
                cleanNorm = clean,
                costNorm = costN,
                cleanPart = scheme.cleanWeight * clean,
                costPart = scheme.costWeight * (1.0 - costN)
            )
        }
    }

    /** 评分档位：0.7 以上优，0.45–0.7 中，以下差；阈值对应双权重满分约 1.0 的经验分段。 */
    internal fun bandOf(score: Double): ScoreBand = when {
        score >= 0.7 -> ScoreBand.EXCELLENT
        score >= 0.45 -> ScoreBand.FAIR
        else -> ScoreBand.POOR
    }

    /**
     * 两套方案前列漂移：均衡对省篾优先，名单差集单列。
     * 差集只算 id 集合差异，不比较同分先后；空清单返回空名单，不抛异常。
     */
    fun driftBetween(items: List<CleanItem>, k: Int): SchemeDrift {
        val first = evaluate(items, WeightSchemeCatalog.BALANCE, k)
        val second = evaluate(items, WeightSchemeCatalog.STRIP_FIRST, k)
        val firstIds = first.topK.map { it.id }
        val secondIds = second.topK.map { it.id }
        return SchemeDrift(
            firstScheme = first.schemeName,
            secondScheme = second.schemeName,
            firstTop = firstIds,
            secondTop = secondIds,
            onlyInFirst = firstIds.filterNot { it in secondIds },
            onlyInSecond = secondIds.filterNot { it in firstIds }
        )
    }

    /** 权重和：两段权重相加，供上层校验方案是否配比失衡；不必为 1，分解占比另行归一。 */
    fun weightSum(scheme: WeightScheme): Double = scheme.cleanWeight + scheme.costWeight

    /** 按 id 取名次：查不到返回 -1，不抛异常；名次从 1 起。 */
    fun rankOf(ranking: WeightRanking, id: String): Int =
        ranking.rows.firstOrNull { it.id == id }?.rank ?: -1

    /** 按 id 取分值：查不到返回 0.0，供单点核对。 */
    fun scoreOf(ranking: WeightRanking, id: String): Double =
        ranking.rows.firstOrNull { it.id == id }?.score ?: 0.0

    /** 方案是否对称：两段权重差小于 0.05 视为均衡配比，用于区分经验方案与偏置方案。 */
    fun isBalancedScheme(scheme: WeightScheme): Boolean =
        kotlin.math.abs(scheme.cleanWeight - scheme.costWeight) < 0.05

    /** 清单样本总数：空表为 0，供报表与问题清单对账。 */
    fun itemCount(items: List<CleanItem>): Int = items.size

    /** 坏样本数：与 issuesOf 同口径，供一眼看出清单清洗量。 */
    fun badItemCount(items: List<CleanItem>): Int = issuesOf(items).size

    /** 可用方案数：目录内两套权重方案，供方案选择器列项。 */
    fun schemeCount(): Int = 2

    /** 方案名清单：均衡与省篾优先，顺序固定，供下拉控件逐项渲染。 */
    fun schemeNames(): List<String> =
        listOf(WeightSchemeCatalog.BALANCE.name, WeightSchemeCatalog.STRIP_FIRST.name)

    /** 便捷重载：按方案名取方案，k 缺省取前 3。 */
    fun evaluate(items: List<CleanItem>, schemeName: String, k: Int = 3): WeightRanking =
        evaluate(items, WeightSchemeCatalog.byName(schemeName), k)
}
