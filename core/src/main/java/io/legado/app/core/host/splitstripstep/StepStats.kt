package io.legado.app.core.host.splitstripstep

/** 单档归集桶：记录某一档的条数与平均篾宽。 */
data class StepTierBucket(
    /** 归集档位。 */
    val tier: StepTier,
    /** 落入本档的篾料条数。 */
    val count: Int,
    /** 本档平均篾宽，毫米；档内无条目时记零。 */
    val meanWidth: Double
)

/** 批量分阶汇总模型：各档分布、细料占比与平均细度次序。 */
data class StepBatchSummary(
    /** 原始条目总数。 */
    val totalCount: Int,
    /** 有效落阶条目数。 */
    val validCount: Int,
    /** 未分阶条目数。 */
    val invalidCount: Int,
    /** 五档归集桶，按由细到粗排列；空档也保留以便报表对齐。 */
    val buckets: List<StepTierBucket>,
    /** 细料占比：发丝篾与丝篾条数占有效条目之比，0 到 1。 */
    val fineRatio: Double,
    /** 平均档位次序；越小越细；无有效条目时记 -1。 */
    val meanOrder: Double,
    /** 现存最粗档位；无有效条目时为 INVALID。 */
    val coarsestTier: StepTier,
    /** 本批出现过的不同档位数量。 */
    val presentTierCount: Int,
    /** 各档条数占有效条目之比，0 到 1。 */
    val distribution: Map<StepTier, Double>,
    /** 各档内部宽度极差（最大减最小），毫米；空档记零。 */
    val dispersion: Map<StepTier, Double>
)

/**
 * 分阶统计宿主：对一批分阶结果做档位归集与细度评估。
 * 适用条件：同批篾料的配料核对；空清单返回零值汇总，不抛异常。
 */
object StepStats {

    /** 参与归集的五个正式档位，固定由细到粗排列。 */
    private val formalTiers = listOf(
        StepTier.HAIR,
        StepTier.SILK,
        StepTier.FINE,
        StepTier.MEDIUM,
        StepTier.ROUGH
    )

    /** 主汇总入口：先剔非法条目，再按档归集、算细料占比与平均次序。 */
    fun summarize(results: List<StepResult>): StepBatchSummary {
        if (results.isEmpty()) {
            return emptySummary(0)
        }

        val valid = results.filter { it.tier != StepTier.INVALID }
        val invalid = results.size - valid.size

        if (valid.isEmpty()) {
            return emptySummary(results.size)
        }

        val buckets = formalTiers.map { tier ->
            val items = valid.filter { it.tier == tier }
            StepTierBucket(
                tier = tier,
                count = items.size,
                meanWidth = if (items.isEmpty()) 0.0 else items.map { it.widthMm }.average()
            )
        }

        val fineCount = valid.count { it.tier == StepTier.HAIR || it.tier == StepTier.SILK }
        val fineRatio = fineCount.toDouble() / valid.size
        val meanOrder = valid.map { it.order }.average()
        val coarsest = valid.maxByOrNull { it.order }?.tier ?: StepTier.INVALID

        // 档位分布占比：每档条数除以有效条目数，空档记零。
        val distribution = formalTiers.associateWith { tier ->
            val count = valid.count { it.tier == tier }
            count.toDouble() / valid.size
        }

        // 档内离散度：同档最宽与最窄之差；差值大说明下料宽窄不齐，需复劈。
        val dispersion = formalTiers.associateWith { tier ->
            val items = valid.filter { it.tier == tier }
            if (items.isEmpty()) 0.0 else items.maxOf { it.widthMm } - items.minOf { it.widthMm }
        }

        val presentTierCount = formalTiers.count { tier -> valid.any { it.tier == tier } }

        return StepBatchSummary(
            totalCount = results.size,
            validCount = valid.size,
            invalidCount = invalid,
            buckets = buckets,
            fineRatio = fineRatio,
            meanOrder = meanOrder,
            coarsestTier = coarsest,
            presentTierCount = presentTierCount,
            distribution = distribution,
            dispersion = dispersion
        )
    }

    /** 空汇总工厂：桶位全留空，计数落零，保证确定返回。 */
    private fun emptySummary(total: Int): StepBatchSummary = StepBatchSummary(
        totalCount = total,
        validCount = 0,
        invalidCount = total,
        buckets = formalTiers.map { StepTierBucket(it, 0, 0.0) },
        fineRatio = 0.0,
        meanOrder = -1.0,
        coarsestTier = StepTier.INVALID,
        presentTierCount = 0,
        distribution = emptyMap(),
        dispersion = emptyMap()
    )

    /** 筛出指定档位的条目；便于工艺单按档配料。 */
    fun filterTier(results: List<StepResult>, tier: StepTier): List<StepResult> =
        results.filter { it.tier == tier }

    /** 细料清单：发丝篾与丝篾合并取出。 */
    fun listFine(results: List<StepResult>): List<StepResult> =
        results.filter { it.tier == StepTier.HAIR || it.tier == StepTier.SILK }

    /** 由粗到细排列出现过的档位；报表按此顺序印刷。 */
    fun coarseToFine(results: List<StepResult>): List<StepTier> =
        formalTiers.reversed().filter { tier -> results.any { it.tier == tier } }

    /** 跨档种数：一批料覆盖了几档；种数越多说明配料越杂。 */
    fun tierVariety(results: List<StepResult>): Int =
        results.map { it.tier }.distinct().count { it != StepTier.INVALID }

    /** 最细条目：order 最小的有效条目；无有效条目返回 null。 */
    fun finestItem(results: List<StepResult>): StepResult? =
        results.filter { it.tier != StepTier.INVALID }.minByOrNull { it.order }

    /** 最粗条目：order 最大的有效条目；无有效条目返回 null。 */
    fun coarsestItem(results: List<StepResult>): StepResult? =
        results.filter { it.tier != StepTier.INVALID }.maxByOrNull { it.order }

    /** 指定档位的平均篾宽；档内无条目记零。 */
    fun averageWidthOf(results: List<StepResult>, tier: StepTier): Double {
        val items = results.filter { it.tier == tier }
        return if (items.isEmpty()) 0.0 else items.map { it.widthMm }.average()
    }

    /**
     * 相邻跨档次数：逐条扫描，前后两条有效条目档位不同即计一次。
     * 次数高说明来料档位跳动大，排产要分批投料。
     */
    fun adjacentTierJumps(results: List<StepResult>): Int {
        val valid = results.filter { it.tier != StepTier.INVALID }
        if (valid.size < 2) return 0
        return valid.zipWithNext().count { (a, b) -> a.tier != b.tier }
    }

    /**
     * 细料权重：每条按 (5−order)/5 折算细度贡献再累加。
     * 发丝篾记 1.0，粗篾记 0.2；用于跨批次比较整批料的精细程度。
     */
    fun fineMaterialWeight(results: List<StepResult>): Double {
        val valid = results.filter { it.tier != StepTier.INVALID }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { (5 - it.order) / 5.0 }
    }

    /** 档位占比表：由细到粗成对返回，空档占比记零。 */
    fun tierRatioList(results: List<StepResult>): List<Pair<StepTier, Double>> {
        val valid = results.filter { it.tier != StepTier.INVALID }
        if (valid.isEmpty()) return formalTiers.map { it to 0.0 }
        return formalTiers.map { tier ->
            tier to valid.count { it.tier == tier }.toDouble() / valid.size
        }
    }

    /** 无效条目条数：未分阶的脏料数量。 */
    fun countInvalid(results: List<StepResult>): Int =
        results.count { it.tier == StepTier.INVALID }

    /** 有效条目条数：成功落阶的篾料数量。 */
    fun countValid(results: List<StepResult>): Int =
        results.count { it.tier != StepTier.INVALID }

    /** 本批最细档位；无有效条目返回 INVALID。 */
    fun finestTier(results: List<StepResult>): StepTier =
        finestItem(results)?.tier ?: StepTier.INVALID

    /** 细料档位清单：发丝篾与丝篾，供配料单合并取用。 */
    fun fineTiers(): List<StepTier> = listOf(StepTier.HAIR, StepTier.SILK)

    /** 粗料档位清单：中篾与粗篾，供骨架料批次取用。 */
    fun coarseTiers(): List<StepTier> = listOf(StepTier.MEDIUM, StepTier.ROUGH)
}
