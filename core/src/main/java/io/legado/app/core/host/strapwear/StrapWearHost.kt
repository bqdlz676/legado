package io.legado.app.core.host.strapwear


/**
 * 双权重排序宿主：归一化 → 两路加权 → 降序取 TopK → 逐条拆贡献占比。
 * 宿主无内部可变状态，同清单同方案重复排序结果一致（幂等）；非法支路返空回执，不抛异常。
 */
class StrapWearHost {

    /**
     * 排序主入口。
     * 归一化在清单内部做：耐踏取 (x-min)/(max-min)，耗木取反向 (1-(x-min)/(max-min))，
     * 使两路都落在 0–1 且越大越好；清单内两路极值相等时归一化取中性值 1.0，
     * 避免除零，也避免全等清单被误判成零分。
     */
    fun rank(items: List<ClogItem>, topK: Int, scheme: WeightScheme): RankResult {
        if (items.isEmpty()) {
            return RankResult(emptyList(), scheme, RankCode.EMPTY_INPUT, "屐品清单为空，无可排对象")
        }
        val hasInvalid = items.any {
            !it.durability.isFinite() || !it.woodCost.isFinite() ||
                it.durability < 0.0 || it.woodCost < 0.0
        }
        if (hasInvalid) {
            return RankResult(emptyList(), scheme, RankCode.INVALID_ITEM, "有条目指数非有限或为负，不混排")
        }
        if (topK < 1) {
            return RankResult(emptyList(), scheme, RankCode.BAD_TOP_K, "TopK 小于 1，不取条目")
        }

        val minD = items.minOf { it.durability }
        val maxD = items.maxOf { it.durability }
        val minW = items.minOf { it.woodCost }
        val maxW = items.maxOf { it.woodCost }
        val wD = StrapWearSpec.durabilityWeight(scheme)
        val wW = StrapWearSpec.woodWeight(scheme)

        val scored = items.map { item ->
            val normDurability = normalize(item.durability, minD, maxD)
            val woodScore = normalizeWoodScore(item.woodCost, minW, maxW)
            val dPart = wD * normDurability
            val wPart = wW * woodScore
            val score = dPart + wPart
            // 贡献占比：两路分量除以总分；总分 0 时两路占比皆 0，不除零。
            val durabilityShare = if (score == 0.0) 0.0 else dPart / score
            val woodShare = if (score == 0.0) 0.0 else wPart / score
            RankedEntry(item.id, 0, score, durabilityShare, woodShare)
        }

        // 排序：总分降序；同分按 id 升序兜底，保证并列时结果稳定可复现。
        val sorted = scored.sortedWith(
            compareByDescending<RankedEntry> { it.score }.thenBy { it.id }
        )
        val top = sorted.take(topK).mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        return RankResult(top, scheme, RankCode.OK, "双权重排序完成")
    }

    /**
     * 区间归一化：(x-min)/(max-min)。
     * 极值相等时返 1.0：清单内该项无差异，取中性满分而非 0 分，防止全等清单被压到末位。
     */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max == min) return 1.0
        return (value - min) / (max - min)
    }

    /** 耗木反向归一化：耗木越低得分越高；极值相等取中性满分 1.0。 */
    private fun normalizeWoodScore(value: Double, min: Double, max: Double): Double {
        if (max == min) return 1.0
        return 1.0 - (value - min) / (max - min)
    }

    /** 方案中文名直出，供注记落档。 */
    fun labelOf(scheme: WeightScheme): String = scheme.label

    /**
     * 单条得分分解：按清单极值归一化后加权，两路分量与总分一并返回。
     * 适用条件：极值相等时归一化取中性 1.0，与 rank 主链路同口径；不做清单外预测。
     */
    fun breakdownOf(
        item: ClogItem,
        minDurability: Double,
        maxDurability: Double,
        minWood: Double,
        maxWood: Double,
        scheme: WeightScheme
    ): ScoreBreakdown {
        val normDurability = normalize(item.durability, minDurability, maxDurability)
        val woodScore = normalizeWoodScore(item.woodCost, minWood, maxWood)
        val wD = StrapWearSpec.durabilityWeight(scheme)
        val wW = StrapWearSpec.woodWeight(scheme)
        val durabilityPart = wD * normDurability
        val woodPart = wW * woodScore
        return ScoreBreakdown(
            durabilityPart = durabilityPart,
            woodPart = woodPart,
            score = durabilityPart + woodPart
        )
    }

    /**
     * TopK 钳位：请求值小于 1 返 0，超过条目数返条目数。
     * 适用条件：排序前先钳位，防止 take 负界或越界；不改动条目顺序。
     */
    fun clampTopK(requested: Int, itemCount: Int): Int = when {
        requested < 1 -> 0
        requested > itemCount -> itemCount
        else -> requested
    }

    /** 方案注记：中文名加两路权重，直出工艺档。 */
    fun describeScheme(scheme: WeightScheme): String {
        val weights = StrapWearSpec.weightsOf(scheme)
        return "${scheme.label}（耐踏 ${weights.durabilityWeight} / 省木 ${weights.woodWeight}）"
    }

    /** 取榜首条目：空清单返 null，由上层显式走空态支路。 */
    fun firstEntry(result: RankResult): RankedEntry? = result.entries.firstOrNull()

    /**
     * 并列兜底键：同分按条目 id 升序。
     * 适用条件：id 为消歧主键，同 id 条目由上层录入时去重，本层不二次判重。
     */
    fun tieBreakKey(item: ClogItem): String = item.id

    /** 方案权重快照：整组权重打包带出，供调参对照两路占比。 */
    fun weightSnapshot(scheme: WeightScheme): SchemeWeights = StrapWearSpec.weightsOf(scheme)

    /** 全部可切方案：顺序为均衡在前、省木优先在后，供上层列方案档。 */
    fun schemeList(): List<WeightScheme> = WeightScheme.values().toList()

    /** 再取前 K 条：在已排序结果上二次截断，K 越界按 clampTopK 收口。 */
    fun topEntries(result: RankResult, topK: Int): List<RankedEntry> {
        val clamped = clampTopK(topK, result.entries.size)
        return result.entries.take(clamped)
    }

    /** 耐踏归一化值：清单内极差折算，极值相等返中性满分。 */
    fun normalizedDurability(durability: Double, min: Double, max: Double): Double {
        return normalize(durability, min, max)
    }

    /** 耗木得分：清单内反向归一化，耗木越低得分越高。 */
    fun normalizedWoodScore(woodCost: Double, min: Double, max: Double): Double {
        return 1.0 - normalize(woodCost, min, max)
    }

    /** 贡献行成表：把排序结果逐条转成轻量视图，顺序与排名一致。 */
    fun contributionRows(result: RankResult): List<ContributionRow> {
        return result.entries.map { entry ->
            ContributionRow(
                id = entry.id,
                score = entry.score,
                durabilityShare = entry.durabilityShare,
                woodShare = entry.woodShare
            )
        }
    }

    /** 方案汇总：权重与条目数打包，供结果头部对账。 */
    fun schemeSummary(result: RankResult): SchemeSummary {
        val weights = StrapWearSpec.weightsOf(result.scheme)
        return SchemeSummary(
            scheme = result.scheme,
            durabilityWeight = weights.durabilityWeight,
            woodWeight = weights.woodWeight,
            entryCount = result.entries.size
        )
    }

    /** 按方案名反查方案：名不匹配返 null，不抛异常；供上层按文案选档。 */
    fun schemeByName(name: String): WeightScheme? {
        return WeightScheme.values().firstOrNull { it.label == name || it.name == name }
    }
}
