package io.legado.app.core.host.restangleweight

/**
 * 双权重排序宿主。
 * 流程：量纲归一化 → 双段加权 → 贡献占比分解 → 按总分降序赋名次 → 截 TopK。
 * 非法条目（非有限值）打零分并排末尾，不抛异常、不污染排序。
 *
 * 收口取舍：非法条目先打零分排末尾，不让 NaN / 无穷进归一化扩散；归一化统一 clamp01 收口，越界量纲不把总分抬出 0–1；总分为 0 两段各记五成，占比仍有确定值禁除零；TopK 不大于条目数才截，超范围不报错；同分按 id 字典序兜底，两次排序幂等；分数档阈值等号按 ≥ 抬档，贴线归入较高一档。
 */
class RestangleweightHost {

    /**
     * 批量打分排序。
     * @param items 枕品列表
     * @param scheme 权重方案（均衡 / 开片优先）
     * @param topK 取前几名；小于 1 时视为不取截断，返回全部名次
     * @return 按总分降序排列的分解结果列表
     */
    fun rank(
        items: List<PillowScoreItem>,
        scheme: WeightScheme,
        topK: Int
    ): List<ScoreBreakdown> {
        val scored = items.map { scoreOne(it, scheme) }
        // 降序：同分按 id 字典序兜底，保证排序结果可复现、幂等。
        val sorted = scored.sortedWith(
            compareByDescending<ScoreBreakdown> { it.totalScore }
                .thenBy { it.id }
        )
        val ranked = sorted.mapIndexed { index, item ->
            item.copy(rank = index + 1)
        }
        // TopK 截断：topK 不大于条目数时才截，超出范围不报错。
        val limit = if (topK >= 1) minOf(topK, ranked.size) else ranked.size
        return ranked.take(limit)
    }

    /** 单条打分：归一化后按方案权重求两段贡献与占比。 */
    private fun scoreOne(item: PillowScoreItem, scheme: WeightScheme): ScoreBreakdown {
        // 非法入参直接零分排末尾：NaN 或无穷进入归一化会扩散，先拦下。
        if (!item.evenness.isFinite() || !item.glazeThickness.isFinite()) {
            return ScoreBreakdown(
                id = item.id,
                totalScore = 0.0,
                scorePercent = 0.0,
                evennessContrib = 0.0,
                glazeContrib = 0.0,
                evennessShare = 0.0,
                glazeShare = 0.0,
                evennessNorm = 0.0,
                glazeNorm = 0.0,
                rank = 0,
                band = "",
                valid = false
            )
        }

        // 开片均匀度归一化：百分制折到 0–1，负值截断为 0，超上限截断为 1。
        val evenNorm = clamp01(item.evenness / EVENNESS_MAX)
        // 釉厚归一化：毫米折到 0–1，量纲上限取 GLAZE_MAX_MM。
        val glazeNorm = clamp01(item.glazeThickness / GLAZE_MAX_MM)

        // 两段加权贡献：权重乘归一化值，分别落账，便于逐条分解。
        val evenContrib = scheme.evennessWeight * evenNorm
        val glazeContrib = scheme.glazeWeight * glazeNorm
        val total = evenContrib + glazeContrib

        // 占比分解：总分为 0 时两段各记五成，避免除零且占比仍有确定值。
        val evenShare: Double
        val glazeShare: Double
        if (total > 0.0) {
            evenShare = evenContrib / total
            glazeShare = glazeContrib / total
        } else {
            evenShare = 0.5
            glazeShare = 0.5
        }

        // 百分制展示分：总分乘百分制基数，供榜单直接呈现。
        val scorePercent = total * SCORE_PERCENT_BASE

        return ScoreBreakdown(
            id = item.id,
            totalScore = total,
            scorePercent = scorePercent,
            evennessContrib = evenContrib,
            glazeContrib = glazeContrib,
            evennessShare = evenShare,
            glazeNorm = glazeNorm,
            glazeShare = glazeShare,
            evennessNorm = evenNorm,
            band = bandOf(scorePercent),
            rank = 0,
            valid = true
        )
    }

    /** 分数档归类：优 ≥80，良 60–80，中 40–60，差 <40；边界归较低一档。 */
    private fun bandOf(scorePercent: Double): String = when {
        scorePercent >= SCORE_HIGH -> "优"
        scorePercent >= SCORE_GOOD -> "良"
        scorePercent >= SCORE_MID -> "中"
        else -> "差"
    }

    /** 方案注记：返回方案名加权重配比，供榜单头部直接展示。 */
    fun describeScheme(scheme: WeightScheme): String =
        "${scheme.label}（均匀度 ${scheme.evennessWeight} : 釉厚 ${scheme.glazeWeight}）"

    /** 权重配比：返回均匀度权重与釉厚权重的二元组，供权重切换核对。 */
    fun weightPair(scheme: WeightScheme): Pair<Double, Double> =
        scheme.evennessWeight to scheme.glazeWeight

    /** 是否均衡方案：两套权重各半时为真，供统计层分流展示。 */
    fun isBalancedScheme(scheme: WeightScheme): Boolean =
        scheme == WeightScheme.BALANCED

    /** 可用方案列表：与 Model 全集一致，供方案切换入口遍历。 */
    fun schemeList(): List<WeightScheme> = WEIGHT_SCHEMES

    /** 默认方案：未指定权重时回退到此方案。 */
    fun defaultScheme(): WeightScheme = DEFAULT_SCHEME

    /** 可用方案数量：供方案计数与完整性校验。 */
    fun schemeSize(): Int = WEIGHT_SCHEMES.size

    /** 方案标签：直接取枚举标签，供榜单与设置页展示。 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.label

    /** 方案说明：直接取枚举说明，供方案旁注展示。 */
    fun schemeDescription(scheme: WeightScheme): String = scheme.description

    /** 默认方案标签：未指定方案时界面展示用。 */
    fun defaultSchemeLabel(): String = DEFAULT_SCHEME.label

    /**
     * 名次百分位：返回标识到百分位名次（0–1，越高越靠前）的映射。
     * 用途：跨批次比较枕品所处位置；名次第一为 1.0，末位按比例递减。
     */
    fun percentileRanks(
        items: List<PillowScoreItem>,
        scheme: WeightScheme
    ): Map<String, Double> {
        val ranked = rank(items, scheme, items.size)
        val total = ranked.size.coerceAtLeast(1)
        return ranked.mapIndexed { index, entry ->
            entry.id to 1.0 - index.toDouble() / total
        }.toMap()
    }

    /**
     * 并列分组：按总分把枕品归组，同分为一组。
     * 用途：榜单出现同分并列时，按组决定是否整组入围；返回分数到标识列表的映射。
     */
    fun tieGroups(
        items: List<PillowScoreItem>,
        scheme: WeightScheme
    ): Map<Double, List<String>> {
        return rank(items, scheme, items.size)
            .groupBy { it.totalScore }
            .mapValues { (_, entries) -> entries.map { it.id } }
    }

    /** 截断到 [0,1]：归一化的共用收口，防止越界量纲把总分抬出 0–1。 */
    private fun clamp01(value: Double): Double = when {
        value < 0.0 -> 0.0
        value > 1.0 -> 1.0
        else -> value
    }
}
