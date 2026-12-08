package io.legado.app.core.host.smokeweight

/**
 * 双权重排序宿主：按香气度数与燃速耐燃度加权打分，输出 TopK 与逐贡献分解。
 * 两套方案在入口切换；非法条目先筛除，筛空再回错误码，全程不抛异常。
 * 为什么这样做：打分与筛除规则收口在本类，壳层只交条目与方案、不就地改名次；
 * 纯 JVM 口径，不读系统钟、不依赖平台类型。
 */
class SmokeWeightHost {

    private var stats = SmokeWeightStats()

    /**
     * 对条目排序并取前 K。
     * @param items 待排香品；@param K 交付条数；@param scheme 权重方案
     * @return 非空结果外壳；错误分支 ranks 为空列表
     */
    fun rank(items: List<SmokeItem>, k: Int, scheme: WeightScheme): SmokeWeightResult {
        if (items.isEmpty()) {
            val empty = SmokeWeightResult(
                ranks = emptyList(),
                errorCode = SmokeWeightError.ERR_EMPTY,
                scheme = scheme,
                eligibleCount = 0,
                droppedCount = 0
            )
            stats = stats.append(empty, items.size)
            return empty
        }

        if (k <= 0) {
            val badK = SmokeWeightResult(
                ranks = emptyList(),
                errorCode = SmokeWeightError.ERR_INVALID_K,
                scheme = scheme,
                eligibleCount = 0,
                droppedCount = items.count { !SmokeWeightMath.isValid(it) }
            )
            stats = stats.append(badK, items.size)
            return badK
        }

        val eligible = items.filter { SmokeWeightMath.isValid(it) }
        val dropped = items.size - eligible.size
        if (eligible.isEmpty()) {
            val allBad = SmokeWeightResult(
                ranks = emptyList(),
                errorCode = SmokeWeightError.ERR_ALL_INVALID,
                scheme = scheme,
                eligibleCount = 0,
                droppedCount = dropped
            )
            stats = stats.append(allBad, items.size)
            return allBad
        }

        val maxFragrance = eligible.maxOf { it.fragrance }
        val maxBurnRate = eligible.maxOf { it.burnRate }

        // 先算每条总分与分量，再排序；并列时按 id 升序兜底，保证同输入结果稳定可复现。
        val scored = eligible.map { item ->
            val parts = SmokeWeightMath.score(item, maxFragrance, maxBurnRate, scheme)
            ScoredEntry(item.id, parts)
        }.sortedWith(compareByDescending<ScoredEntry> { it.parts.composite }.thenBy { it.id })

        val topCount = minOf(k, scored.size)
        val ranks = scored.take(topCount).mapIndexed { index, entry ->
            val p = entry.parts
            SmokeRank(
                rank = index + 1,
                id = entry.id,
                composite = p.composite,
                fragranceShare = p.shareF,
                burnRateShare = p.shareB,
                normFragrance = p.normF,
                normBurnRate = p.normB,
                percentFragrance = p.percentF,
                percentBurnRate = p.percentB,
                scheme = scheme
            )
        }

        val ok = SmokeWeightResult(
            ranks = ranks,
            errorCode = SmokeWeightError.OK,
            scheme = scheme,
            eligibleCount = eligible.size,
            droppedCount = dropped
        )
        stats = stats.append(ok, items.size)
        return ok
    }

    /** 取一次结果的摘要：榜首与均分，供列表页快速呈现。 */
    fun summarize(result: SmokeWeightResult): SmokeSummary {
        val top = result.ranks.firstOrNull()
        val average = if (result.ranks.isEmpty()) 0.0 else {
            result.ranks.sumOf { it.composite } / result.ranks.size
        }
        return SmokeSummary(
            topId = top?.id ?: "",
            topComposite = top?.composite ?: 0.0,
            averageComposite = average,
            eligibleCount = result.eligibleCount,
            scheme = result.scheme
        )
    }

    /**
     * 两套方案并排排序：同一份条目各跑一遍，返回成对结果。
     * 适用条件：需要对比“偏重香气”与“偏重燃速”的名次差异时调用，不修改入表条目。
     */
    fun compareSchemes(items: List<SmokeItem>, k: Int): Pair<SmokeWeightResult, SmokeWeightResult> {
        val flame = rank(items, k, WeightScheme.FLAME_FIRST)
        val smoke = rank(items, k, WeightScheme.SMOKE_FIRST)
        return flame to smoke
    }

    /** 读取当前统计快照；快照不随后续排序变动。 */
    fun snapshot(): SmokeWeightStats = stats

    /** 清空累计计数，权重方案口径保持不变。 */
    fun reset() {
        stats = SmokeWeightStats()
    }

    /** 内部打分条目：只在排序过程中承载分量，不对外暴露。 */
    private data class ScoredEntry(
        val id: String,
        val parts: SmokeWeightMath.ScoredParts
    )
}
