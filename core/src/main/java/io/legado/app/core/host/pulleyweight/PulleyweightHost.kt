package io.legado.app.core.host.pulleyweight

import kotlin.math.isFinite

/**
 * 双权重排序宿主：批内 min-max 归一后两路加权，TopK 截断并落贡献分解。
 * 适用条件：候选出水量与耗力均非负有限；空批次走 Empty，不造空结果对象。
 */
object PulleyweightHost {

    /** 归一区间零宽阈值：差值小于此值视为全场同值，规避除零 */
    private const val RANGE_EPS = 1e-12

    /** 总分近零阈值：低于此值视为总分零，贡献占比按平分落账 */
    private const val SCORE_EPS = 1e-12

    /** 优先取用档分界：总分不低于此值归 Prefer */
    private const val PREFER_BAND = 0.6

    /** 可用档分界：总分不低于此值归 Usable，其余归 Hold */
    private const val USABLE_BAND = 0.35

    /**
     * 主入口：空批 → Empty；K 非法 → Failed；逐项有限性与非负校验后排序。
     */
    fun rank(spec: PulleyweightSpec): PulleyweightState {
        if (spec.items.isEmpty()) {
            return PulleyweightState.Empty
        }
        if (spec.topK <= 0) {
            return PulleyweightState.Failed(PulleyweightCode.TopKInvalid, "topK 须为正整数")
        }

        // 逐项校验：先有限性后非负；NaN 单列 NaNInput，负值归 ItemInvalid，
        // 为什么分栏：NaN 通常是上游缺测，负值是口径错误，修复路径不同。
        for (item in spec.items) {
            if (!item.outputL.isFinite() || !item.effort.isFinite()) {
                return PulleyweightState.Failed(PulleyweightCode.NaNInput, "候选含 NaN 或无穷")
            }
            if (item.outputL < 0.0 || item.effort < 0.0) {
                return PulleyweightState.Failed(PulleyweightCode.ItemInvalid, "出水量与耗力须非负")
            }
        }

        val outputs = spec.items.map { it.outputL }
        val efforts = spec.items.map { it.effort }
        val outMin = outputs.minOrNull() ?: 0.0
        val outMax = outputs.maxOrNull() ?: 0.0
        val effMin = efforts.minOrNull() ?: 0.0
        val effMax = efforts.maxOrNull() ?: 0.0

        val wOut = spec.mode.outputWeight
        val wEff = spec.mode.effortWeight

        val ranked = spec.items.map { item ->
            val outNorm = normalize(item.outputL, outMin, outMax)
            // 耗力越低越好：优势归一 = 1 − 耗力归一，使两路方向一致后才能直接加权
            val effortAdvantage = 1.0 - normalize(item.effort, effMin, effMax)
            val outContribution = wOut * outNorm
            val effContribution = wEff * effortAdvantage
            val score = outContribution + effContribution
            val shares = shareOf(score, outContribution, effContribution)
            PulleyweightRanked(
                id = item.id,
                score = score,
                outputContribution = outContribution,
                effortContribution = effContribution,
                outputNorm = outNorm,
                effortAdvantageNorm = effortAdvantage,
                outputShare = shares.first,
                effortShare = shares.second,
                band = bandOf(score),
                rank = 0
            )
        }

        // 排序：总分降序；同分按 id 字典序升序。
        // 为什么定死 tie-break：无稳定次序会让同分项每次排位漂移，幂等断言无法通过。
        val sorted = ranked
            .sortedWith(
                compareByDescending<PulleyweightRanked> { it.score }
                    .thenBy { it.id }
            )
            .mapIndexed { index, entry -> entry.copy(rank = index + 1) }

        // TopK 截断：K 大于全量时取全量，不补空项。
        val safeK = spec.topK.coerceAtMost(sorted.size)
        val top = sorted.take(safeK)

        val averageScore = averageOf(sorted)
        val preferCount = sorted.count { it.band == PulleyweightBand.Prefer }
        val usableCount = sorted.count { it.band == PulleyweightBand.Usable }
        val holdCount = sorted.count { it.band == PulleyweightBand.Hold }
        val topOutContribution = top.map { it.outputContribution }.sum()
        val topEffortContribution = top.map { it.effortContribution }.sum()
        val routeLead = if (topOutContribution >= topEffortContribution) {
            PulleyweightRoute.Output
        } else {
            PulleyweightRoute.Effort
        }

        val result = PulleyweightResult(
            top = top,
            all = sorted,
            mode = spec.mode,
            averageScore = averageScore,
            preferCount = preferCount,
            usableCount = usableCount,
            holdCount = holdCount,
            topOutContribution = topOutContribution,
            topEffortContribution = topEffortContribution,
            routeLead = routeLead
        )
        return PulleyweightState.Ready(result, PulleyweightCode.Ok)
    }

    /**
     * min-max 归一：区间零宽（全场同值）时归 0.5，既不偏向任一路也不除零。
     */
    private fun normalize(value: Double, lo: Double, hi: Double): Double {
        if (hi - lo < RANGE_EPS) {
            return 0.5
        }
        return (value - lo) / (hi - lo)
    }

    /**
     * 贡献占比：总分近零时两路平分 0.5，避免除零与 0/0 噪声；占比和为 1。
     */
    private fun shareOf(score: Double, outContribution: Double, effContribution: Double): Pair<Double, Double> {
        if (score < SCORE_EPS) {
            return 0.5 to 0.5
        }
        return (outContribution / score) to (effContribution / score)
    }

    /**
     * 取用档位：总分高归 Prefer，中归 Usable，低归 Hold；阈值顺序自上而下写死。
     */
    private fun bandOf(score: Double): PulleyweightBand {
        return when {
            score >= PREFER_BAND -> PulleyweightBand.Prefer
            score >= USABLE_BAND -> PulleyweightBand.Usable
            else -> PulleyweightBand.Hold
        }
    }

    /**
     * 全量均值：空表已在主入口拦截，这里只对非空表求均值；和为零自然落零。
     */
    private fun averageOf(entries: List<PulleyweightRanked>): Double {
        if (entries.isEmpty()) {
            return 0.0
        }
        val total = entries.map { it.score }.sum()
        return total / entries.size
    }

    /**
     * 便捷重载：列表直接入参，默认出水量优先口径与全量取回。
     */
    fun rank(items: List<PulleyweightItem>, topK: Int): PulleyweightState = rank(
        PulleyweightSpec(items = items, topK = topK, mode = PulleyweightMode.OutputFirst)
    )

    /**
     * 按 id 回查排序记录：全量表中找首个匹配项；查不到返回 null，由调用方判空。
     * 为什么返回可空而不是占位项：占位项会把“不存在”伪装成一条记录，掩盖上游错引。
     */
    fun findById(state: PulleyweightState, id: String): PulleyweightRanked? {
        if (state is PulleyweightState.Ready) {
            return state.result.all.firstOrNull { it.id == id }
        }
        return null
    }

    /**
     * 取 TopK 标识列表：只回 id 不回分值，供展示层渲染名次牌。
     */
    fun topIds(result: PulleyweightResult): List<String> = result.top.map { it.id }

    /**
     * 回显口径权重：出水量权重与省力权重成对返回，便于对账当前加权口径。
     */
    fun weightsOf(mode: PulleyweightMode): Pair<Double, Double> =
        mode.outputWeight to mode.effortWeight

    /**
     * 按位次回查记录：位次从 1 起；越界返回 null，由调用方判空。
     */
    fun atRank(result: PulleyweightResult, rank: Int): PulleyweightRanked? {
        return result.all.firstOrNull { it.rank == rank }
    }

    /**
     * 档位标签：三档中文名，供展示层直接落账。
     */
    fun bandLabel(band: PulleyweightBand): String {
        return when (band) {
            PulleyweightBand.Prefer -> "优先取用"
            PulleyweightBand.Usable -> "可用"
            PulleyweightBand.Hold -> "暂缓"
        }
    }

    /**
     * 档位计数表：全量按三档归栏，供统计件与展示层复用同一口径。
     */
    fun countByBand(result: PulleyweightResult): Map<PulleyweightBand, Int> {
        return mapOf(
            PulleyweightBand.Prefer to result.preferCount,
            PulleyweightBand.Usable to result.usableCount,
            PulleyweightBand.Hold to result.holdCount
        )
    }

    /**
     * 归因码文案：按码给一句修复方向，供日志与展示层共用，不重复解析枚举。
     */
    fun describeIssue(code: PulleyweightCode): String {
        return when (code) {
            PulleyweightCode.Ok -> "排序成立"
            PulleyweightCode.EmptyBatch -> "候选列表为空，请先录入井位"
            PulleyweightCode.TopKInvalid -> "TopK 须为正整数"
            PulleyweightCode.ItemInvalid -> "出水量或耗力为负，请核对口径"
            PulleyweightCode.NaNInput -> "候选含缺测值，请补齐出水量与耗力"
        }
    }

    /**
     * 口径对照：同一批候选在两套口径下的首位 id，供上游判断权重切换是否改变派工。
     * 适用条件：候选非空且合法；非法输入回退空串，不抛异常。
     */
    fun contrastModes(items: List<PulleyweightItem>): Pair<String, String> {
        val outFirst = rank(PulleyweightSpec(items, 1, PulleyweightMode.OutputFirst))
        val effFirst = rank(PulleyweightSpec(items, 1, PulleyweightMode.EffortFirst))
        val outId = (outFirst as? PulleyweightState.Ready)?.result?.top?.firstOrNull()?.id ?: ""
        val effId = (effFirst as? PulleyweightState.Ready)?.result?.top?.firstOrNull()?.id ?: ""
        return outId to effId
    }
}
