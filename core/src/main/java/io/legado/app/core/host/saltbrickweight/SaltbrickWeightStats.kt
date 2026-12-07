package io.legado.app.core.host.saltbrickweight

/**
 * 排序批次统计：两套方案对比、批次总量口径、权重配置自检；
 * 空批次出确定零值对象，除法先判分母。
 */
class SaltbrickWeightStats {

    /**
     * 两套方案对比：各出榜首与平均综合分；
     * 为什么并列两份：调度侧要看出“出盐优先”把哪一池顶上来，不能只看均衡方案。
     */
    fun compareSchemes(items: List<SaltpanYield>): List<SchemeCompareRow> {
        val host = SaltbrickWeightHost()
        val rows = mutableListOf<SchemeCompareRow>()
        for (scheme in WeightScheme.values()) {
            val result = host.rank(items, scheme, items.size)
            val top = result.rows.firstOrNull()
            val avg = if (result.rows.isEmpty()) 0.0 else result.rows.map { it.composite }.average()
            rows.add(
                SchemeCompareRow(
                    scheme = scheme,
                    topId = top?.id ?: "",
                    topComposite = top?.composite ?: 0.0,
                    avgComposite = avg
                )
            )
        }
        return rows
    }

    /** 批次总出盐 kg：非法批次返回 0，不读错误码以外的字段。 */
    fun totalYield(items: List<SaltpanYield>): Double {
        if (items.isEmpty()) return 0.0
        return items.filter { it.yieldKg >= 0.0 }.sumOf { it.yieldKg }
    }

    /** 批次平均周期日：无合法周期记 0。 */
    fun avgCycle(items: List<SaltpanYield>): Double {
        val pool = items.filter { it.cycleDays >= 0.0 }
        return if (pool.isEmpty()) 0.0 else pool.map { it.cycleDays }.average()
    }

    /**
     * 权重配置自检：两套方案权重和都应约等于 1；
     * 为什么要自检：权重被手改坏时综合分会整体偏移，排行失真却不报错，先拦下配置问题。
     */
    fun schemesWeightValid(): Boolean {
        return WeightScheme.values().all { kotlin.math.abs(it.weightSum() - 1.0) < 1e-9 }
    }

    /**
     * 方案榜首 id：指定方案下综合分第一；空批次返回空串，不返回空值。
     */
    fun topId(items: List<SaltpanYield>, scheme: WeightScheme): String {
        val host = SaltbrickWeightHost()
        return host.rank(items, scheme, 1).topK.firstOrNull()?.id ?: ""
    }

    /** 两套方案 TopK 交集：编号集合取交，按均衡方案排行顺序列出；空批次返回空交集。 */
    fun schemeTopOverlap(items: List<SaltpanYield>, k: Int): SchemeOverlap {
        val host = SaltbrickWeightHost()
        val balanced = host.rank(items, WeightScheme.BALANCED, k)
        val first = host.rank(items, WeightScheme.YIELD_FIRST, k)
        val left = host.topIds(balanced, k).toSet()
        val right = host.topIds(first, k).toSet()
        val common = left.intersect(right).toList()
        val ordered = host.topIds(balanced, k).filter { it in common }
        return SchemeOverlap(ordered, ordered.size)
    }

    /** 批次综合分中位数：按均衡方案口径；空批次记 0。 */
    fun medianComposite(items: List<SaltpanYield>): Double {
        val host = SaltbrickWeightHost()
        return host.medianComposite(host.rank(items, WeightScheme.BALANCED, items.size))
    }

    /** 综合分离差：榜首榜尾差距；差距小说明批次池口接近，调度可均摊劳力。 */
    fun scoreSpread(items: List<SaltpanYield>): Double {
        val host = SaltbrickWeightHost()
        return host.scoreSpread(host.rank(items, WeightScheme.BALANCED, items.size))
    }

    /** 分档计数：靠前/中游/偏后各几条；缺档补零，固定三档顺序出表。 */
    fun bandTally(items: List<SaltpanYield>): Map<ScoreBand, Int> {
        val host = SaltbrickWeightHost()
        val result = host.rank(items, WeightScheme.BALANCED, items.size)
        val tally = LinkedHashMap<ScoreBand, Int>()
        for (band in ScoreBand.values()) {
            tally[band] = result.rows.count { host.compositeBand(it.composite) == band }
        }
        return tally
    }

    /** 出盐榜首：只看出盐归一的第一名；与双权重榜首对照可识别周期拖累池。 */
    fun yieldLeader(items: List<SaltpanYield>): String {
        return items.maxByOrNull { it.yieldKg }?.id ?: ""
    }

    /** 周期榜首：周期最短的第一名；周期并列按 id 升序兜底，结果确定。 */
    fun cycleLeader(items: List<SaltpanYield>): String {
        return items.minByOrNull { it.cycleDays }?.id ?: ""
    }

    /** 分段主导计数：批次里由出盐段撑榜的池数与由周期段撑榜的池数。 */
    fun segmentDominantTally(items: List<SaltpanYield>): Map<String, Int> {
        val host = SaltbrickWeightHost()
        val result = host.rank(items, WeightScheme.BALANCED, items.size)
        val tally = LinkedHashMap<String, Int>()
        tally["出盐段"] = 0
        tally["周期段"] = 0
        for (row in result.rows) {
            val key = host.dominantSegment(row, WeightScheme.BALANCED)
            tally[key] = (tally[key] ?: 0) + 1
        }
        return tally
    }

    /** 批次平均出盐 kg：只取非负条目；空批次记 0。 */
    fun avgYield(items: List<SaltpanYield>): Double {
        val pool = items.filter { it.yieldKg >= 0.0 }
        return if (pool.isEmpty()) 0.0 else pool.map { it.yieldKg }.average()
    }

    /** 指定方案榜首综合分；空批次记 0，供两套方案谁更拔尖对照。 */
    fun bestComposite(items: List<SaltpanYield>, scheme: WeightScheme): Double {
        val host = SaltbrickWeightHost()
        return host.rank(items, scheme, 1).topK.firstOrNull()?.composite ?: 0.0
    }

    /** 偏后池数：综合分落 WEAK 档的条数；复盘时优先看这部分池是出盐弱还是周期长。 */
    fun weakPoolCount(items: List<SaltpanYield>): Int {
        val host = SaltbrickWeightHost()
        val result = host.rank(items, WeightScheme.BALANCED, items.size)
        return host.rowsByBand(result, ScoreBand.WEAK).size
    }
}
