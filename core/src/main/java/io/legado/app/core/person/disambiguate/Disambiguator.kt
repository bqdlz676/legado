package io.legado.app.core.person.disambiguate

/**
 * 同名／别名消歧打分器（纯 JVM 内核：不读大表、不联网、不读时钟、不取随机）。
 *
 * 口径：每个候选按六条判据逐项打分，明细可回读；排序后交 [AmbiguityPolicy] 选档——
 * 线索充分才取头名，平手或最高分低于决胜线一律走「判不出」出口，禁止在两个同名者之间
 * 硬挑一个（误判一人会顺着关系图污染一串连线与出场统计）。
 */
object Disambiguator {

    /** 打分明细 + 候选本体；排序稳定：分降序，同分保留入参登记序。 */
    data class Scored(
        val candidate: PersonCandidate,
        val score: Int,
        val breakdown: ScoreBreakdown,
    )

    /** 消歧结论 sealed：可定一人 / 判不出（前两名留档）/ 候选为空。互斥，禁 null 兜底。 */
    sealed interface Result {
        /** 线索充分、头名明确：唯一归属候选。 */
        data class Resolved(val top: Scored) : Result

        /** 平手或最高不占优：留前两名（不足两条按实有数），交上层再判。 */
        data class Ambiguous(val top: List<Scored>) : Result

        /** 候选清单为空：无从匹配，交策略层记 GiveUp。 */
        data object NoCandidate : Result
    }

    /**
     * 权重与门限集中处（单一来源，单测逐例核对；只写整数倍率，不写概率口径）。
     * 排序按区分度从高到低：朝代／别名直配先于时间与共现；同名全等只是入场券。
     */
    object Contract {
        // ── 正向权重 ──

        /** 同名全等：字面与本名列全等只是入场券；同名者本就同字面，单独不足以定人，故权重最低。 */
        const val W_EXACT_NAME: Int = 5

        /** 别名／字直配：字面登记为该候选别名或字，区分度高于「名相同」。 */
        const val W_ALIAS: Int = 25

        /** 朝代命中：跨朝同名最常见（东汉张衡与后世同名者并存），朝代是最强排他维度之一。 */
        const val W_DYNASTY: Int = 30

        /** 生卒覆盖纪元年：正文纪年落在候选生卒区间内，时间维度排他；生卒缺列不计。 */
        const val W_ERA_SPAN: Int = 20

        /** 同书共现：与已知人物同段共现，关系链佐证；强于泛泛身份词。 */
        const val W_COOCCUR: Int = 15

        /** 身份词命中：上下文身份称谓与候选身份表相交；线索较软，权重最低一档。 */
        const val W_ROLE: Int = 10

        // ── 反向压制（互斥证据比缺证更重，故单列负向权重） ──

        /** 朝代冲突：提示朝代与候选朝代明确不同；互斥证据，压过中性同名分。 */
        const val M_DYNASTY_CONFLICT: Int = 25

        /** 生卒冲突：纪元年晚于卒年或早于生年；时间线对不上，反向压制。 */
        const val M_ERA_CONFLICT: Int = 15

        /** 决胜线：最高分低于此值视为线索不足以定人，走 GiveUp 出口。 */
        const val RESOLVE_MIN_SCORE: Int = 30

        /** 平手容差：前两名分差 ≤ 此值视为平手，交 AskUser，不硬选。 */
        const val TIE_MARGIN: Int = 5
    }

    /**
     * 打分排序入口：返回按总分降序的候选表（同分按入参登记序，确定性稳定）。
     * 纯函数：不改入参，同输入同输出；空清单返空表。
     */
    fun rank(ctx: QueryContext, candidates: List<PersonCandidate>): List<Scored> {
        val scored = candidates.map { score(ctx, it) }
        return scored.sortedWith(
            compareByDescending<Scored> { it.score }
                .thenBy { it.candidate.id ?: it.candidate.name ?: "" },
        )
    }

    /**
     * 裁决入口：先 [rank]，再按决胜线与平手容差收口结论。
     * 平手（前两名分差 ≤ [Contract.TIE_MARGIN]）或最高分低于决胜线 → [Result.Ambiguous]。
     */
    fun resolve(ctx: QueryContext, candidates: List<PersonCandidate>): Result {
        val ranked = rank(ctx, candidates)
        if (ranked.isEmpty()) return Result.NoCandidate
        val best = ranked.first()
        val second = ranked.getOrNull(1)
        val tie = second != null && best.score - second.score <= Contract.TIE_MARGIN
        val weak = best.score < Contract.RESOLVE_MIN_SCORE
        return when {
            tie || weak -> Result.Ambiguous(ranked.take(2))
            else -> Result.Resolved(best)
        }
    }

    // ── 内部实现 ──

    /** 逐判据打分；未提供线索的判据不产生分项，总分只累加实际命中的项。 */
    private fun score(ctx: QueryContext, candidate: PersonCandidate): Scored {
        val items = ArrayList<ScoreItem>()
        val surface = ctx.surface?.trim().orEmpty()

        // 同名全等：入场券，不区分同名者。
        if (surface.isNotEmpty() && surface == candidate.name?.trim()) {
            items += ScoreItem("exact-name", Contract.W_EXACT_NAME, "字面与本名列全等（入场券，不区分同名者）")
        }

        // 别名／字直配：字面正是候选的字或登记别名。
        if (surface.isNotEmpty() && (surface == candidate.zi?.trim() || surface in candidate.aliasList)) {
            items += ScoreItem("alias", Contract.W_ALIAS, "字面直配候选字或登记别名")
        }

        // 朝代：命中加分，明确不同减分；提示或缺候选朝代则不启用该判据。
        val hint = ctx.dynastyHint?.trim().orEmpty()
        val dynasty = candidate.dynasty?.trim().orEmpty()
        if (hint.isNotEmpty() && dynasty.isNotEmpty()) {
            if (hint == dynasty) {
                items += ScoreItem("dynasty", Contract.W_DYNASTY, "朝代提示与候选朝代一致")
            } else {
                items += ScoreItem(
                    "dynasty-conflict", -Contract.M_DYNASTY_CONFLICT,
                    "朝代提示与候选朝代互斥（$hint ≠ $dynasty）",
                )
            }
        }

        // 生卒覆盖纪元年：落在区间内加分，落在区间外减分；生卒任一缺列不计。
        val era = ctx.eraYear
        val birth = candidate.birth
        val death = candidate.death
        if (era != null && birth != null && death != null) {
            if (birth <= era && era <= death) {
                items += ScoreItem("era-span", Contract.W_ERA_SPAN, "纪元年落在候选生卒区间内（${birth}–${death}）")
            } else {
                items += ScoreItem(
                    "era-conflict", -Contract.M_ERA_CONFLICT,
                    "纪元年 $era 落在候选生卒区间（${birth}–${death}）外",
                )
            }
        }

        // 同书共现：候选 id 与同段共现已知人物 id 重合。
        val candidateId = candidate.id?.trim().orEmpty()
        if (candidateId.isNotEmpty() && candidateId in ctx.cooccurIdSet) {
            items += ScoreItem("cooccur", Contract.W_COOCCUR, "与同段共现的已知人物 id 重合")
        }

        // 身份词命中：上下文身份词与候选身份表相交。
        if (ctx.roleList.isNotEmpty() && ctx.roleList.any { it in candidate.roleList }) {
            items += ScoreItem("role", Contract.W_ROLE, "上下文身份词与候选身份表相交")
        }

        val breakdown = ScoreBreakdown(items)
        return Scored(candidate, breakdown.total, breakdown)
    }
}
