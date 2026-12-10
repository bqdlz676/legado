package io.legado.app.core.host.floatsinkweight

import kotlin.math.max
import kotlin.math.min

/**
 * 双权重排序宿主：先校验清单与条目合法性，再做组内 min-max 归一化，
 * 按所选方案加权出综合分，降序排列并输出前列与逐条贡献分解。
 * 设计要点：归一化极差为零与综合分为零都有兜底，杜绝除零；
 * 并列项按编号升序破平，保证同一份清单排序结果幂等稳定。
 */
class FloatsinkWeightHost {

    /**
     * 排序入口。
     * 校验顺序：TopK 合法性 → 清单非空 → 逐条量纲；任一不过返回对应码值。
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, topK: Int): WeightState {
        if (topK <= 0) {
            return WeightState.Failed(WeightErrorCode.TopKNonPositive, reasonOf(WeightErrorCode.TopKNonPositive))
        }
        if (items.isEmpty()) return WeightState.Empty

        val invalid = findInvalid(items)
        if (invalid != null) return WeightState.Failed(invalid, reasonOf(invalid))

        val minMesh = items.minOf { it.meshCount }
        val maxMesh = items.maxOf { it.meshCount }
        val minLine = items.minOf { it.lineMm }
        val maxLine = items.maxOf { it.lineMm }

        val entries = items.map { item ->
            val normMesh = normalize(item.meshCount.toDouble(), minMesh.toDouble(), maxMesh.toDouble())
            val normLine = normalize(item.lineMm, minLine, maxLine)
            val meshContrib = scheme.meshWeight * normMesh
            val lineContrib = scheme.lineWeight * normLine
            val score = meshContrib + lineContrib
            val meshShare = shareOf(meshContrib, score)
            val lineShare = shareOf(lineContrib, score)
            WeightEntry(
                id = item.id,
                rank = 0,
                score = score,
                meshShare = meshShare,
                lineShare = lineShare,
                meshCount = item.meshCount,
                lineMm = item.lineMm
            )
        }

        val sorted = entries.sortedWith(
            compareByDescending<WeightEntry> { it.score }.thenBy { it.id }
        ).mapIndexed { index, entry -> entry.copy(rank = index + 1) }

        val sliceSize = min(topK, sorted.size)
        return WeightState.Ready(
            scheme = scheme,
            ranked = sorted,
            topK = sorted.take(sliceSize)
        )
    }

    /** 逐条量纲校验：返回首个不合法条目对应的错误码，全合法返回 null。 */
    private fun findInvalid(items: List<WeightItem>): WeightErrorCode? {
        for (item in items) {
            if (item.meshCount < 0L) return WeightErrorCode.MeshCountNegative
            if (item.lineMm < 0.0) return WeightErrorCode.LineNegative
            if (!item.lineMm.isFinite()) return WeightErrorCode.ItemNotFinite
        }
        return null
    }

    /**
     * min-max 归一化：值压到 0–1；极差为零时并列项统一记 TIE_NORM，
     * 理由：同值本无区分度，记满分不会拉开差距，又避开除以零。
     */
    private fun normalize(value: Double, low: Double, high: Double): Double {
        val range = high - low
        if (range <= 0.0) return WeightLimits.TIE_NORM
        val scaled = (value - low) / range
        return max(0.0, min(1.0, scaled))
    }

    /** 贡献占比：综合分为零时两段都记兜底零值，避免 0/0。 */
    private fun shareOf(contribution: Double, score: Double): Double {
        if (score <= 0.0) return WeightLimits.ZERO_SCORE_SHARE
        return contribution / score
    }

    /** 方案权重拆解：返回目数权重与耗线权重，供上层展示两套方案的偏向。 */
    fun schemeWeights(scheme: WeightScheme): Pair<Double, Double> =
        scheme.meshWeight to scheme.lineWeight

    /** 全量均分：就绪排序下的综合分均值，空清单由状态机拦截，不在此除零。 */
    fun averageScore(state: WeightState.Ready): Double {
        if (state.ranked.isEmpty()) return 0.0
        return state.ranked.sumOf { it.score } / state.ranked.size
    }

    /** 目数贡献最高的条目：细目优先方案下优先看细密代表。 */
    fun topByMeshContribution(state: WeightState.Ready): WeightEntry? =
        state.ranked.maxByOrNull { it.meshShare }

    /** 耗线贡献最高的条目：成本视角下的用料代表。 */
    fun topByLineContribution(state: WeightState.Ready): WeightEntry? =
        state.ranked.maxByOrNull { it.lineShare }

    /** 并列检查：前列条目分数是否全部相同，用于判断区分度。 */
    fun topKIsTied(state: WeightState.Ready): Boolean {
        if (state.topK.size <= 1) return true
        val first = state.topK.first().score
        return state.topK.all { it.score == first }
    }

    /** 目数最高条目编号：细目视角的榜首，供工艺推荐。 */
    fun topMeshId(state: WeightState.Ready): String? =
        topByMeshContribution(state)?.id

    /** 耗线最高条目编号：成本视角的榜首，供用料提示。 */
    fun topLineId(state: WeightState.Ready): String? =
        topByLineContribution(state)?.id

    /** 方案偏向文字：均衡回“不偏科”，细目优先回“偏细密”，供卡片注记。 */
    fun schemeBiasText(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "不偏科"
        WeightScheme.FINE_FIRST -> "偏细密"
    }

    /** 条目规模档：按目数分小、中、大网具，与形制模块口径对齐。 */
    fun sizeBand(meshCount: Long): String = when {
        meshCount < 100L -> "小网具"
        meshCount < 1_000L -> "中网具"
        else -> "大网具"
    }

    /** 排序稳定性：相邻名次分数差的最小值，差值越小名次越易翻转。 */
    fun nearestScoreGap(state: WeightState.Ready): Double {
        if (state.ranked.size <= 1) return 0.0
        val gaps = state.ranked.zipWithNext { a, b -> a.score - b.score }
        return gaps.minOrNull() ?: 0.0
    }

    /** 前列目数合计：TopK 条目的目数总和，供精选清单盘点。 */
    fun topKMeshTotal(state: WeightState.Ready): Long =
        state.topK.sumOf { it.meshCount }

    /** 前列耗线合计：TopK 条目的耗线总长，供精选用料估算。 */
    fun topKLineTotal(state: WeightState.Ready): Double =
        state.topK.sumOf { it.lineMm }

    /** 目数维是否占优：目数贡献占比高于耗线占比即目数维占优。 */
    fun isMeshDominant(entry: WeightEntry): Boolean = entry.meshShare >= entry.lineShare

    /** 耗线维是否占优：与目数维占优互斥判断，成本视角使用。 */
    fun isLineDominant(entry: WeightEntry): Boolean = entry.lineShare > entry.meshShare

    /** 前列编号清单：按名次排列，供精选列表直接取 id。 */
    fun topKIds(state: WeightState.Ready): List<String> =
        state.topK.map { it.id }

    /** 全量编号清单：按名次排列，供全量对照。 */
    fun fullIds(state: WeightState.Ready): List<String> =
        state.ranked.map { it.id }

    /** 两条目名次差：按综合分比较，返回正负一比较结果。
     *  供破平与名次对照直接复用 compareTo 口径，避免外部再手算分数差。 */
    fun rankGap(left: WeightEntry, right: WeightEntry): Int =
        left.score.compareTo(right.score)

    /** 条目用料档：按耗线量分省料、用料、费料三档。 */
    fun materialBand(lineMm: Double): String = when {
        lineMm < 200.0 -> "省料"
        lineMm < 800.0 -> "用料"
        else -> "费料"
    }

    /** 条目分数文字：名次加综合分，供列表行内展示。 */
    fun entryText(entry: WeightEntry): String =
        "#${entry.rank} ${entry.id} 分=${"%.3f".format(entry.score)}"

    /** 目线双维是否都有贡献：两段占比都大于零即双维起效。 */
    fun hasBothDimensions(entry: WeightEntry): Boolean =
        entry.meshShare > 0.0 && entry.lineShare > 0.0

    /** 单维条目判定：仅一维贡献为正即单维起效，供偏科提示。 */
    fun singleDimension(entry: WeightEntry): Boolean =
        !hasBothDimensions(entry)

    /** 错误码到中文注记映射：码值稳定，文字仅作展示。 */
    private fun reasonOf(code: WeightErrorCode): String = when (code) {
        WeightErrorCode.EmptyItems -> "待排清单为空"
        WeightErrorCode.MeshCountNegative -> "目数不能为负"
        WeightErrorCode.LineNegative -> "耗线量不能为负"
        WeightErrorCode.ItemNotFinite -> "条目数值不是有限数值"
        WeightErrorCode.TopKNonPositive -> "前列条数必须为正"
    }
}
