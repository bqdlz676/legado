package io.legado.app.core.host.capacweight


/**
 * 双权重排序主机。
 *
 * 排序流程：先筛出合法条目 → 批内归一化容水比与耗泥量 → 按所选方案加权得综合分
 * → 降序排列并分解两段贡献占比 → 截取 TopK。
 * 为什么先批内归一化：两项原始量纲不同（mL/g 与 g），不归一化直接加权会让量大的
 * 一项压住另一项；以批内极值作基准，使两项都落在 [0,1] 区间再加权。
 */
class CapacWeightHost {

    /**
     * 对瓮件列表按双权重排序。
     *
     * @param items 待排序条目。
     * @param scheme 权重方案（均衡 / 省泥优先）。
     * @param k 取前 K 条；k ≤ 0 返回空 TopK，k 超过条目数则取全部。
     * @return 排序结果；空批或全非法返回带错误码的空结果，不抛异常、不返回 null。
     */
    fun rank(items: List<VatWeightItem>, scheme: WeightScheme, k: Int): CapacWeightResult {
        if (items.isEmpty()) {
            return CapacWeightResult(
                ranked = emptyList(),
                topK = emptyList(),
                scheme = scheme,
                errorCode = CapacWeightResult.CODE_EMPTY_INPUT,
                errorMessage = "待排序列表为空"
            )
        }

        val valid = items.filter { isValidItem(it) }
        if (valid.isEmpty()) {
            return CapacWeightResult(
                ranked = emptyList(),
                topK = emptyList(),
                scheme = scheme,
                errorCode = CapacWeightResult.CODE_ALL_INVALID,
                errorMessage = "全部条目含非有限数或非正耗泥"
            )
        }

        val ratios = valid.map { ratioOf(it) }
        val maxRatio = ratios.maxOrNull() ?: 0.0
        val minMud = valid.minOf { it.mudConsumedG }

        val scored = valid.map { item ->
            val ratio = ratioOf(item)
            val ratioNorm = normalizeHighBetter(ratio, maxRatio)
            val mudNorm = normalizeLowBetter(item.mudConsumedG, minMud)
            val weightedRatio = scheme.weightRatio * ratioNorm
            val weightedMud = scheme.weightMud * mudNorm
            val composite = weightedRatio + weightedMud
            val shares = splitShares(weightedRatio, weightedMud, composite)
            RankedVat(
                id = item.id,
                capacityMl = item.capacityMl,
                mudConsumedG = item.mudConsumedG,
                ratio = ratio,
                ratioNorm = ratioNorm,
                mudNorm = mudNorm,
                composite = composite,
                ratioShare = shares.first,
                mudShare = shares.second,
                rank = 0
            )
        }

        // 综合分降序；同分按 id 升序兜底，保证同批多次排序次序确定（幂等）。
        val ordered = scored.sortedWith(
            compareByDescending<RankedVat> { it.composite }.thenBy { it.id }
        ).mapIndexed { index, vat -> vat.copy(rank = index + 1) }

        val topN = k.coerceIn(0, ordered.size)
        val topList = ordered.take(topN)

        return CapacWeightResult(
            ranked = ordered,
            topK = topList,
            scheme = scheme,
            errorCode = CapacWeightResult.CODE_OK,
            errorMessage = "排序完成：${ordered.size} 条，TopK ${topList.size}"
        )
    }

    /**
     * 对照两套方案对同一批瓮件的打分差异。
     *
     * 适用条件：用于排产决策——若省泥方案下多数条目抬升，说明泥料紧张时可
     * 切换省泥优先。两次排序各自独立，互不污染；按原始条目顺序输出，保证幂等。
     */
    fun compareSchemes(items: List<VatWeightItem>): List<SchemeCompare> {
        val balanced = rank(items, WeightScheme.BALANCED, items.size).ranked.associateBy { it.id }
        val mudSaving = rank(items, WeightScheme.MUD_SAVING, items.size).ranked.associateBy { it.id }
        return items.map { item ->
            val balancedScore = balanced[item.id]?.composite ?: 0.0
            val mudScore = mudSaving[item.id]?.composite ?: 0.0
            SchemeCompare(
                id = item.id,
                balancedScore = balancedScore,
                mudSavingScore = mudScore,
                delta = mudScore - balancedScore
            )
        }
    }

    /**
     * 求综合分中位数。
     * 适用条件：用于看整体得分居中水平，避免均值被榜首极端值拉高；
     * 偶数条取中间两项平均，空批返回 0，不抛异常。
     */
    fun medianComposite(items: List<VatWeightItem>, scheme: WeightScheme): Double {
        val scores = rank(items, scheme, items.size).ranked.map { it.composite }.sorted()
        if (scores.isEmpty()) return 0.0
        val mid = scores.size / 2
        return if (scores.size % 2 == 1) scores[mid] else (scores[mid - 1] + scores[mid]) / 2.0
    }

    /** 取 TopK 条目的标识列表，按名次顺序输出，供排产单直接引用。 */
    fun topKIds(result: CapacWeightResult): List<String> {
        return result.topK.map { it.id }
    }

    /** 全量结果中综合分最末条目标识；空列表返回空串。 */
    fun lastId(result: CapacWeightResult): String {
        return result.ranked.lastOrNull()?.id ?: ""
    }

    /** 条目合法性：容水量非负有限，耗泥为正有限；耗泥为零无法算容水比。 */
    private fun isValidItem(item: VatWeightItem): Boolean {
        return isFinite(item.capacityMl) &&
            isFinite(item.mudConsumedG) &&
            item.mudConsumedG > 0.0 &&
            item.capacityMl >= 0.0
    }

    /** 容水比 = 容水量 / 耗泥量；耗泥已在合法性校验中保证为正，此处不再除零。 */
    private fun ratioOf(item: VatWeightItem): Double {
        return item.capacityMl / item.mudConsumedG
    }

    /** 越高越好的归一化：除以批内最大值；最大值为零时统一记 0。 */
    private fun normalizeHighBetter(value: Double, max: Double): Double {
        if (max <= 0.0) return 0.0
        return value / max
    }

    /** 越低越好的归一化：批内最小值除以自身；最小值为零时统一记 0。 */
    private fun normalizeLowBetter(value: Double, min: Double): Double {
        if (min <= 0.0) return 0.0
        return min / value
    }

    /**
     * 分解两段贡献占比。
     * 综合分为零时两段各记 0.5，避免除零；否则按加权项占综合分的比例拆分，
     * 两段占比之和恒为 1。
     */
    private fun splitShares(weightedRatio: Double, weightedMud: Double, composite: Double): Pair<Double, Double> {
        if (composite <= 0.0) return 0.5 to 0.5
        return weightedRatio / composite to weightedMud / composite
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
