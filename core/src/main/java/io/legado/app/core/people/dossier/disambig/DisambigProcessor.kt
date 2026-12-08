package io.legado.app.core.people.dossier.disambig

/**
 * 消歧裁决封闭结论四态：
 * - [Resolved] 线索充分且过决胜线、来源达标、头名占优：唯一归属。
 * - [Doubtful] 低于门槛／平手／孤证：落「存疑」，留排序与依据清单交上层再判。
 * - [NoCandidate] 候选清单为空：无从匹配。
 * - [Unacceptable] 入参非法（空白标识等）：整版拒绝。
 */
sealed class DisambigVerdict {
    /** 线索充分：唯一归属 [best]，[ranked] 为全量排序留档。 */
    data class Resolved(val best: DisambigScored, val ranked: List<DisambigScored>) : DisambigVerdict()

    /** 存疑：[reason] 逐条写明未过哪道闸；[evidence] 为各候选分项依据，可回源复核。 */
    data class Doubtful(
        val reason: String,
        val ranked: List<DisambigScored>,
        val evidence: List<String>,
    ) : DisambigVerdict()

    /** 候选为空：[reason] 说明缺哪一类。 */
    data class NoCandidate(val reason: String) : DisambigVerdict()

    /** 不可受理：[reason] 说明非法项。 */
    data class Unacceptable(val reason: String) : DisambigVerdict()
}

/**
 * 同名消歧裁决入口：打分排序 → 决胜线／平手容差／多源交叉验证三道闸收口。
 * 纯函数：同入参两次调用结论逐字段一致；不读时钟、不联网、不取随机。
 */
object DisambigProcessor {

    /**
     * 裁决主入口。
     *
     * 为什么收口在本入口：候选组只由上层注入，本入口不就地改写；打分与三道闸收口
     * 只随本入口推进，同输入重复裁决结论一致。
     *
     * @param candidates 同名候选组。
     * @param hintDynasty 上下文朝代提示（可空串）。
     * @param hintDeeds 上下文事迹关键词（可空表）。
     */
    fun resolve(
        candidates: List<DisambigCandidate>,
        hintDynasty: String,
        hintDeeds: List<String>,
    ): DisambigVerdict {
        val invalid = candidates.firstOrNull { it.candidateId.trim().isEmpty() }
        if (invalid != null) {
            return DisambigVerdict.Unacceptable("存在空白候选标识：无法回源区分同名者")
        }
        if (candidates.isEmpty()) {
            return DisambigVerdict.NoCandidate("同名候选清单为空：无从匹配人物")
        }

        val ranked = DisambigScorer.rank(candidates, hintDynasty, hintDeeds)
        val best = ranked.first()
        val second = ranked.getOrNull(1)

        // 三道闸逐条登记未过原因；任一未过即存疑，不硬挑头名。
        val reasons = mutableListOf<String>()
        if (best.totalScore < DisambigWeights.RESOLVE_MIN_SCORE) {
            reasons.add("最高分 ${best.totalScore} 低于决胜线 ${DisambigWeights.RESOLVE_MIN_SCORE}，线索不足以定人")
        }
        if (second != null && best.totalScore - second.totalScore <= DisambigWeights.TIE_MARGIN) {
            reasons.add("前两名分差 ${best.totalScore - second.totalScore} 不超过平手容差 " +
                "${DisambigWeights.TIE_MARGIN}，名次并列")
        }
        if (best.sourceCount < DisambigWeights.MIN_INDEPENDENT_SOURCES) {
            reasons.add("头名仅 ${best.sourceCount} 条独立来源，未达交叉验证门槛 " +
                "${DisambigWeights.MIN_INDEPENDENT_SOURCES}（孤证不立）")
        }

        if (reasons.isNotEmpty()) {
            // 依据留痕：每个候选每条分项都展开成一行，存疑结论可逐行回源复核。
            val evidence = ranked.flatMap { scored ->
                scored.lines.map { line -> "${scored.candidateId} ${line.key}: ${line.note}" }
            }
            return DisambigVerdict.Doubtful(reasons.joinToString("；"), ranked, evidence)
        }
        return DisambigVerdict.Resolved(best, ranked)
    }
}
