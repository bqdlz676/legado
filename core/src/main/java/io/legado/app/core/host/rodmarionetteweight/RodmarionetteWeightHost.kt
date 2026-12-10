package io.legado.app.core.host.rodmarionetteweight

// 剧目排序主机：校验候选、两段归一化、加权排序并截取 TopK。
// 全程不抛异常；空批、非法 K、全非法候选都以错误码落确定结果。

/**
 * 排序主机。无状态，同批同方案重复排序必得同序结果（幂等）。
 *
 * 收口取舍：TopK 小于 1 判非法、不静默放宽成 1，是为了让调用方明确截取口径；同分段取中性 0.5 而不是压零，同质剧目不被除零打成零分；并列按 id 升序兜底，保证同批两次排序顺序确定；非法候选带落选原因回传，排期页可定位录入问题，而不是整条丢弃。
 */
class RodmarionetteWeightHost {

    /** 主入口。
     *  @param candidates 剧目候选列表
     *  @param scheme 权重方案，两段权重在本主机内直接使用
     *  @param topK 截取条数；小于 1 视为非法 K
     */
    fun rank(
        candidates: List<ShowCandidate>,
        scheme: WeightScheme,
        topK: Int
    ): WeightRankResult {
        if (candidates.isEmpty()) {
            return WeightRankResult(emptyList(), RodmarionetteWeightCode.EMPTY_CANDIDATES)
        }
        if (topK < RodmarionetteWeightAnchor.MIN_K) {
            return WeightRankResult(emptyList(), RodmarionetteWeightCode.BAD_K)
        }

        val valid = ArrayList<ShowCandidate>()
        val invalid = ArrayList<Pair<ShowCandidate, String>>()
        splitValidity(candidates, valid, invalid)

        if (valid.isEmpty()) {
            // 全非法时仍把落选原因带回，便于排期页提示录入问题。
            val entries = invalid.map { it.toRankedInvalid() }
            return WeightRankResult(entries, RodmarionetteWeightCode.INVALID_CANDIDATE)
        }

        val freedomSeg = normalize(valid.map { it.freedom.toDouble() })
        val durationSeg = normalize(valid.map { it.durationMin })

        val scored = valid.mapIndexed { index, candidate ->
            val fSeg = freedomSeg[index]
            val dSeg = durationSeg[index]
            val total = scheme.freedomWeight * fSeg + scheme.durationWeight * dSeg
            ScoredCandidate(candidate, fSeg, dSeg, total)
        }

        // 排序先按总分降序；同分时按 id 升序兜底，保证并列时顺序确定，
        // 避免同一批剧目两次排序顺序漂移影响复盘。
        val sorted = scored.sortedWith(
            compareByDescending<ScoredCandidate> { it.total }.thenBy { it.candidate.id }
        )

        val picked = sorted.take(topK)
        val entries = picked.mapIndexed { index, scoredItem ->
            RankedShow(
                id = scoredItem.candidate.id,
                rank = index + 1,
                breakdown = ScoreBreakdown(
                    freedomScore = scoredItem.fSeg,
                    durationScore = scoredItem.dSeg,
                    total = scoredItem.total,
                    schemeName = scheme.name
                ),
                valid = true,
                reason = ""
            )
        }
        val tail = invalid.map { it.toRankedInvalid() }
        return WeightRankResult(entries + tail, RodmarionetteWeightCode.OK)
    }

    /** 单条候选审计：返回分项标记，不做排序，供录入纠错页使用。 */
    fun audit(candidate: ShowCandidate): ShowCandidateAudit {
        val freedomOk = candidate.freedom >= 0
        val durationOk = candidate.durationMin.isFinite() && candidate.durationMin >= 0.0
        return ShowCandidateAudit(freedomOk = freedomOk, durationOk = durationOk)
    }

    /** 段分标签：委托 Model 标签表，Host 不另写阈值。 */
    fun segmentLabel(segment: Double): String = WeightSegmentLabel.of(segment)

    /** 非法原因速查：与拆分时使用的判定口径保持一致。 */
    fun reasonOf(candidate: ShowCandidate): String {
        return when {
            candidate.freedom < 0 -> "自由度为负"
            !candidate.durationMin.isFinite() -> "时长非有限值"
            candidate.durationMin < 0.0 -> "时长为负"
            else -> ""
        }
    }

    /** 有效 / 非法拆分：自由度为负、时长非有限或为负均判非法。
     *  拆分时记录原因，落选条目凭原因回溯录入口径。 */
    private fun splitValidity(
        candidates: List<ShowCandidate>,
        valid: ArrayList<ShowCandidate>,
        invalid: ArrayList<Pair<ShowCandidate, String>>
    ) {
        for (candidate in candidates) {
            val reason = when {
                candidate.freedom < 0 -> "自由度为负"
                !candidate.durationMin.isFinite() -> "时长非有限值"
                candidate.durationMin < 0.0 -> "时长为负"
                else -> ""
            }
            if (reason.isEmpty()) {
                valid.add(candidate)
            } else {
                invalid.add(candidate to reason)
            }
        }
    }

    /** 两段归一化：min-max 映射到 0–1。
     *  同值样本段分取中性值：此时剧目在该段无区分度，取 0.5 比压到 0 更公平。 */
    private fun normalize(values: List<Double>): List<Double> {
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 0.0
        val span = max - min
        if (!span.isFinite() || span <= 0.0) {
            return values.map { RodmarionetteWeightAnchor.NEUTRAL_SEGMENT }
        }
        return values.map { (it - min) / span }
    }

    /** 内部打分条目：承载候选与两段段分，排序结束后再转对外契约。 */
    private data class ScoredCandidate(
        val candidate: ShowCandidate,
        val fSeg: Double,
        val dSeg: Double,
        val total: Double
    )

    /** 扩展：非法候选转对外条目，rank 记 0，段分留零。 */
    private fun Pair<ShowCandidate, String>.toRankedInvalid(): RankedShow {
        return RankedShow(
            id = first.id,
            rank = 0,
            breakdown = ScoreBreakdown(0.0, 0.0, 0.0, ""),
            valid = false,
            reason = second
        )
    }
}
