package io.legado.app.core.host.heatspreadweight

/**
 * 双权重排序宿主：按受热面积与耗铁两套权重方案对釜品打分排序。
 *
 * 为什么归一化到批次最大值：受热面积与耗铁量量纲不同、数值跨度大，
 * 直接加权会让大数项压过小数项；除以批次最大值后两项都落在 0–1。
 * 耗铁方向取反：耗铁越低越省，故省铁度 = 1 − 耗铁/最大耗铁。
 * 适用条件：条目为非负有限值；非法条目剔除并在统计侧计数，不抛异常。
 */
object HeatSpreadWeightHost {

    /** 方案名：均衡，受热与省铁各占一半。 */
    const val SCHEME_BALANCED = "均衡"

    /** 方案名：省铁优先，提高耗铁段权重，压制费铁釜品。 */
    const val SCHEME_IRON_SAVING = "省铁优先"

    /** 均衡方案受热段权重。 */
    private const val BALANCED_HEAT_WEIGHT = 0.5

    /** 均衡方案省铁段权重。 */
    private const val BALANCED_IRON_WEIGHT = 0.5

    /** 省铁优先方案受热段权重。 */
    private const val SAVING_HEAT_WEIGHT = 0.35

    /** 省铁优先方案耗铁段权重。 */
    private const val SAVING_IRON_WEIGHT = 0.65

    /**
     * 对一批釜品打分并返回 TopK。
     * 排序：合成分降序，同分按名号升序，保证重复调用名次确定。
     * topK 非正返回空列表；大于条目数时取全部，不越界。
     */
    fun rank(
        items: List<HeatSpreadWeightItem>,
        scheme: String,
        topK: Int
    ): List<HeatSpreadWeightScore> {
        val valid = filterValid(items)
        if (valid.isEmpty() || topK <= 0) return emptyList()

        val scored = scoreAll(valid, scheme)
        val ordered = scored.sortedWith(
            compareByDescending<HeatSpreadWeightScore> { it.score }
                .thenBy { it.name }
        )
        val limited = if (topK >= ordered.size) ordered else ordered.take(topK)
        return limited.mapIndexed { index, score ->
            score.copy(rank = index + 1)
        }
    }

    /**
     * 取榜尾 K 名：用料复盘时看费铁、弱受热的末位釜品。
     * 排序口径与 [rank] 一致，仅截取反向后的前 K 条。
     */
    fun rankBottom(
        items: List<HeatSpreadWeightItem>,
        scheme: String,
        bottomK: Int
    ): List<HeatSpreadWeightScore> {
        val valid = filterValid(items)
        if (valid.isEmpty() || bottomK <= 0) return emptyList()
        val scored = scoreAll(valid, scheme)
        val reversed = scored.sortedWith(
            compareBy<HeatSpreadWeightScore> { it.score }
                .thenBy { it.name }
        )
        val limited = if (bottomK >= reversed.size) reversed else reversed.take(bottomK)
        return limited.mapIndexed { index, score ->
            score.copy(rank = valid.size - index)
        }
    }

    /** 剔除非法条目：非有限值或负值不进入打分，避免污染批次最大值。 */
    fun filterValid(items: List<HeatSpreadWeightItem>): List<HeatSpreadWeightItem> =
        items.filter { item ->
            isNonNegativeFinite(item.heatedArea) &&
                isNonNegativeFinite(item.ironConsumption) &&
                item.name.isNotEmpty()
        }

    /** 判定非负有限值：NaN、无穷、负数均淘汰。 */
    private fun isNonNegativeFinite(v: Double): Boolean =
        !v.isNaN() && !v.isInfinite() && v >= 0.0

    /** 批次最大受热面积；空列表已在调用前排除，这里再兜一次零值。 */
    private fun maxOfArea(items: List<HeatSpreadWeightItem>): Double =
        items.maxOfOrNull { it.heatedArea } ?: 0.0

    /** 批次最大耗铁量；同上兜底。 */
    private fun maxOfIron(items: List<HeatSpreadWeightItem>): Double =
        items.maxOfOrNull { it.ironConsumption } ?: 0.0

    /** 整批评分：先取批次极值，再逐条归一化与加权。 */
    private fun scoreAll(
        valid: List<HeatSpreadWeightItem>,
        scheme: String
    ): List<HeatSpreadWeightScore> {
        val maxArea = maxOfArea(valid)
        val maxIron = maxOfIron(valid)
        val (heatWeight, ironWeight) = weightsOf(scheme)
        val schemeName = schemeNameOf(scheme)
        return valid.map { item ->
            val heatNorm = normalize(item.heatedArea, maxArea)
            val ironSaving = 1.0 - normalize(item.ironConsumption, maxIron)
            val heatPart = heatWeight * heatNorm
            val ironPart = ironWeight * ironSaving
            val total = heatPart + ironPart
            val shares = splitShares(heatPart, ironPart)
            HeatSpreadWeightScore(
                name = item.name,
                heatedArea = item.heatedArea,
                ironConsumption = item.ironConsumption,
                heatNorm = heatNorm,
                ironSaving = ironSaving,
                heatPart = heatPart,
                ironPart = ironPart,
                heatShare = shares.first,
                ironShare = shares.second,
                score = total,
                rank = 0,
                scheme = schemeName
            )
        }
    }

    /**
     * 归一化：值 / 批次最大值；最大值为 0（整批都为零）时记 1.0，
     * 表示该项不构成区分度，两段评分退化为中性，而不是除零爆 NaN。
     */
    private fun normalize(value: Double, maximum: Double): Double =
        if (maximum <= 0.0) 1.0 else value / maximum

    /** 按方案名取权重；未识别方案回落到均衡，不擅自抛错。 */
    private fun weightsOf(scheme: String): Pair<Double, Double> = when (scheme) {
        SCHEME_IRON_SAVING -> SAVING_HEAT_WEIGHT to SAVING_IRON_WEIGHT
        else -> BALANCED_HEAT_WEIGHT to BALANCED_IRON_WEIGHT
    }

    /** 方案名落档：未识别记为均衡，与权重回落保持一致。 */
    private fun schemeNameOf(scheme: String): String =
        if (scheme == SCHEME_IRON_SAVING) SCHEME_IRON_SAVING else SCHEME_BALANCED

    /**
     * 两段贡献分解：分母为两段加权分之和；和为零时各取 0.5，
     * 保证占比恒为 0–1 且两段互补。
     */
    private fun splitShares(heatPart: Double, ironPart: Double): Pair<Double, Double> {
        val total = heatPart + ironPart
        if (total <= 0.0) return 0.5 to 0.5
        val heat = heatPart / total
        return heat to (1.0 - heat)
    }

    /** 方案受热段权重对外只读暴露：统计与界面回显用。 */
    fun heatWeightOf(scheme: String): Double = weightsOf(scheme).first

    /** 方案省铁段权重对外只读暴露：与受热权重互补。 */
    fun ironWeightOf(scheme: String): Double = weightsOf(scheme).second

    /** 是否存在同分并列：相邻两条合成分相等即视为并列，供名次标注。 */
    fun hasTie(scores: List<HeatSpreadWeightScore>): Boolean {
        for (i in 1 until scores.size) {
            if (scores[i].score == scores[i - 1].score) return true
        }
        return false
    }

    /** 方案清单：供界面枚举与测试对照。 */
    fun schemes(): List<String> = listOf(SCHEME_BALANCED, SCHEME_IRON_SAVING)

    /** 方案说明文本：回显权重配比，避免使用者只看方案名不知倾向。 */
    fun schemeDescription(scheme: String): String {
        val (hw, iw) = weightsOf(scheme)
        return "${schemeNameOf(scheme)}：受热 $hw，省铁 $iw"
    }

    /** 取上榜名号清单：名次顺序落名，供榜单直读。 */
    fun topNames(scores: List<HeatSpreadWeightScore>): List<String> =
        scores.map { it.name }

    /** 榜尾名号：评分最低者；空列表返回空串。 */
    fun weakestName(scores: List<HeatSpreadWeightScore>): String =
        scores.minByOrNull { it.score }?.name ?: ""

    /** 按方案筛选评分结果：两套方案混排时分流用。 */
    fun filterByScheme(
        scores: List<HeatSpreadWeightScore>,
        scheme: String
    ): List<HeatSpreadWeightScore> =
        scores.filter { it.scheme == schemeNameOf(scheme) }

    /** 条目双原始量对照：受热面积与耗铁量打包返回，供明细行展示。 */
    fun rawPair(item: HeatSpreadWeightItem): Pair<Double, Double> =
        item.heatedArea to item.ironConsumption

    /** 方案权重对外只读返回：配对形式，供界面回显配比。 */
    fun weightPair(scheme: String): Pair<Double, Double> = weightsOf(scheme)

    /**
     * 重名条目清单：同名釜品会让榜单名次对照失真，
     * 只返回出现两次及以上的名号，空列表表示名号唯一。
     */
    fun duplicateNames(scores: List<HeatSpreadWeightScore>): List<String> {
        val seen = HashMap<String, Int>()
        for (score in scores) {
            seen[score.name] = (seen[score.name] ?: 0) + 1
        }
        return seen.filter { it.value > 1 }.keys.toList()
    }

    /** 批次受热面积最大值：供归一化口径外部复核。 */
    fun maxAreaOf(items: List<HeatSpreadWeightItem>): Double =
        maxOfArea(filterValid(items))

    /** 批次耗铁量最大值：同上，省铁度归一化的复核基准。 */
    fun maxIronOf(items: List<HeatSpreadWeightItem>): Double =
        maxOfIron(filterValid(items))
}
