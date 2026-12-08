package io.legado.app.core.host.curdlewweight

/**
 * CurdlewHost —— 双权重排序宿主。
 * 纯函数式：同批同方案同分序；非法批次剔除并记录，不抛异常。
 */
class CurdlewHost {

    /**
     * 主入口：校验 → 批内归一化 → 加权打分 → 降序排 → 截 TopK。
     * 为什么归一化放在批内：出成率与耗柴量纲不同，先各自压到 [0,1] 再加权，
     * 否则耗柴数值大就会压过出成，权重方案形同虚设。
     *
     * @param topK 取前几名；≤0 视为只要排序不要截断，超过条数则全量返回。
     */
    fun rank(records: List<CurdlewRecord>, scheme: CurdlewScheme, topK: Int): CurdlewOutcome {
        val valid = mutableListOf<CurdlewRecord>()
        val invalid = mutableListOf<String>()

        for (r in records) {
            if (isValidRecord(r)) valid.add(r) else invalid.add(r.batchId)
        }

        if (valid.isEmpty()) return CurdlewOutcome(emptyList(), invalid)

        val minYield = valid.minOf { it.yieldRate }
        val maxYield = valid.maxOf { it.yieldRate }
        val minFuel = valid.minOf { it.fuelKg }
        val maxFuel = valid.maxOf { it.fuelKg }

        val scored = valid.map { r ->
            val nYield = normalizeHighBetter(r.yieldRate, minYield, maxYield)
            val nFuel = normalizeLowBetter(r.fuelKg, minFuel, maxFuel)
            val yieldPart = scheme.yieldWeight * nYield
            val fuelPart = scheme.fuelWeight * nFuel
            val score = yieldPart + fuelPart
            val contribution = split(yieldPart, fuelPart)
            CurdlewRanked(r, score, 0, contribution)
        }

        // 降序：分数高的在前；并列时批次号字典序兜底，保证同批结果顺序稳定可复现。
        val sorted = scored.sortedWith(
            compareByDescending<CurdlewRanked> { it.score }.thenBy { it.record.batchId }
        ).mapIndexed { index, item -> item.copy(rank = index + 1) }

        val limit = when {
            topK <= 0 -> sorted.size
            topK > sorted.size -> sorted.size
            else -> topK
        }
        return CurdlewOutcome(sorted.take(limit), invalid)
    }

    /**
     * 记录合法性：批次号非空，两项指标非 NaN 且非负。
     * NaN 必须先于大小比较判断，否则 NaN 比较全 false 会漏过坏数据。
     */
    private fun isValidRecord(r: CurdlewRecord): Boolean {
        if (r.batchId.isBlank()) return false
        if (!r.yieldRate.isFinite() || !r.fuelKg.isFinite()) return false
        if (r.yieldRate < 0.0 || r.fuelKg < 0.0) return false
        return true
    }

    /**
     * 正向指标归一化（越高越好）：(x-min)/(max-min)。
     * 区间为零（批内全相同）时回退中性分，杜绝除零。
     */
    private fun normalizeHighBetter(x: Double, min: Double, max: Double): Double {
        if (max - min <= 0.0) return CurdlewNorm.NEUTRAL
        return (x - min) / (max - min)
    }

    /**
     * 负向指标归一化（越低越好）：(max-x)/(max-min)，翻成越高越优再加权。
     * 区间为零同样回退中性分。
     */
    private fun normalizeLowBetter(x: Double, min: Double, max: Double): Double {
        if (max - min <= 0.0) return CurdlewNorm.NEUTRAL
        return (max - x) / (max - min)
    }

    /**
     * 两段得分拆占比：占比 = 本段得分 / 两段之和。
     * 和为零（两项归一化都落在 0）时各给 0.5，避免除零与空占比。
     */
    private fun split(yieldPart: Double, fuelPart: Double): CurdlewContribution {
        val sum = yieldPart + fuelPart
        return if (sum <= 0.0) {
            CurdlewContribution(yieldPart, fuelPart, 0.5, 0.5)
        } else {
            CurdlewContribution(
                yieldPart = yieldPart,
                fuelPart = fuelPart,
                yieldShare = yieldPart / sum,
                fuelShare = fuelPart / sum,
            )
        }
    }

    /**
     * 按总分归档：≥0.7 优，≥0.4 良，其余差。
     * 分数线写死在模型常数里；分数越界（理论上归一化后不会）也按最低档接住，不抛异常。
     */
    fun bandOf(score: Double): CurdlewBandResult {
        val code = when {
            !score.isFinite() -> CurdlewBand.C
            score >= CurdlewBand.A_MIN -> CurdlewBand.A
            score >= CurdlewBand.B_MIN -> CurdlewBand.B
            else -> CurdlewBand.C
        }
        val reason = when (code) {
            CurdlewBand.A -> "总分 $score ≥ ${CurdlewBand.A_MIN}，综合靠前"
            CurdlewBand.B -> "总分 $score 落在 ${CurdlewBand.B_MIN}~${CurdlewBand.A_MIN}"
            else -> "总分 $score < ${CurdlewBand.B_MIN}，综合靠后"
        }
        return CurdlewBandResult(code, CurdlewBandName.of(code), reason)
    }

    /** 非法条目带原因：逐条说明坏在哪一项，供排障清单核对；合法条目不进列表。 */
    fun invalidEntries(records: List<CurdlewRecord>): List<CurdlewInvalidEntry> =
        records.filterNot { isValidRecord(it) }.map { CurdlewInvalidEntry(it.batchId, reasonOf(it)) }

    /** 单条剔除原因：按空号 → NaN → 负值顺序判定，先命中先返回。 */
    private fun reasonOf(r: CurdlewRecord): String = when {
        r.batchId.isBlank() -> "批次号为空"
        r.yieldRate.isNaN() -> "出成率为 NaN"
        r.fuelKg.isNaN() -> "耗柴为 NaN"
        r.yieldRate < 0.0 -> "出成率为负"
        r.fuelKg < 0.0 -> "耗柴为负"
        else -> "合法"
    }

    /**
     * 两方案名次差：均衡名次减去出成优先名次。
     * 正值表示出成优先把该批往前排，负值表示往后排；供判断方案倾向。
     */
    fun rankDelta(records: List<CurdlewRecord>): Map<String, Int> {
        val pairs = compareSchemes(records)
        return pairs.mapValues { (_, ranks) -> ranks.first - ranks.second }
    }

    /**
     * 并列条数：总分相同的相邻条目对数。
     * 用途：并列多时说明权重区分度不足，需要调整权重或补充指标。
     */
    fun tieCount(outcome: CurdlewOutcome): Int {
        val scores = outcome.ranked.map { it.score }
        var ties = 0
        for (i in 1 until scores.size) {
            if (scores[i] == scores[i - 1]) ties += 1
        }
        return ties
    }

    /** 两套方案对同一批的名次对照：返回批次号到两方案名次的映射，供方案复盘。 */
    fun compareSchemes(records: List<CurdlewRecord>): Map<String, Pair<Int, Int>> {
        val balanced = rank(records, CurdlewScheme.BALANCED, 0).ranked
        val first = rank(records, CurdlewScheme.YIELD_FIRST, 0).ranked
        val left = balanced.associate { it.record.batchId to it.rank }
        val right = first.associate { it.record.batchId to it.rank }
        val all = left.keys + right.keys
        return all.associateWith { id -> (left[id] ?: -1) to (right[id] ?: -1) }
    }
}
