package io.legado.app.core.host.gatehouseweight

/**
 * 双权重排序编排层。
 * 合成口径：score = 面积权重 × 面积归一化 + 防御权重 × 防御归一化。
 * 面积段用列表内 min-max 归一化；防御段按阶数 / 最高阶归一化。
 * 边界兜底：空列表返回空排名；同质样本面积分母为 0 时归一化记 1；总分 0 时占比记 0，禁除零。
 */
class GatehouseWeightHost {

    /** 对条目列表按指定方案排序并截取 TopK。 */
    fun rank(
        entries: List<HouseEntry>,
        scheme: WeightScheme,
        topK: Int = WeightSpec.DEFAULT_TOP_K,
    ): WeightReport {
        // 权重自检：两套方案权重和都应为 1；配置漂移时直接报错，不带着错误权重排序。
        if (scheme.weightsSum() <= 0.999 || scheme.weightsSum() >= 1.001) {
            return emptyReport(WeightCode.WEIGHT_MISMATCH, "权重和不为 1：$scheme", scheme, topK)
        }
        // 空态兜底：列表为空不抛异常，返回空排名报告。
        if (entries.isEmpty()) {
            return emptyReport(WeightCode.EMPTY_ENTRIES, "待排序条目为空", scheme, topK)
        }

        // 先清洗面积：NaN、负值一律按 0 参与归一化，避免污染 min/max。
        val cleaned = entries.map { it.copy(area = sanitizeArea(it.area)) }
        val areaMin = cleaned.minOf { it.area }
        val areaMax = cleaned.maxOf { it.area }

        // 逐条合成分数与贡献分解。
        val ranked = cleaned.map { entry ->
            val areaNorm = normalizeArea(entry.area, areaMin, areaMax)
            val defenseNorm = normalizeTier(entry.tier)
            val areaContribution = scheme.areaWeight * areaNorm
            val defenseContribution = scheme.defenseWeight * defenseNorm
            val score = areaContribution + defenseContribution
            // 占比分解：贡献 / 总分；总分 0 时两段占比记 0，不做除法。
            val areaShare = if (score > 0.0) areaContribution / score else 0.0
            val defenseShare = if (score > 0.0) defenseContribution / score else 0.0
            RankedEntry(
                rank = 0,
                id = entry.id,
                score = score,
                areaNorm = areaNorm,
                defenseNorm = defenseNorm,
                areaContribution = areaContribution,
                defenseContribution = defenseContribution,
                areaShare = areaShare,
                defenseShare = defenseShare,
            )
        }

        // 排序：分数降序；同分按 id 升序兜底，保证同输入两次排序结果一致（幂等）。
        val sorted = ranked.sortedWith(
            compareByDescending<RankedEntry> { it.score }.thenBy { it.id }
        ).mapIndexed { index, entry -> entry.copy(rank = index + 1) }

        // TopK 切片：K ≤ 0 返回空；K 超过条目数返回全量；不抛越界异常。
        val k = when {
            topK <= 0 -> 0
            topK >= sorted.size -> sorted.size
            else -> topK
        }
        val topList = if (k == 0) emptyList() else sorted.take(k)

        return WeightReport(
            ok = true,
            code = WeightCode.OK,
            message = "排序完成",
            scheme = scheme,
            entries = sorted,
            topK = topList,
            requestedTopK = topK,
        )
    }

    /** 面积清洗：非有限值或负值回 0；下限口径见 WeightSpec。 */
    private fun sanitizeArea(area: Double): Double =
        if (!area.isFinite() || area < WeightSpec.AREA_FLOOR) WeightSpec.AREA_FLOOR else area

    /**
     * 面积 min-max 归一化。
     * 为什么用列表内 min-max：不同样本集面积量级不同，按本集相对位置归一化，方案可跨集复用。
     * 分母为 0（全样本同质）时记 1.0：同质样本在面积段不拉开差距，避免除零。
     */
    private fun normalizeArea(area: Double, min: Double, max: Double): Double {
        if (max - min <= 0.0) return 1.0
        val scaled = (area - min) / (max - min)
        return scaled.coerceIn(0.0, 1.0)
    }

    /** 防御归一化：阶数先钳到 0–4，再除以最高阶；分母为常量 4，不除零。 */
    private fun normalizeTier(tier: Int): Double {
        val clamped = tier.coerceIn(0, WeightSpec.MAX_TIER)
        return clamped.toDouble() / WeightSpec.MAX_TIER.toDouble()
    }

    /** 均衡方案快捷入口：口径与 rank 一致，只是省去方案入参。 */
    fun rankBalanced(entries: List<HouseEntry>, topK: Int = WeightSpec.DEFAULT_TOP_K): WeightReport =
        rank(entries, WeightScheme.BALANCED, topK)

    /** 防御优先方案快捷入口：口径同上。 */
    fun rankDefenseFirst(
        entries: List<HouseEntry>,
        topK: Int = WeightSpec.DEFAULT_TOP_K,
    ): WeightReport = rank(entries, WeightScheme.DEFENSE_FIRST, topK)

    /**
     * 逐条目录入审计。
     * 为什么先审计再排序：空 id 会让同分兜底排序失去确定性，面积非法会污染归一化，
     * 阶位越界会让防御段超出 0–1，审计结果供调用方决定是否清洗。
     */
    fun audit(entries: List<HouseEntry>): List<EntryAudit> = entries.map { entry ->
        val idBlank = entry.id.isBlank()
        val areaValid = entry.area.isFinite() && entry.area >= WeightSpec.AREA_FLOOR
        val tierInRange = entry.tier in 0..WeightSpec.MAX_TIER
        val note = when {
            idBlank -> "编号为空，同分排序不确定"
            !areaValid -> "面积非法，按 0 参与归一化"
            !tierInRange -> "阶位越界，已钳到 0–4"
            else -> "录入正常"
        }
        EntryAudit(
            id = entry.id,
            idBlank = idBlank,
            areaValid = areaValid,
            tierInRange = tierInRange,
            note = note,
        )
    }

    /**
     * 两套方案对照：同一批条目分别排序，按 id 对齐名次差。
     * 为什么按 id 对齐：名次随方案变化，不能按位置对照，必须以条目身份回连。
     */
    fun compareSchemes(entries: List<HouseEntry>): List<SchemeComparison> {
        val balanced = rank(entries, WeightScheme.BALANCED).entries.associateBy { it.id }
        val defense = rank(entries, WeightScheme.DEFENSE_FIRST).entries.associateBy { it.id }
        return entries.map { entry ->
            val b = balanced[entry.id]
            val d = defense[entry.id]
            SchemeComparison(
                id = entry.id,
                balancedScore = b?.score ?: 0.0,
                defenseFirstScore = d?.score ?: 0.0,
                rankDelta = (d?.rank ?: 0) - (b?.rank ?: 0),
            )
        }
    }

    /** 空报告构造：排名与切片皆空，保证调用方拿到确定对象。 */
    private fun emptyReport(
        code: Int,
        message: String,
        scheme: WeightScheme,
        topK: Int,
    ): WeightReport = WeightReport(
        ok = false,
        code = code,
        message = message,
        scheme = scheme,
        entries = emptyList(),
        topK = emptyList(),
        requestedTopK = topK,
    )
}
