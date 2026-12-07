package io.legado.app.core.host.grainmatchweight

/**
 * 纹路匹配度双权重排序模型。
 *
 * 口径：每件筷品有两个归一化占比——纹路匹配段占比、工时段占比；
 * 按两套可切权重方案加权求和，输出总分与逐条贡献分解。
 * 适用条件：只做筷作工艺注记；不抛异常，坏比率兜底为 0。
 */

/** 权重方案。权重和恒为 1，保证总分仍落在 [0,1] 口径内。 */
enum class GrainMatchScheme(
    val matchWeight: Double,
    val workWeight: Double,
    val label: String
) {
    /** 均衡：纹路与工时各占一半，用于常规配双。 */
    BALANCED(0.5, 0.5, "均衡"),

    /** 匹配优先：纹路占七成，用于纹路相近优先挑对的场景。 */
    MATCH_FIRST(0.7, 0.3, "匹配优先")
}

/** 待排序筷品。比率口径为 0..1 的占比。 */
data class GrainMatchItem(
    val itemId: String,
    val matchRatio: Double,
    val workRatio: Double
)

/** 单件评分与贡献分解。 */
data class GrainMatchScore(
    val itemId: String,
    val matchRatio: Double,
    val workRatio: Double,
    val scheme: GrainMatchScheme,
    val matchContrib: Double,
    val workContrib: Double,
    val totalScore: Double,
    /** 纹路贡献占两项贡献合计的比例，落在 [0,1]。 */
    val matchShare: Double,
    /** 名次从 1 起；未入榜为 0。 */
    val rank: Int
)

/** 同一筷品在两套方案下的对比，用于看方案切换带来的名次摆动。 */
data class GrainMatchContrast(
    val itemId: String,
    val balancedTotal: Double,
    val matchFirstTotal: Double,
    /** 匹配优先总分减均衡总分；正为纹路方案下更占优。 */
    val swing: Double,
    /** 更占优的方案；持平记 BALANCED。 */
    val favored: GrainMatchScheme
)

object GrainMatchWeightModel {

    /**
     * 比率归一化：NaN 当 0，越界钳回 [0,1]。
     * 为什么先归一化再算贡献：权重乘到越界值上会放大偏差，
     * 先收口到口径内，两套方案才可比。
     */
    fun normalizeRatio(ratio: Double): Double {
        if (ratio.isNaN() || ratio.isInfinite()) {
            return 0.0
        }
        return ratio.coerceIn(0.0, 1.0)
    }

    /** 纹路贡献 = 纹路权重 × 归一化纹路占比。 */
    fun matchContribution(item: GrainMatchItem, scheme: GrainMatchScheme): Double {
        return scheme.matchWeight * normalizeRatio(item.matchRatio)
    }

    /** 工时贡献 = 工时权重 × 归一化工时占比。 */
    fun workContribution(item: GrainMatchItem, scheme: GrainMatchScheme): Double {
        return scheme.workWeight * normalizeRatio(item.workRatio)
    }

    /** 总分 = 两项贡献之和；权重和为 1，故总分仍在 [0,1]。 */
    fun total(contribMatch: Double, contribWork: Double): Double {
        return contribMatch + contribWork
    }

    /**
     * 纹路贡献结构占比 = 纹路贡献 / 两项贡献合计。
     * 防除零：合计为 0 时记 0，避免坏数据产生 NaN。
     */
    fun share(matchContrib: Double, workContrib: Double): Double {
        val sum = matchContrib + workContrib
        if (sum <= 0.0) {
            return 0.0
        }
        return matchContrib / sum
    }

    /** 方案权重自检：两套方案权重和都应为 1。 */
    fun weightSum(scheme: GrainMatchScheme): Double {
        return scheme.matchWeight + scheme.workWeight
    }

    /**
     * 单件评分组装。
     * rank 由排序层回填，模型内先置 0。
     */
    fun score(item: GrainMatchItem, scheme: GrainMatchScheme): GrainMatchScore {
        val mc = matchContribution(item, scheme)
        val wc = workContribution(item, scheme)
        return GrainMatchScore(
            itemId = item.itemId,
            matchRatio = normalizeRatio(item.matchRatio),
            workRatio = normalizeRatio(item.workRatio),
            scheme = scheme,
            matchContrib = mc,
            workContrib = wc,
            totalScore = total(mc, wc),
            matchShare = share(mc, wc),
            rank = 0
        )
    }

    /**
     * 两套方案对比：分别评分后算摆动值。
     * 为什么保留 swing 方向：方案切换是配双策略调整，
     * 摆动大的件对权重口径敏感，需要单独标注。
     */
    fun contrast(item: GrainMatchItem): GrainMatchContrast {
        val balanced = score(item, GrainMatchScheme.BALANCED).totalScore
        val matched = score(item, GrainMatchScheme.MATCH_FIRST).totalScore
        val swing = matched - balanced
        val favored = when {
            swing > 0.0 -> GrainMatchScheme.MATCH_FIRST
            swing < 0.0 -> GrainMatchScheme.BALANCED
            else -> GrainMatchScheme.BALANCED
        }
        return GrainMatchContrast(
            itemId = item.itemId,
            balancedTotal = balanced,
            matchFirstTotal = matched,
            swing = swing,
            favored = favored
        )
    }

    /** 编号归一化：空白编号兜底为「未命名」，避免榜单出现空 id。 */
    fun normalizeId(itemId: String): String {
        return if (itemId.isBlank()) "未命名" else itemId
    }

    /** 方案一句话说明，供注记落盘时标注权重口径。 */
    fun schemeDescription(scheme: GrainMatchScheme): String {
        return scheme.label + "方案：纹路权重 " + scheme.matchWeight +
            "，工时权重 " + scheme.workWeight
    }

    /** 两项贡献之和与总分一致性自检；误差容差 1e-9，防止分解与总分脱节。 */
    fun contributionConsistent(score: GrainMatchScore): Boolean {
        val sum = score.matchContrib + score.workContrib
        return kotlin.math.abs(sum - score.totalScore) <= 1e-9
    }

    /** 两套方案总分均值，用于看一件筷品去掉权重倾向后的中立水平。 */
    fun schemeAverage(contrast: GrainMatchContrast): Double {
        return (contrast.balancedTotal + contrast.matchFirstTotal) / 2.0
    }

    /** 摆动绝对值：衡量该件对权重口径的敏感程度，越大越依赖方案选择。 */
    fun swingAbs(contrast: GrainMatchContrast): Double {
        return kotlin.math.abs(contrast.swing)
    }

    /** 是否为首名；名次从 1 起，未入榜为 0。 */
    fun isTopRank(score: GrainMatchScore): Boolean = score.rank == 1

    /** 评分一行标注：编号 + 总分 + 方案，供榜单落盘。 */
    fun scoreLabel(score: GrainMatchScore): String {
        return normalizeId(score.itemId) + " 总分 " +
            score.totalScore + "（" + score.scheme.label + "）"
    }

    /** 榜单总分是否都落在 [0,1] 口径内；自检用，越界说明权重或比率收口失效。 */
    fun scoresInRange(scores: List<GrainMatchScore>): Boolean {
        return scores.all { it.totalScore in 0.0..1.0 }
    }

    /** 取方案中文名标签，供注记展示。 */
    fun schemeLabel(scheme: GrainMatchScheme): String = scheme.label

    /** 贡献分解是否齐备：两项贡献均非负；负值说明比率收口或权重计算出错。 */
    fun breakdownNonNegative(score: GrainMatchScore): Boolean {
        return score.matchContrib >= 0.0 && score.workContrib >= 0.0
    }

    /** 高摆动阈值：摆动达到 0.10 视为对方案敏感，需单独标注。 */
    const val HIGH_SWING = 0.10

    /**
     * 排序比较器：总分降序；平局先比纹路占比降序，再比编号升序。
     * 为什么加编号末位：纯数值平局时结果必须确定，不能依赖集合遍历顺序。
     */
    fun compare(a: GrainMatchScore, b: GrainMatchScore): Int {
        val byTotal = b.totalScore.compareTo(a.totalScore)
        if (byTotal != 0) return byTotal
        val byMatch = b.matchRatio.compareTo(a.matchRatio)
        if (byMatch != 0) return byMatch
        return a.itemId.compareTo(b.itemId)
    }
}
