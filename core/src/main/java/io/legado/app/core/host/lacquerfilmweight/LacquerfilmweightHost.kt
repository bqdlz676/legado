package io.legado.app.core.host.lacquerfilmweight

import kotlin.math.max


/**
 * 双权重排序宿主。
 * 流程：校验 → 组内归一 → 双权重打分 → 确定性排序 → 切 TopK。
 * 纯函数：不持可变状态，同一组输入与方案多次排序结果一致。
 */
class LacquerfilmweightHost {

    /** 主入口：items 为空或含非法值时返回带错误码的确定结果，不抛异常。 */
    fun rank(items: List<WeightItem>, k: Int, scheme: WeightScheme): WeightResult {
        val code = validate(items)
        if (code != WeightErrorCode.OK) {
            return WeightResult(code, scheme.label, emptyList(), emptyList(), messageFor(code))
        }
        val maxArea = items.maxByOrNull { it.area }?.area ?: 0.0
        val maxHours = items.maxByOrNull { it.hours }?.hours ?: 0.0
        val scored = items.map { item -> score(item, maxArea, maxHours, scheme) }
            .sortedWith(
                compareByDescending<WeightScore> { it.composite }
                    .thenBy { it.id }
            )
            .mapIndexed { index, score -> score.copy(rank = index + 1) }
        val topK = scored.take(k.coerceAtLeast(0))
        return WeightResult(
            code = WeightErrorCode.OK,
            schemeLabel = scheme.label,
            scores = scored,
            topK = topK,
            message = "排序完成，共 ${scored.size} 条",
        )
    }

    /** 两套方案各排一遍：供对照比选，方案之间互不影响。 */
    fun rankBySchemes(items: List<WeightItem>, k: Int): Map<WeightScheme, WeightResult> =
        WeightScheme.values().associateWith { scheme -> rank(items, k, scheme) }

    /**
     * 校验：先空表，再 NaN，再负值。
     * NaN 先于负值判，避免 NaN 比较落入负值分支而错误码失真。
     */
    private fun validate(items: List<WeightItem>): Int {
        if (items.isEmpty()) {
            return WeightErrorCode.EMPTY_ITEMS
        }
        for (item in items) {
            if (!isValidItem(item)) {
                return if (!item.area.isFinite() || !item.hours.isFinite()) {
                    WeightErrorCode.NAN_INPUT
                } else {
                    WeightErrorCode.NEGATIVE_INPUT
                }
            }
        }
        return WeightErrorCode.OK
    }

    /** 单条是否可参与打分：非 NaN 且非负。抽出供上层过滤复用。 */
    fun isValidItem(item: WeightItem): Boolean =
        item.area.isFinite() && item.hours.isFinite() && item.area >= 0.0 && item.hours >= 0.0

    private fun messageFor(code: Int): String = when (code) {
        WeightErrorCode.EMPTY_ITEMS -> "待排序列表为空"
        WeightErrorCode.NAN_INPUT -> "输入含 NaN，无法打分"
        WeightErrorCode.NEGATIVE_INPUT -> "面积或工时为负，无法打分"
        else -> "未知错误"
    }

    /** 面积归一：组内最大面积为 0 时记 0，避免除零。 */
    fun normalizeArea(area: Double, maxArea: Double): Double =
        if (maxArea > 0.0) area / maxArea else 0.0

    /** 工时归一：越短越好，得分 = 1 - 工时/最大工时，夹在 [0,1]。 */
    fun normalizeHours(hours: Double, maxHours: Double): Double {
        val raw = if (maxHours > 0.0) 1.0 - hours / maxHours else 0.0
        return raw.coerceIn(0.0, 1.0)
    }

    /**
     * 单条打分。
     * 面积得分与工时得分先归一到 0–1，再按方案权重合成总分；
     * 贡献占比 = 段内加权分 / 总分，总分为 0 时各记 0.5 兜底。
     */
    private fun score(
        item: WeightItem,
        maxArea: Double,
        maxHours: Double,
        scheme: WeightScheme,
    ): WeightScore {
        val areaScore = normalizeArea(item.area, maxArea)
        val hourScore = normalizeHours(item.hours, maxHours)
        val areaSegment = scheme.areaWeight * areaScore
        val hourSegment = scheme.hourWeight * hourScore
        val composite = areaSegment + hourSegment
        val areaRatio = if (composite > 0.0) areaSegment / composite else WeightBasis.RATIO_FALLBACK
        val hourRatio = 1.0 - areaRatio
        return WeightScore(
            rank = 0,
            id = item.id,
            area = item.area,
            hours = item.hours,
            areaScore = areaScore,
            hourScore = hourScore,
            composite = composite,
            areaRatio = areaRatio,
            hourRatio = hourRatio,
            schemeLabel = scheme.label,
        )
    }

    /** 由打分结果拆出贡献明细：两段绝对分与归一化单项分列。 */
    fun breakdown(score: WeightScore, scheme: WeightScheme): WeightBreakdown {
        val areaSegment = scheme.areaWeight * score.areaScore
        val hourSegment = scheme.hourWeight * score.hourScore
        return WeightBreakdown(
            id = score.id,
            areaNorm = score.areaScore,
            hourNorm = score.hourScore,
            areaSegment = areaSegment,
            hourSegment = hourSegment,
            composite = score.composite,
        )
    }

    /** 一条一句话注记：编号、总分、面积段占比，便于榜单卡片直出。 */
    fun describe(score: WeightScore): String =
        "${score.id}｜总分 ${"%.3f".format(score.composite)}｜面积段占比 ${"%.2f".format(score.areaRatio)}"

    /** 过滤出可参与打分的条目：NaN 与负值剔除，不改动原列表顺序。 */
    fun filterValid(items: List<WeightItem>): List<WeightItem> =
        items.filter { isValidItem(it) }

    /** 榜单视图：从 TopK 切片映射出卡片所需的精简条目。 */
    fun topView(result: WeightResult): List<WeightTopView> =
        result.topK.map { score ->
            WeightTopView(
                rank = score.rank,
                id = score.id,
                composite = score.composite,
                areaRatio = score.areaRatio,
            )
        }

    /** 全量贡献明细：逐条拆出两段绝对分，供复盘总分构成。 */
    fun breakdownList(result: WeightResult, scheme: WeightScheme): List<WeightBreakdown> =
        result.scores.map { breakdown(it, scheme) }

    /** 榜首编号：空结果返回空串，不给 null。 */
    fun topId(result: WeightResult): String = result.topK.firstOrNull()?.id ?: ""

    /** 结果条目数：空结果记 0。 */
    fun entryCount(result: WeightResult): Int = result.scores.size

    /** 条目的平均总分：空结果记 0，避免除零。 */
    fun averageComposite(result: WeightResult): Double {
        if (result.scores.isEmpty()) {
            return 0.0
        }
        return result.scores.sumOf { it.composite } / result.scores.size
    }

    /** 排序后的编号序列：供断言与上层核对顺序。 */
    fun rankedIds(result: WeightResult): List<String> =
        result.scores.map { it.id }

    /** 方案一句话说明：随结果带出，便于界面标注口径。 */
    fun schemeDescription(scheme: WeightScheme): String = scheme.description

    /** 全部可选方案：供界面切换下拉逐项列出。 */
    fun schemes(): List<WeightScheme> = WeightScheme.values().toList()

    /** 按标签反查方案，标签未命中回退均衡方案，不给 null。 */
    fun schemeOfLabel(label: String): WeightScheme =
        WeightScheme.values().firstOrNull { it.label == label } ?: WeightScheme.BALANCED

    /** 累计统计：并入一次排序快照，刷新最优总分与两套方案的调用次数。 */
    fun record(stats: WeightStats, sample: WeightSample): WeightStats {
        val balancedDelta = if (sample.ok && sample.scheme == WeightScheme.BALANCED) 1 else 0
        val areaFirstDelta = if (sample.ok && sample.scheme == WeightScheme.AREA_FIRST) 1 else 0
        val nextBest = when {
            !sample.ok -> stats.bestComposite
            stats.rankedCount == 0 -> sample.bestComposite
            else -> max(stats.bestComposite, sample.bestComposite)
        }
        return stats.copy(
            rankedCount = stats.rankedCount + if (sample.ok) 1 else 0,
            topKCalls = stats.topKCalls + 1,
            totalItems = stats.totalItems + sample.ranked,
            bestComposite = nextBest,
            balancedCount = stats.balancedCount + balancedDelta,
            areaFirstCount = stats.areaFirstCount + areaFirstDelta,
        )
    }

    /** 由排序结果构造统计样本。 */
    fun toSample(result: WeightResult, scheme: WeightScheme): WeightSample {
        val best = result.scores.firstOrNull()?.composite ?: 0.0
        return WeightSample(
            ranked = result.scores.size,
            bestComposite = best,
            scheme = scheme,
            ok = result.ok,
        )
    }
}
