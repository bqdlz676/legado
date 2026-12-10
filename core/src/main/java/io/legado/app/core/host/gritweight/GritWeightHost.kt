package io.legado.app.core.host.gritweight

/**
 * 双权重排序 Host：校验 → 归一化 → 加权 → 排序 → 切片 TopK。
 *
 * 归一化全部以样本内最大值为基准；最大值不大于 0 时该段占比给确定性兜底值，
 * 不做除以零。排序按总分降序，并列按 id 升序，保证同一份输入多次排序结果一致（幂等）。
 */
class GritWeightHost {

    /**
     * 对一批磨次记录按指定方案排序。
     * 先在校验层拦住空表、非有限值与负值，避免坏数值进入归一化与加权。
     *
     * @param records 磨次记录列表。
     * @param scheme 权重方案。
     * @param k TopK 条数；k<=0 返回空 TopK，k 大于条数返回全量。
     * @return 恒为 RankResult，不抛异常。
     */
    fun rank(records: List<GrindRecord>, scheme: WeightScheme, k: Int): RankResult {
        if (k < 0) {
            return fail(scheme, WeightError.ERR_INVALID_K, "TopK 条数不能为负")
        }
        if (records.isEmpty()) {
            return fail(scheme, WeightError.ERR_EMPTY, "无磨次记录")
        }
        val finiteIssue = checkFinite(records)
        if (finiteIssue != null) {
            return fail(scheme, WeightError.ERR_NON_FINITE, finiteIssue)
        }
        val negativeIssue = checkNegative(records)
        if (negativeIssue != null) {
            return fail(scheme, WeightError.ERR_NEGATIVE, negativeIssue)
        }

        val maxRate = records.maxOf { it.powderRateKgPerH }
        val maxStone = records.maxOf { it.stoneCostKg }

        val scored = records.map { record ->
            val ratePart = normalizeHighBetter(record.powderRateKgPerH, maxRate)
            val stonePart = normalizeLowBetter(record.stoneCostKg, maxStone)
            val rateContribution = scheme.rateWeight * ratePart
            val stoneContribution = scheme.stoneWeight * stonePart
            val score = rateContribution + stoneContribution
            ScoreEntry(
                id = record.id,
                ratePart = ratePart,
                stonePart = stonePart,
                rateContribution = rateContribution,
                stoneContribution = stoneContribution,
                score = score,
                rank = 0
            )
        }

        // 总分降序；并列按 id 升序，保证稳定可复现。
        val sorted = scored.sortedWith(
            compareByDescending<ScoreEntry> { it.score }.thenBy { it.id }
        )
        val ranked = sorted.mapIndexed { index, entry ->
            entry.copy(rank = index + 1)
        }

        val topSize = when {
            k == 0 -> 0
            k >= ranked.size -> ranked.size
            else -> k
        }
        val top = ranked.take(topSize)
        return RankResult(
            code = WeightError.OK,
            scheme = scheme,
            entries = ranked,
            topK = top,
            message = "排序完成，共 ${ranked.size} 条"
        )
    }

    /** 两套方案并排排序，便于对照磨粉优先与省石优先的名次差异。 */
    fun compare(records: List<GrindRecord>, k: Int): SchemeComparison {
        return SchemeComparison(
            balanced = rank(records, WeightScheme.BALANCED, k),
            stoneFirst = rank(records, WeightScheme.STONE_FIRST, k)
        )
    }

    /** 列出全部校验问题；空列表表示合法。 */
    fun validate(records: List<GrindRecord>): List<String> {
        val issues = mutableListOf<String>()
        records.forEach { record ->
            if (!record.powderRateKgPerH.isFinite()) {
                issues.add("记录 ${record.id} 磨粉率非有限值")
            }
            if (!record.stoneCostKg.isFinite()) {
                issues.add("记录 ${record.id} 耗石非有限值")
            }
            if (record.powderRateKgPerH.isFinite() && record.powderRateKgPerH < 0.0) {
                issues.add("记录 ${record.id} 磨粉率为负")
            }
            if (record.stoneCostKg.isFinite() && record.stoneCostKg < 0.0) {
                issues.add("记录 ${record.id} 耗石为负")
            }
        }
        return issues
    }

    /** 高优指标归一化：值/最大值；最大值不大于 0 时该段记兜底值，避免除零。 */
    private fun normalizeHighBetter(value: Double, max: Double): Double {
        if (max <= 0.0) return WeightGuard.HIGH_ZERO_FALLBACK
        return value / max
    }

    /** 低优指标归一化：1 − 值/最大值；最大值不大于 0 时视为无耗石，该段记兜底值。 */
    private fun normalizeLowBetter(value: Double, max: Double): Double {
        if (max <= 0.0) return WeightGuard.LOW_ZERO_FALLBACK
        return 1.0 - value / max
    }

    /** 有限值校验：任一指标为 NaN/无穷大即报错，提示具体记录。 */
    private fun checkFinite(records: List<GrindRecord>): String? {
        records.forEach { record ->
            if (!record.powderRateKgPerH.isFinite()) return "记录 ${record.id} 磨粉率非有限值"
            if (!record.stoneCostKg.isFinite()) return "记录 ${record.id} 耗石非有限值"
        }
        return null
    }

    /** 非负校验：磨粉率与耗石都不允许为负。 */
    private fun checkNegative(records: List<GrindRecord>): String? {
        records.forEach { record ->
            if (record.powderRateKgPerH < 0.0) return "记录 ${record.id} 磨粉率为负"
            if (record.stoneCostKg < 0.0) return "记录 ${record.id} 耗石为负"
        }
        return null
    }

    /** 统一组装失败结果：条目与 TopK 均为空。 */
    private fun fail(scheme: WeightScheme, code: Int, message: String): RankResult {
        return RankResult(
            code = code,
            scheme = scheme,
            entries = emptyList(),
            topK = emptyList(),
            message = message
        )
    }

    /** 单条条目可读分解：两段占比与加权贡献并列展示。 */
    fun explain(entry: ScoreEntry): String {
        return "${entry.id}：总分 ${entry.score}（磨粉贡献 ${entry.rateContribution}，" +
            "耗石贡献 ${entry.stoneContribution}）"
    }

    /** 名次快照：抽取全量与 TopK 的 id 顺序，供方案对照与幂等核对。 */
    fun snapshot(result: RankResult): RankIdSnapshot = RankIdSnapshot(
        ids = result.entries.map { it.id },
        topIds = result.topK.map { it.id }
    )

    /** 取榜首条目；结果为空返回 null。 */
    fun topEntry(result: RankResult): ScoreEntry? = result.topK.firstOrNull()

    /** TopK 是否取满：条目数与 TopK 数相等即全量入榜。 */
    fun isTopKFull(result: RankResult): Boolean =
        result.entries.size == result.topK.size && result.entries.isNotEmpty()
}
