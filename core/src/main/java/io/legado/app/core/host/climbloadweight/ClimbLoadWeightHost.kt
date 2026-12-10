package io.legado.app.core.host.climbloadweight

/**
 * 双权重排序宿主（ClimbLoadWeightHost）。
 *
 * 职责：校验候选、按方案归一化打分、排序并截断 TopK，给出逐条贡献分解与品级分层。
 * 不读时钟、不持随机；同入参同方案反复调用结果相等（幂等）。
 */
class ClimbLoadWeightHost {

    /**
     * 主入口：对候选梯品按允许荷载与耗竹量双权重排序。
     *
     * 为什么收口在这一个入口：校验、双向归一化、权重折算与打平次序只此一处，
     * 外部只取 Ranked 条目，避免接线侧另写一套归一化或自定并列规则导致名次漂移。
     *
     * @param candidates 候选列表，空列表返回 Empty 态
     * @param topK 取前 K 名，必须 ≥ 1
     * @param scheme 权重方案：均衡 / 省竹优先
     * @param nowMs 调用时刻（毫秒），调用方带入留痕
     * @return WeightState：Empty / Ranked / Failed，绝不抛异常
     */
    fun rank(
        candidates: List<LadderCandidate>,
        topK: Int,
        scheme: WeightScheme,
        nowMs: Long,
    ): WeightState {
        if (candidates.isEmpty()) {
            return WeightState.Empty
        }
        if (topK < 1) {
            return WeightState.Failed(WeightErrorCode.TOPK_INVALID, "TopK 必须为正整数")
        }

        val invalidCode = detectInvalid(candidates)
        if (invalidCode != WeightErrorCode.OK) {
            val message = if (invalidCode == WeightErrorCode.LOAD_INVALID) {
                "允许荷载为负或非数，拒绝评分"
            } else {
                "耗竹量为负或非数，拒绝评分"
            }
            return WeightState.Failed(invalidCode, message)
        }

        val maxLoad = candidates.maxOf { it.allowableLoadKg }
        val maxUsage = candidates.maxOf { it.bambooUsageKg }
        val weights = weightsOf(scheme)

        val scored = candidates.map { candidate ->
            val loadScore = normalizeLoad(candidate.allowableLoadKg, maxLoad)
            val usageScore = normalizeUsage(candidate.bambooUsageKg, maxUsage)
            val loadPart = weights.first * loadScore
            val usagePart = weights.second * usageScore
            val score = loadPart + usagePart
            val shares = shareOf(score, loadPart, usagePart)
            ScoreEntry(
                id = candidate.id,
                score = score,
                loadPart = loadPart,
                usagePart = usagePart,
                loadShare = shares.first,
                usageShare = shares.second,
                rank = 0,
                loadScore = loadScore,
                usageScore = usageScore,
                grade = gradeOf(score),
                loadTier = loadTierOf(loadScore),
                usageTier = usageTierOf(usageScore),
                isTopRank = false,
            )
        }

        // 排序：得分降序；打平时按编号升序，保证重复调用次序稳定（幂等）。
        val sorted = scored.sortedWith(
            compareByDescending<ScoreEntry> { it.score }.thenBy { it.id }
        )
        val ranked = sorted.mapIndexed { index, entry ->
            val rank = index + 1
            entry.copy(rank = rank, isTopRank = rank == 1)
        }
        val topEntries = ranked.take(topK)

        return WeightState.Ranked(
            entries = topEntries,
            scheme = scheme,
            topK = topK,
            schemeNote = schemeNoteOf(scheme),
        )
    }

    /** 逐项查非法：荷载先查、耗竹后查；NaN 与负值同列一码。 */
    private fun detectInvalid(candidates: List<LadderCandidate>): Int {
        for (candidate in candidates) {
            if (!candidate.allowableLoadKg.isFinite() || candidate.allowableLoadKg < 0.0) {
                return WeightErrorCode.LOAD_INVALID
            }
            if (!candidate.bambooUsageKg.isFinite() || candidate.bambooUsageKg < 0.0) {
                return WeightErrorCode.USAGE_INVALID
            }
        }
        return WeightErrorCode.OK
    }

    /** 方案口径注记：写明两段权重，便于台账核对排序依据。 */
    private fun schemeNoteOf(scheme: WeightScheme): String {
        val weights = weightsOf(scheme)
        return "${scheme.label}方案：荷载段 ${weights.first}，耗竹段 ${weights.second}"
    }

    /** 取方案权重：荷载段在前、耗竹段在后，两套权重和均为 1。 */
    private fun weightsOf(scheme: WeightScheme): Pair<Double, Double> = when (scheme) {
        WeightScheme.Balanced -> Pair(WeightCraft.BALANCED_LOAD, WeightCraft.BALANCED_USAGE)
        WeightScheme.BambooSaving -> Pair(WeightCraft.SAVING_LOAD, WeightCraft.SAVING_USAGE)
    }

    /**
     * 荷载归一化：荷载除以最大荷载，得 0–1；最大荷载为零时全员记 0，避免除零。
     */
    private fun normalizeLoad(loadKg: Double, maxLoad: Double): Double {
        if (maxLoad == 0.0) {
            return 0.0
        }
        return loadKg / maxLoad
    }

    /**
     * 省竹归一化：耗竹越少得分越高，故取 1 - 耗竹/最大耗竹；
     * 最大耗竹为零时全员记 0，避免除零。
     */
    private fun normalizeUsage(usageKg: Double, maxUsage: Double): Double {
        if (maxUsage == 0.0) {
            return 0.0
        }
        return 1.0 - usageKg / maxUsage
    }

    /**
     * 贡献分解：两段实得分各占总分比例；总分零时两段比例都记 0，避免除零。
     */
    private fun shareOf(score: Double, loadPart: Double, usagePart: Double): Pair<Double, Double> {
        if (score == 0.0) {
            return Pair(0.0, 0.0)
        }
        return Pair(loadPart / score, usagePart / score)
    }

    /**
     * 品级分层：高分上品、中分中品、余下品。
     * 理由：分层只作排产参考，阈值写死在工艺常量里，换方案时不随之漂移。
     */
    private fun gradeOf(score: Double): String = when {
        score >= WeightCraft.GRADE_HIGH -> "上品"
        score >= WeightCraft.GRADE_MID -> "中品"
        else -> "下品"
    }

    /** 荷载分层：归一化荷载得分越高，承重档位越高。 */
    private fun loadTierOf(loadScore: Double): String = when {
        loadScore >= WeightCraft.TIER_HIGH -> "重载"
        loadScore >= WeightCraft.TIER_MID -> "中载"
        else -> "轻载"
    }

    /** 用料分层：省竹得分越高越省料，档位与荷载同向。 */
    private fun usageTierOf(usageScore: Double): String = when {
        usageScore >= WeightCraft.TIER_HIGH -> "省料"
        usageScore >= WeightCraft.TIER_MID -> "中料"
        else -> "费料"
    }
}
