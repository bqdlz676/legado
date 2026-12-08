package io.legado.app.core.host.buoyancyweight

import kotlin.math.abs

/**
 * 双权重排序 Host（buoyancyweight）。
 *
 * 职责：队列内归一浮载比与耗竹两项指标，按所选权重方案合成总分，降序输出榜单与 TopK，
 * 并逐条拆出浮载段、耗竹段贡献占比。非法条目与空队列走兜底分支，不抛异常、禁除零。
 */
object BuoyancyWeightHost {

    /**
     * 浮载比：额定载重 / 用竹根数（千克每根）。
     * 为什么用每根载重而不是总载重：总载重高可能只是多用了竹，浮载比才反映竹材利用效率。
     * 根数非正时返回 0.0，不做除法。
     */
    fun buoyRatio(item: BuoyancyWeightItem): Double {
        if (item.poleCount <= 0 || !item.ratedLoadKg.isFinite() || item.ratedLoadKg < 0.0) return 0.0
        return item.ratedLoadKg / item.poleCount
    }

    /** 条目是否可参与排序：根数为正、载重有限非负、编号非空。 */
    private fun isValid(item: BuoyancyWeightItem): Boolean =
        item.poleCount > 0 &&
            item.ratedLoadKg.isFinite() &&
            item.ratedLoadKg >= 0.0 &&
            item.id.isNotBlank()

    /**
     * min-max 归一到 0–1。
     *
     * higherBetter = true 时越大分越高；false 时越小分越高（耗竹指标）。
     * 队列最大最小相等时，所有条目取中性分 0.5：此时两项指标无差异，
     * 取 0.5 既不偏向省竹也不偏向多载，避免除零后出现 NaN 污染榜单。
     */
    private fun normalize(values: List<Double>, higherBetter: Boolean): List<Double> {
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 0.0
        val span = max - min
        if (!span.isFinite() || span <= 0.0) return values.map { 0.5 }
        return values.map { v ->
            val raw = (v - min) / span
            if (higherBetter) raw else 1.0 - raw
        }
    }

    /**
     * 主入口：对一批筏次排序。
     *
     * 流程：过滤非法条目 → 取浮载比与耗竹两组值 → 分别归一 → 按方案权重合成 →
     * 降序排名（同分按编号升序兜底，保证榜单确定可复现）→ 截取 TopK。
     */
    fun rank(
        items: List<BuoyancyWeightItem>,
        scheme: WeightScheme = WeightScheme.BALANCED,
        topK: Int = 3,
    ): BuoyancyWeightRankResult = rankWithMode(items, scheme, topK, NormalizeMode.MIN_MAX)

    /**
     * 指定归一方式出榜：跨度归一抗样本整体偏移，名次归一抗极端值拉偏。
     * 其余流程与 rank 一致：过滤非法 → 归一 → 加权合成 → 降序排名 → 截取 TopK。
     */
    fun rankWithMode(
        items: List<BuoyancyWeightItem>,
        scheme: WeightScheme,
        topK: Int,
        mode: NormalizeMode,
    ): BuoyancyWeightRankResult {
        if (items.isEmpty()) {
            return BuoyancyWeightRankResult.fail(scheme, BuoyancyWeightRankResult.CODE_EMPTY, "筏次队列为空")
        }
        val valid = items.filter { isValid(it) }
        if (valid.isEmpty()) {
            return BuoyancyWeightRankResult.fail(scheme, BuoyancyWeightRankResult.CODE_INVALID_ITEM, "没有可参与排序的合法筏次")
        }

        val ratios = valid.map { buoyRatio(it) }
        val poles = valid.map { it.poleCount.toDouble() }
        val buoyScores = if (mode == NormalizeMode.RANK) {
            rankNormalize(ratios, higherBetter = true)
        } else {
            normalize(ratios, higherBetter = true)
        }
        val costScores = if (mode == NormalizeMode.RANK) {
            rankNormalize(poles, higherBetter = false)
        } else {
            normalize(poles, higherBetter = false)
        }

        val scored = valid.indices.map { i ->
            val buoyPart = scheme.buoyancyWeight * buoyScores[i]
            val costPart = scheme.costWeight * costScores[i]
            val composite = buoyPart + costPart
            // 贡献占比：两段加权值在合成分内的份额；合成分非正时两段都记 0，禁除零。
            val buoyShare = if (composite > 0.0) buoyPart / composite else 0.0
            val costShare = if (composite > 0.0) costPart / composite else 0.0
            BuoyancyWeightScore(
                item = valid[i],
                buoyRatio = ratios[i],
                buoyScore = buoyScores[i],
                costScore = costScores[i],
                composite = composite,
                buoyShare = buoyShare,
                costShare = costShare,
                rank = 0,
            )
        }

        val ordered = scored.sortedWith(
            compareByDescending<BuoyancyWeightScore> { it.composite }.thenBy { it.item.id }
        ).mapIndexed { index, score -> score.copy(rank = index + 1) }

        val k = if (topK < 0) 0 else topK
        val top = ordered.take(k)
        return BuoyancyWeightRankResult.ok(scheme, top, ordered)
    }

    /**
     * 名次归一：按值的升序名次折算 0–1。
     * 为什么提供名次口径：min-max 会被一条极端值拉宽跨度，其余条目分数被压到低位；
     * 名次归一只看相对先后，适合样本少、离群值多的备料队列。
     */
    private fun rankNormalize(values: List<Double>, higherBetter: Boolean): List<Double> {
        val n = values.size
        if (n <= 1) return values.map { 0.5 }
        val order = values.indices.sortedBy { values[it] }
        val scores = DoubleArray(n)
        order.forEachIndexed { rank, idx ->
            val rankScore = rank.toDouble() / (n - 1)
            scores[idx] = if (higherBetter) rankScore else 1.0 - rankScore
        }
        return scores.toList()
    }

    /**
     * 两条筏次在指定方案下的先后比较：正数为 a 在前，负数为 b 在前，零为同分。
     * 口径：先比浮载比（方案浮载权重越高越看重此项），比平再比用竹根数（少者在前）；
     * 单条离队无队列归一参照，故只做相对先后，分数口径以 rank 榜单为准。
     */
    fun compare(a: BuoyancyWeightItem, b: BuoyancyWeightItem, scheme: WeightScheme): Int {
        val ratioA = buoyRatio(a)
        val ratioB = buoyRatio(b)
        val ratioCmp = ratioA.compareTo(ratioB)
        if (ratioCmp != 0) {
            // 省竹优先方案弱化浮载差异：比值差小于阈值时直接落到耗竹比较。
            val gap = abs(ratioA - ratioB)
            val sensitivity = if (scheme == WeightScheme.BAMBOO_SAVING) 1.0 else 0.0
            if (gap >= sensitivity) return ratioCmp
        }
        return b.poleCount.compareTo(a.poleCount)
    }

    /**
     * 两套方案各自的榜首编号。
     * 口径：分别按均衡与省竹优先出榜，取各自第一条；队列非法时对应编号为空串。
     */
    fun winnersByScheme(items: List<BuoyancyWeightItem>): Map<WeightScheme, String> {
        return WeightScheme.values().associateWith { scheme ->
            rank(items, scheme, 1).topK.firstOrNull()?.item?.id ?: ""
        }
    }

    /**
     * 方案敏感度：两套方案榜首是否不同。
     * 口径：榜首换人说明排序结论依赖权重选择，排程需注明方案；榜首不变则两套口径一致。
     */
    fun schemeSensitive(items: List<BuoyancyWeightItem>): Boolean {
        val winners = winnersByScheme(items)
        val first = winners.values.firstOrNull() ?: return false
        return winners.values.any { it != first }
    }

    /** 按浮载比下限过滤条目；低于阈值的不进榜单。阈值非正时不过滤。 */
    fun filterByMinRatio(items: List<BuoyancyWeightItem>, minRatio: Double): List<BuoyancyWeightItem> {
        if (minRatio.isNaN() || minRatio <= 0.0) return items
        return items.filter { buoyRatio(it) >= minRatio }
    }

    /** 榜单最高合成分；空榜返回 0.0。 */
    fun maxComposite(result: BuoyancyWeightRankResult): Double =
        result.all.maxOfOrNull { it.composite } ?: 0.0

    /** 榜单最低合成分；空榜返回 0.0。 */
    fun minComposite(result: BuoyancyWeightRankResult): Double =
        result.all.minOfOrNull { it.composite } ?: 0.0

    /** 全部可选权重方案，供界面与注记枚举。 */
    fun availableSchemes(): List<WeightScheme> = WeightScheme.values().toList()

    /** 方案权重对（浮载权重, 耗竹权重），供排程直接取数。 */
    fun weightPair(scheme: WeightScheme): Pair<Double, Double> =
        scheme.buoyancyWeight to scheme.costWeight

    /** 方案权重说明文案，供注记对照。 */
    fun schemeSummary(scheme: WeightScheme): String =
        "${scheme.label}：浮载权重 ${scheme.buoyancyWeight}，耗竹权重 ${scheme.costWeight}"
}
