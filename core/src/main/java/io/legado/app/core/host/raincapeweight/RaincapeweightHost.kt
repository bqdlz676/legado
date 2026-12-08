package io.legado.app.core.host.raincapeweight

import kotlin.math.isFinite

/**
 * 双权重排序 Host：清洗非法笠品 → 归一化 → 加权打分 → 降序取 TopK。
 * 非法条目（非有限值或负面积/负工时）剔除并计数，不参与排序、不抛异常。
 */
class RaincapeweightHost {

    /**
     * 排序主入口。
     * @param items 待排笠品
     * @param scheme 权重方案
     * @param k 取前 K 名；k 小于 1 按 1 处理，大于样本数按全量处理。
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, k: Int): WeightRanking {
        val valid = items.filter { isValid(it) }
        val invalidCount = items.size - valid.size

        if (valid.isEmpty()) {
            // 空态/全非法：返回空榜，invalidCount 如实记录，不抛异常。
            return WeightRanking(
                schemeLabel = scheme.label,
                schemeName = scheme.name,
                topK = emptyList(),
                all = emptyList(),
                invalidCount = invalidCount
            )
        }

        val areas = valid.map { it.area }
        val hours = valid.map { it.hours }
        val areaMin = areas.minOrNull() ?: 0.0
        val areaMax = areas.maxOrNull() ?: 0.0
        val timeMin = hours.minOrNull() ?: 0.0
        val timeMax = hours.maxOrNull() ?: 0.0

        val scores = valid.map { item ->
            val areaScore = WeightMath.normalizeArea(item.area, areaMin, areaMax)
            val timeScore = WeightMath.normalizeTime(item.hours, timeMin, timeMax)
            val total = WeightMath.total(areaScore, timeScore, scheme)
            val (areaShare, timeShare) = WeightMath.shares(areaScore, timeScore, scheme)
            WeightScore(
                id = item.id,
                areaRaw = item.area,
                hoursRaw = item.hours,
                areaScore = areaScore,
                timeScore = timeScore,
                areaShare = areaShare,
                timeShare = timeShare,
                total = total
            )
        }

        // 排序：总分降序；总分相同时按 id 字典序升序，保证并列名次结果确定可复现。
        val ordered = scores.sortedWith(
            compareByDescending<WeightScore> { it.total }.thenBy { it.id }
        )

        val safeK = when {
            k < 1 -> 1
            k > ordered.size -> ordered.size
            else -> k
        }
        val topK = ordered.take(safeK)

        return WeightRanking(
            schemeLabel = scheme.label,
            schemeName = scheme.name,
            topK = topK,
            all = ordered,
            invalidCount = invalidCount
        )
    }

    /** 方案切换对照：同一样本在两套方案下各出一榜，便于比较口径差异。 */
    fun rankBoth(items: List<WeightItem>, k: Int): Map<WeightScheme, WeightRanking> {
        return mapOf(
            WeightScheme.BALANCED to rank(items, WeightScheme.BALANCED, k),
            WeightScheme.AREA_FIRST to rank(items, WeightScheme.AREA_FIRST, k)
        )
    }

    /**
     * 两方案敏感度对照：逐位比较两套榜单的名次，记下错位条数；
     * 榜首是否一致单独标出。样本为空时错位 0、榜首记空串。
     */
    fun compareSchemes(items: List<WeightItem>): SchemeComparison {
        val balanced = rank(items, WeightScheme.BALANCED, items.size).all
        val areaFirst = rank(items, WeightScheme.AREA_FIRST, items.size).all
        val balancedIds = balanced.map { it.id }
        val areaIds = areaFirst.map { it.id }
        var flips = 0
        val limit = minOf(balancedIds.size, areaIds.size)
        for (i in 0 until limit) {
            if (balancedIds[i] != areaIds[i]) {
                flips += 1
            }
        }
        val balancedTop = balancedIds.firstOrNull() ?: ""
        val areaTop = areaIds.firstOrNull() ?: ""
        return SchemeComparison(
            balancedTop = balancedTop,
            areaFirstTop = areaTop,
            rankFlips = flips,
            topStable = balancedTop == areaTop
        )
    }

    /** 面积门槛筛选：面积达标的留下，不达标的淘汰；门槛为负时按全留处理。 */
    fun filterByMinArea(items: List<WeightItem>, minArea: Double): WeightFilterResult {
        val kept = items.count { it.area >= minArea }
        val dropped = items.size - kept
        return WeightFilterResult(minArea = minArea, kept = kept, dropped = dropped)
    }

    /** 榜首 id 列表：只回标识，供通知栏与角标使用；空榜记空串列表。 */
    fun topIds(ranking: WeightRanking): List<String> {
        return ranking.topK.map { it.id }
    }

    /** 单条笠品是否可入榜：数值有限且面积、工时非负；负工时/负面积视为登记错误。 */
    private fun isValid(item: WeightItem): Boolean {
        return item.area.isFinite() &&
            item.hours.isFinite() &&
            item.area >= 0.0 &&
            item.hours >= 0.0
    }
}
