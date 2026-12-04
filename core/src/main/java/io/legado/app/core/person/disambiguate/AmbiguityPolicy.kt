package io.legado.app.core.person.disambiguate

/**
 * 歧义处置三档策略：问用户 / 带提示取头名 / 放弃自动归并。
 *
 * 为什么分三档：线索充分时直接归并，省掉一次人工打断；头名占优但不绝对时取头名并把
 * 明细上送留痕；线索互斥或不足时宁可停下——误判一人会顺着关系图污染连线与出场统计。
 */
enum class AmbiguityPolicy {
    /** 交用户裁定：平手或线索接近，自动归并风险高。 */
    ASK_USER,

    /** 头名明确占优：取头名，但把打分明细带提示上送，供上层可回查。 */
    PICK_TOP_WITH_HINT,

    /** 放弃自动归并：最高分低于决胜线，说明缺哪类线索才能定。 */
    GIVE_UP,
}

/**
 * 策略裁决结论：档位 + 选档理由 + [AmbiguityPolicy.GIVE_UP] 时缺什么线索。
 * [missingHints] 稳定序登记；非 GiveUp 档为空表。
 */
data class PolicyDecision(
    val policy: AmbiguityPolicy,
    val reason: String,
    val missingHints: List<String>,
)

/** 由分数分布自动选档；纯函数，不回改打分结果。 */
object AmbiguityPolicyResolver {

    /**
     * 按降序打分结果选档。
     * @param ranked [Disambiguator.rank] 的降序结果。
     * @param ctx 原始上下文，用于回推 GiveUp 缺的线索类别。
     */
    fun decide(ranked: List<Disambiguator.Scored>, ctx: QueryContext): PolicyDecision {
        if (ranked.isEmpty()) {
            return PolicyDecision(
                AmbiguityPolicy.GIVE_UP,
                "候选人物清单为空，无从匹配",
                listOf("缺候选人物条目（人名未入人物库）"),
            )
        }
        val best = ranked.first()
        val second = ranked.getOrNull(1)

        if (best.score < Disambiguator.Contract.RESOLVE_MIN_SCORE) {
            return PolicyDecision(
                AmbiguityPolicy.GIVE_UP,
                "最高分 ${best.score} 低于决胜线 ${Disambiguator.Contract.RESOLVE_MIN_SCORE}，线索不足以定人",
                collectMissingHints(ctx),
            )
        }
        if (second != null && best.score - second.score <= Disambiguator.Contract.TIE_MARGIN) {
            return PolicyDecision(
                AmbiguityPolicy.ASK_USER,
                "前两名分差 ${best.score - second.score} 在平手容差内，自动归并风险高",
                emptyList(),
            )
        }
        return PolicyDecision(
            AmbiguityPolicy.PICK_TOP_WITH_HINT,
            "头名 ${best.score} 分明确压过次名 ${second?.score ?: 0} 分，取头名并带明细提示",
            emptyList(),
        )
    }

    /**
     * 回推缺哪些线索：按上下文实际为空的类别登记，每条写明补什么能定人。
     * 只列「可补充的外部线索」；候选自身缺列属于人物库质量问题，另单处理，不在此归因。
     */
    private fun collectMissingHints(ctx: QueryContext): List<String> {
        val missing = ArrayList<String>()
        if (ctx.dynastyHint.isNullOrBlank()) missing += "缺朝代提示（跨朝同名者最易混）"
        if (ctx.eraYear == null) missing += "缺纪元年（生卒区间无法排他）"
        if (ctx.cooccurIdSet.isEmpty()) missing += "缺同书共现人物（关系链无佐证）"
        if (ctx.roleList.isEmpty()) missing += "缺身份词线索（如 宰相／太史令）"
        if (missing.isEmpty()) missing += "缺别名／字直配线索"
        return missing
    }
}
