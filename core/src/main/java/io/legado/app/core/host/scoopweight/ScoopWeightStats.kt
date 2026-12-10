package io.legado.app.core.host.scoopweight

/**
 * 双权重排序批量统计（weight 包统计层）。
 * 关注两件事：两套方案 TopK 重合度，以及总分在承重段/精度段之间的总体倾斜。
 */

/**
 * @param total 器物总数。
 * @param topK 本次对照取的前 K 名。
 * @param overlapCount 两方案 TopK 中同时出现的器物数。
 * @param overlapRate 重合度 = 重合数 / TopK；K 为 0 时记 0。
 * @param loadSegmentTotal 全表承重段得分合计。
 * @param precSegmentTotal 全表精度段得分合计。
 * @param scoreSpread 总分极差（最高减最低）；不足两条记 0。
 * @param topIdsA 方案 A 的 TopK 标识列表。
 * @param topIdsB 方案 B 的 TopK 标识列表。
 */
data class ScoopWeightStats(
    val total: Int,
    val topK: Int,
    val overlapCount: Int,
    val overlapRate: Double,
    val loadSegmentTotal: Double,
    val precSegmentTotal: Double,
    val scoreSpread: Double,
    val topIdsA: List<String>,
    val topIdsB: List<String>,
) {

    companion object {
        /** 空表兜底：全零空表，不返 null。 */
        val EMPTY = ScoopWeightStats(
            total = 0,
            topK = 0,
            overlapCount = 0,
            overlapRate = 0.0,
            loadSegmentTotal = 0.0,
            precSegmentTotal = 0.0,
            scoreSpread = 0.0,
            topIdsA = emptyList(),
            topIdsB = emptyList(),
        )
    }
}

/**
 * 对照两套方案生成统计。
 * @param items 器物表。
 * @param topK 对照前 K 名；小于等于 0 按 1 处理避免空对照失真。
 */
fun summarizeWeight(items: List<ScoopWeightItem>, topK: Int, host: ScoopWeightHost): ScoopWeightStats {
    if (items.isEmpty()) {
        return ScoopWeightStats.EMPTY
    }
    val safeK = if (topK <= 0) 1 else topK
    val (rankedA, rankedB) = host.rankByBothSchemes(items)
    val topA = host.takeTopK(items, safeK, SCHEME_LOAD_FIRST)
    val topB = host.takeTopK(items, safeK, SCHEME_PRECISION_FIRST)
    val idsA = topA.map { it.item.id }.toSet()
    val idsB = topB.map { it.item.id }.toSet()
    val overlap = idsA.intersect(idsB).size
    val loadTotal = rankedA.sumOf { it.loadSegment }
    val precTotal = rankedA.sumOf { it.precSegment }
    val spread = scoreSpread(rankedA)
    return ScoopWeightStats(
        total = items.size,
        topK = safeK,
        overlapCount = overlap,
        overlapRate = overlap.toDouble() / safeK,
        loadSegmentTotal = loadTotal,
        precSegmentTotal = precTotal,
        scoreSpread = spread,
        topIdsA = topA.map { it.item.id },
        topIdsB = topB.map { it.item.id },
    )
}

/** 总分极差：单条样本极差记 0；空表记 0。 */
fun scoreSpread(ranked: List<ScoopWeightRanked>): Double {
    if (ranked.size <= 1) {
        return 0.0
    }
    return ranked.maxOf { it.totalScore } - ranked.minOf { it.totalScore }
}

/** 承重段占比：两段合计为分母，合计为 0 时记 0，避免除零。 */
fun loadSegmentShare(ranked: List<ScoopWeightRanked>): Double {
    val load = ranked.sumOf { it.loadSegment }
    val prec = ranked.sumOf { it.precSegment }
    val total = load + prec
    return if (total > 0.0) load / total else 0.0
}

/** 全表平均分；空表记 0，避免除零。 */
fun averageScore(ranked: List<ScoopWeightRanked>): Double {
    if (ranked.isEmpty()) {
        return 0.0
    }
    return ranked.sumOf { it.totalScore } / ranked.size
}

/** 取前 K 名标识；K 小于等于 0 或超出表长按表长截断，返回确定列表。 */
fun topIds(ranked: List<ScoopWeightRanked>, topK: Int): List<String> {
    if (topK <= 0 || ranked.isEmpty()) {
        return emptyList()
    }
    return ranked.take(topK).map { it.item.id }
}

/**
 * 两方案头名是否一致。
 * 头名一致说明两套权重都认可同一器物；空表记 false，不冒认共识。
 */
fun firstPlaceAgreement(rankedA: List<ScoopWeightRanked>, rankedB: List<ScoopWeightRanked>): Boolean {
    val firstA = rankedA.firstOrNull()?.item?.id
    val firstB = rankedB.firstOrNull()?.item?.id
    return firstA != null && firstA == firstB
}

/** 两段得分合计：与总分合计互为核对，偏差应在浮点误差内。 */
fun segmentGrandTotal(ranked: List<ScoopWeightRanked>): Double {
    return ranked.sumOf { it.loadSegment + it.precSegment }
}

/** 全表平均承重段得分；空表记 0。 */
fun averageLoadSegment(ranked: List<ScoopWeightRanked>): Double {
    if (ranked.isEmpty()) {
        return 0.0
    }
    return ranked.sumOf { it.loadSegment } / ranked.size
}

/** 全表平均精度段得分；空表记 0。 */
fun averagePrecisionSegment(ranked: List<ScoopWeightRanked>): Double {
    if (ranked.isEmpty()) {
        return 0.0
    }
    return ranked.sumOf { it.precSegment } / ranked.size
}

/** TopK 标识集合：重合度判断用集合，避免列表逐项 contains 的顺序干扰。 */
fun topKSet(ranked: List<ScoopWeightRanked>, topK: Int): Set<String> {
    return topIds(ranked, topK).toSet()
}

/** 承重段最高的记录；空表返回 null，调用方判空。 */
fun highestLoadEntry(ranked: List<ScoopWeightRanked>): ScoopWeightRanked? {
    return ranked.maxByOrNull { it.loadSegment }
}

/** 精度段最高的记录；空表返回 null，调用方判空。 */
fun highestPrecisionEntry(ranked: List<ScoopWeightRanked>): ScoopWeightRanked? {
    return ranked.maxByOrNull { it.precSegment }
}

/** 榜首记录；空表返回 null，头名共识判断先用它取值。 */
fun firstEntry(ranked: List<ScoopWeightRanked>): ScoopWeightRanked? {
    return ranked.firstOrNull()
}

/** 同分并列的组数：总分相同的条目归一组，组数越少排名越拉开。 */
fun tieGroups(ranked: List<ScoopWeightRanked>): Int {
    return ranked.groupBy { it.totalScore }.size
}

/** 排名末位记录；空表返回 null，兜底展示时用。 */
fun lastEntry(ranked: List<ScoopWeightRanked>): ScoopWeightRanked? {
    return ranked.lastOrNull()
}
