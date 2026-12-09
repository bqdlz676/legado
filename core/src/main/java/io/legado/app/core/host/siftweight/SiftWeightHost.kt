package io.legado.app.core.host.siftweight

/** 双权重排序宿主：校验→归一化→加权→排名，无状态、不抛异常。 */
class SiftWeightHost {

    /**
     * 校验单批次：标识、净率区间、耗篾非负依次落码。
     * 为什么先校验：非法批次挡在归一化与加权之前，避免越界值除零或污染排名。
     */
    fun validate(batch: SiftBatch): SiftErr {
        if (!batch.isFinite()) return SiftErr.NAN_OR_INFINITE
        if (batch.id.isBlank()) return SiftErr.EMPTY_ID
        if (batch.netRate01 < 0.0 || batch.netRate01 > 1.0) return SiftErr.NET_RATE_OUT_OF_RANGE
        if (batch.stripCostG < 0.0) return SiftErr.COST_NEGATIVE
        return SiftErr.OK
    }

    /** 净率归一化：净率本身已是 0–1 小数，直接取用，不再二次缩放。 */
    fun netScore(netRate01: Double): Double {
        if (!netRate01.isFinite()) return 0.0
        return netRate01.coerceIn(0.0, 1.0)
    }

    /**
     * 耗篾归一化：越低越好，取 (max-cost)/(max-min)。
     * 边界：max==min 时全体给满分 1.0，避免除零；成本无差异时不做惩罚。
     */
    fun costScore(cost: Double, minCost: Double, maxCost: Double): Double {
        if (!cost.isFinite() || cost < 0.0) return 0.0
        if (maxCost <= minCost) return 1.0
        return ((maxCost - cost) / (maxCost - minCost)).coerceIn(0.0, 1.0)
    }

    /** 综合分：两分项按方案权重加权；权重和由方案枚举保证为 1。 */
    fun composite(net: Double, cost: Double, scheme: WeightScheme): Double {
        val netPart = scheme.netWeight * net
        val costPart = scheme.costWeight * cost
        return netPart + costPart
    }

    /**
     * 贡献分解：净段占比与耗段占比按各自加权项除以综合分。
     * 边界：综合分为零时两占比各记 0.5，保证输出确定且占比和为 1。
     */
    fun shares(net: Double, cost: Double, scheme: WeightScheme, composite: Double): Pair<Double, Double> {
        if (composite <= 0.0) return 0.5 to 0.5
        val netPart = scheme.netWeight * net
        val costPart = scheme.costWeight * cost
        return netPart / composite to costPart / composite
    }

    /** 耗篾极值：只取合法批次；空列表回落零，供归一化调用。 */
    fun costRange(batches: List<SiftBatch>): Pair<Double, Double> {
        val valid = batches.filter { validate(it) == SiftErr.OK }
        if (valid.isEmpty()) return 0.0 to 0.0
        val costs = valid.map { it.stripCostG }
        val minCost = costs.minOrNull() ?: return 0.0 to 0.0
        val maxCost = costs.maxOrNull() ?: return 0.0 to 0.0
        return minCost to maxCost
    }

    /**
     * 单批次打分：给定耗篾极值与方案，输出分项、综合分与贡献分解。
     * 为什么收口在一处：排名与复核取同一条打分口径，避免两处各算一遍产生分叉。
     */
    fun score(
        batch: SiftBatch,
        scheme: WeightScheme,
        minCost: Double,
        maxCost: Double
    ): SiftScore {
        val net = netScore(batch.netRate01)
        val cost = costScore(batch.stripCostG, minCost, maxCost)
        val composite = composite(net, cost, scheme)
        val (netShare, costShare) = shares(net, cost, scheme, composite)
        return SiftScore(batch, net, cost, composite, netShare, costShare, 0)
    }

    /**
     * 排序主入口：过滤非法批次→打分→按综合分降序。
     * 同分破平：先比净率，再比标识字典序，保证名次确定可复现。
     */
    fun rank(batches: List<SiftBatch>, scheme: WeightScheme, topK: Int): SiftRankResult {
        val valid = batches.filter { validate(it) == SiftErr.OK }
        if (valid.isEmpty()) return SiftRankResult(scheme, emptyList(), emptyList())
        val (minCost, maxCost) = costRange(valid)
        val scored = valid.map { score(it, scheme, minCost, maxCost) }
        val ordered = scored.sortedWith(
            compareByDescending<SiftScore> { it.composite }
                .thenByDescending { it.netScore }
                .thenBy { it.batch.id }
        )
        val ranked = ordered.mapIndexed { index, s -> s.copy(rank = index + 1) }
        val k = topK.coerceIn(0, ranked.size)
        return SiftRankResult(scheme, ranked, ranked.take(k))
    }

    /** 批量校验：返回非法批次及其错误码，供排产剔除与复核。 */
    fun invalidBatches(batches: List<SiftBatch>): List<Pair<SiftBatch, SiftErr>> =
        batches.mapNotNull { b -> validate(b).let { if (it == SiftErr.OK) null else b to it } }

    /** 方案切换复核：同一批数据在两方案下的得分集合，供统计层对比名次漂移。 */
    fun rankBoth(batches: List<SiftBatch>, topK: Int): Map<WeightScheme, SiftRankResult> {
        return WeightScheme.values().associateWith { rank(batches, it, topK) }
    }

    /** 净率分档：优/良/中/差，阈值按常规排产经验切分，仅作标注不参与加权。 */
    fun netBand(netRate01: Double): String {
        if (!netRate01.isFinite()) return "未知"
        return when {
            netRate01 >= 0.8 -> "优"
            netRate01 >= 0.6 -> "良"
            netRate01 >= 0.4 -> "中"
            else -> "差"
        }
    }

    /** 耗篾分档：低/中/高，按本批成本极值归一；极值相等时全部记中档。 */
    fun costBand(cost: Double, minCost: Double, maxCost: Double): String {
        if (!cost.isFinite() || cost < 0.0) return "未知"
        if (maxCost <= minCost) return "中"
        val ratio = (cost - minCost) / (maxCost - minCost)
        return when {
            ratio <= 0.34 -> "低"
            ratio <= 0.67 -> "中"
            else -> "高"
        }
    }

    /** 料效比：单位耗篾换回的净率；耗篾为零时回落零值，禁止除零。 */
    fun efficiency(netRate01: Double, stripCostG: Double): Double {
        if (!netRate01.isFinite() || !stripCostG.isFinite() || stripCostG <= 0.0) return 0.0
        return netRate01 / stripCostG
    }

    /** TopK 标识切片：只取批次 id，便于报表层与方案对比对齐。 */
    fun topIds(result: SiftRankResult): List<String> =
        result.topK.map { it.batch.id }

    /** 全量名次标识序列：按综合分名次返回，供名次漂移比对使用。 */
    fun rankedIds(result: SiftRankResult): List<String> =
        result.scores.map { it.batch.id }

    /** 方案权重自检：两权之和应为 1，方案扩展时用此方法自查口径。 */
    fun weightSumValid(scheme: WeightScheme): Boolean =
        kotlin.math.abs(scheme.weightSum() - 1.0) <= 1e-9
}
