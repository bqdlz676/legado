package io.legado.app.core.host.bamboodigitweight

/**
 * 双权重排序主机：纯函数打分与排序；越界返回错误码对象，不抛异常。
 * 口径：用筹量、摆幅都是越小越优，归一化取「省优度」=(max-x)/(max-min)；
 * 极差为零说明全员同值，归一化取中性 0.5，避免除零也避免无端偏袒。
 */
class BamboodigitweightHost {

    /** 可取方案清单：对外暴露两套权重，供切换调用。 */
    fun schemes(): List<WeightScheme> =
        listOf(WeightSchemes.BALANCED, WeightSchemes.ROD_FIRST)

    /** 主入口：校验方案、TopK 与候选批，通过后归一化、打分、排序、切片。 */
    fun rank(
        candidates: List<PlanCandidate>,
        schemeKey: String,
        topK: Int
    ): WeightResult {
        val scheme = WeightSchemes.byKey(schemeKey)
        if (!isSchemeValid(scheme)) {
            return fail(WeightCode.BAD_SCHEME, "权重方案非法：两段权重须在 0–1 且和为一")
        }
        if (topK <= 0) {
            return fail(WeightCode.BAD_TOPK, "TopK 须为正整数")
        }
        if (candidates.isEmpty()) {
            return WeightResult(
                ok = true,
                code = WeightCode.EMPTY,
                schemeKey = scheme.key,
                schemeLabel = scheme.label,
                plans = emptyList(),
                topK = emptyList(),
                message = "候选批为空，返回空表兜底"
            )
        }
        val bad = candidates.firstOrNull { !it.rodUse.isFinite() || !it.span.isFinite() }
            ?: candidates.firstOrNull { it.rodUse < 0.0 || it.span < 0.0 }
        if (bad != null) {
            return fail(WeightCode.BAD_CANDIDATE, "候选 ${bad.id} 指标非法：须为非负有限值")
        }
        val normRods = normalized(candidates.map { it.rodUse })
        val normSpans = normalized(candidates.map { it.span })
        val scored = candidates.mapIndexed { index, c ->
            val normRod = normRods[index]
            val normSpan = normSpans[index]
            val rodContrib = scheme.rodWeight * normRod
            val spanContrib = scheme.spanWeight * normSpan
            val total = rodContrib + spanContrib
            val rodShare = shareContribution(rodContrib, total)
            val spanShare = shareContribution(spanContrib, total)
            ScoredPlan(
                id = c.id,
                rank = 0,
                score = rodContrib + spanContrib,
                rodContrib = rodContrib,
                spanContrib = spanContrib,
                rodShare = rodShare,
                spanShare = spanShare,
                rodUse = c.rodUse,
                span = c.span
            )
        }
        val ordered = scored.sortedWith(
            compareByDescending<ScoredPlan> { it.score }.thenBy { it.id }
        ).mapIndexed { index, plan -> plan.copy(rank = index + 1) }
        val slice = ordered.take(topK)
        return WeightResult(
            ok = true,
            code = WeightCode.OK,
            schemeKey = scheme.key,
            schemeLabel = scheme.label,
            plans = ordered,
            topK = slice,
            message = "排序完成：${ordered.size} 条 · TopK ${slice.size} 条"
        )
    }

    /**
     * 极差归一化：越小越优 → (max-x)/(max-min)。
     * 极差为零时全员同值，回中性 0.5；输入空表回空表，不抛异常。
     */
    fun normalized(values: List<Double>): List<Double> {
        if (values.isEmpty()) return emptyList()
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 0.0
        val range = max - min
        if (range <= 0.0) return values.map { 0.5 }
        return values.map { (max - it) / range }
    }

    /** 方案合法性：两段权重非负、和为一（容差 1e-9）。 */
    fun isSchemeValid(scheme: WeightScheme): Boolean {
        val sum = scheme.rodWeight + scheme.spanWeight
        return scheme.rodWeight >= 0.0 && scheme.spanWeight >= 0.0 &&
            kotlin.math.abs(sum - 1.0) <= 1e-9
    }

    /** 加权总分：两段省优度乘权重求和；供单条复核与测试对照。 */
    fun weightedScore(normRod: Double, normSpan: Double, scheme: WeightScheme): Double =
        scheme.rodWeight * normRod + scheme.spanWeight * normSpan

    /** 贡献占比：段贡献除以合计；合计为零时两段均分 0.5，避免除零。 */
    fun shareContribution(contrib: Double, total: Double): Double {
        if (total <= 0.0) return 0.5
        return contrib / total
    }

    /** 取 TopK 切片：K 大于全量时返回全量，不补空项。 */
    fun topKOf(plans: List<ScoredPlan>, k: Int): List<ScoredPlan> =
        if (k <= 0) emptyList() else plans.take(k)

    /** 排序并列判定：总分差在容差内记并列，供台账标注。 */
    fun isTie(a: ScoredPlan, b: ScoredPlan): Boolean =
        kotlin.math.abs(a.score - b.score) <= 1e-9

    /** 并列分组：相邻并列并入同组，返回各组方案 id 清单。 */
    fun tieGroups(plans: List<ScoredPlan>): List<List<String>> {
        if (plans.isEmpty()) return emptyList()
        val groups = mutableListOf<MutableList<String>>()
        var current = mutableListOf(plans.first().id)
        for (i in 1 until plans.size) {
            if (isTie(plans[i - 1], plans[i])) {
                current.add(plans[i].id)
            } else {
                groups.add(current)
                current = mutableListOf(plans[i].id)
            }
        }
        groups.add(current)
        return groups
    }

    /** 最优方案：打分榜首；空表回 null 由调用方判空。 */
    fun bestPlan(plans: List<ScoredPlan>): ScoredPlan? = plans.minByOrNull { it.rank }

    /** 最末方案：榜尾；空表回 null 由调用方判空。 */
    fun worstPlan(plans: List<ScoredPlan>): ScoredPlan? = plans.maxByOrNull { it.rank }

    /** 方案说明：权重配比落成可读注记，供界面与验收对照。 */
    fun describeScheme(scheme: WeightScheme): String =
        "${scheme.label}：用筹权重 ${scheme.rodWeight}，摆幅权重 ${scheme.spanWeight}"

    /** 越界兜底：空表确定对象，方案回均衡。 */
    private fun fail(code: Int, message: String): WeightResult = WeightResult(
        ok = false,
        code = code,
        schemeKey = WeightSchemes.BALANCED.key,
        schemeLabel = WeightSchemes.BALANCED.label,
        plans = emptyList(),
        topK = emptyList(),
        message = message
    )
}
