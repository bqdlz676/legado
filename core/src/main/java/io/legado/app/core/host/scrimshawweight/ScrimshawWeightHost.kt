package io.legado.app.core.host.scrimshawweight

/**
 * 双权重排序 Host。
 * 纯函数：同批次同方案重复排序结果一致；归一化与分解全部带除零保护。
 */
class ScrimshawWeightHost {

    companion object {
        /** 综合分判零阈值：低于此值视为零分，贡献分解不再按零除。 */
        const val SCORE_EPS: Double = 1e-12
    }

    /**
     * 排序主算路。
     * 校验顺序：空批次 → 非有限值 → 负值；任一不过即返回确定空结果，不落半成品名次。
     */
    fun rank(items: List<ScrimshawWeightItem>, scheme: ScrimshawScheme, topK: Int): ScrimshawWeightResult {
        if (items.isEmpty()) {
            return fail(ScrimshawWeightCode.EMPTY_BATCH, "雕件批次为空，无对象可排")
        }
        val nonFinite = items.any { !it.area.isFinite() || !it.hours.isFinite() }
        if (nonFinite) {
            return fail(ScrimshawWeightCode.NOT_FINITE, "面积或工时含 NaN / 无穷大")
        }
        val negative = items.any { it.area < 0.0 || it.hours < 0.0 }
        if (negative) {
            return fail(ScrimshawWeightCode.NEGATIVE_VALUE, "面积或工时不能为负")
        }

        val maxArea = items.maxOf { it.area }
        val maxHours = items.maxOf { it.hours }
        val scored = items.map { item ->
            scoreRank(item, scheme, maxArea, maxHours)
        }

        val sorted = scored.sortedWith(
            compareByDescending<ScrimshawRank> { it.score }.thenBy { it.id }
        )
        val ranked = sorted.mapIndexed { index, r -> r.copy(rank = index + 1) }
        val k = clampK(topK, ranked.size)
        return ScrimshawWeightResult(
            status = ScrimshawWeightCode.OK,
            scheme = scheme,
            ranks = ranked,
            topK = ranked.take(k),
            message = "按${scheme.label}方案排序完成"
        )
    }

    /**
     * 单件计分与分解：归一化 → 加权综合分 → 两段贡献占比。
     * 抽成独立方法：Stats 与测试可复用同一口径，避免两处各算一套分。
     */
    private fun scoreRank(
        item: ScrimshawWeightItem,
        scheme: ScrimshawScheme,
        maxArea: Double,
        maxHours: Double
    ): ScrimshawRank {
        val areaNorm = normalize(item.area, maxArea)
        val hourNorm = normalize(item.hours, maxHours)
        val score = scheme.areaWeight * areaNorm + scheme.hourWeight * hourNorm
        val shares = splitShares(scheme, areaNorm, hourNorm, score)
        return ScrimshawRank(
            id = item.id,
            score = score,
            areaShare = shares.first,
            hourShare = shares.second,
            rank = 0,
            areaNorm = areaNorm,
            hourNorm = hourNorm
        )
    }

    /**
     * 归一化：件值 / 批内最大值，把面积与工时拉到同一 0..1 量纲再加权。
     * 除零保护：最大值不大于零时归一化回零，避免全零批次出现 0/0。
     */
    fun normalize(value: Double, max: Double): Double {
        if (max <= 0.0) {
            return 0.0
        }
        return value / max
    }

    /**
     * 贡献分解：面积段占比 = 面积加权项 / 综合分，工时段同理。
     * 综合分近零时两段占比都记零：全零件没有可分解的贡献，硬除会得到 NaN。
     */
    private fun splitShares(
        scheme: ScrimshawScheme,
        areaNorm: Double,
        hourNorm: Double,
        score: Double
    ): Pair<Double, Double> {
        if (score <= SCORE_EPS) {
            return 0.0 to 0.0
        }
        val areaPart = scheme.areaWeight * areaNorm
        val hourPart = scheme.hourWeight * hourNorm
        return areaPart / score to hourPart / score
    }

    /** K 值夹紧：负数按 0，超件数按全量；调用方传错不抛异常。 */
    private fun clampK(k: Int, size: Int): Int {
        return when {
            k <= 0 -> 0
            k >= size -> size
            else -> k
        }
    }

    /**
     * 两条名次比较：综合分高者在前，平分按 id 字典序。
     * 与排序链口径一致，供外部稳定二次排序复用。
     */
    fun compareRank(a: ScrimshawRank, b: ScrimshawRank): Int {
        val byScore = b.score.compareTo(a.score)
        return if (byScore != 0) byScore else a.id.compareTo(b.id)
    }

    /** 单件校验：返回错误码，通过回 null；批量校验在主算路统一做。 */
    fun validateItem(item: ScrimshawWeightItem): ScrimshawWeightCode? {
        if (!item.area.isFinite() || !item.hours.isFinite()) {
            return ScrimshawWeightCode.NOT_FINITE
        }
        if (item.area < 0.0 || item.hours < 0.0) {
            return ScrimshawWeightCode.NEGATIVE_VALUE
        }
        return null
    }

    /** 名次翻成一句可读说明：含主导段与贡献百分比，台账直接展示。 */
    fun describe(rank: ScrimshawRank): String {
        return "#${rank.rank} ${rank.id}｜综合 ${"%.3f".format(rank.score)}｜${rank.driver}驱动"
    }

    /** 方案目录回链：界面切换方案时从此处取选项，不另造字符串列表。 */
    fun availableSchemes(): List<ScrimshawScheme> = ScrimshawScheme.CATALOG

    /** 失败结果：名次与 TopK 都为空列表，状态码与理由落库，禁止 null。 */
    private fun fail(code: ScrimshawWeightCode, message: String): ScrimshawWeightResult {
        return ScrimshawWeightResult(
            status = code,
            scheme = ScrimshawScheme.BALANCED,
            ranks = emptyList(),
            topK = emptyList(),
            message = message
        )
    }
}
