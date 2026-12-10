package io.legado.app.core.host.trysquareblank

/**
 * 兜底批次汇总：按原型计数、统计兜底占比，列出各原型条数。
 * 只读聚合；空批次返回零值视图，比率字段分母为零时落 0。
 */
data class TrysquareblankBatchStats(
    val total: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val distribution: Map<Int, Int>
)

/**
 * 汇总宿主：接收兜底结果列表，输出批次统计。
 * 与 Host 解耦：识别口径调整不影响这里的计数结构。
 */
class TrysquareblankStats {

    /** 逐结果入桶：兜底结果按原型码计数，正常结果单独累计。 */
    fun summarize(results: List<TrysquareblankResult>): TrysquareblankBatchStats {
        var fallback = 0
        var normal = 0
        val distribution = mutableMapOf<Int, Int>()
        for (result in results) {
            distribution[result.archetypeCode] =
                (distribution[result.archetypeCode] ?: 0) + 1
            if (result.isFallback) {
                fallback += 1
            } else {
                normal += 1
            }
        }
        return TrysquareblankBatchStats(
            total = results.size,
            fallbackCount = fallback,
            normalCount = normal,
            distribution = distribution.toMap()
        )
    }

    /** 指定原型的条数；未出现记 0。 */
    fun countOf(stats: TrysquareblankBatchStats, archetype: TrysquareblankArchetype): Int {
        return stats.distribution[archetype.code] ?: 0
    }

    /** 兜底占比：兜底条数占批次总数比例；空批次返回 0，避免除零。 */
    fun fallbackRatio(stats: TrysquareblankBatchStats): Double {
        if (stats.total == 0) {
            return 0.0
        }
        return stats.fallbackCount.toDouble() / stats.total
    }

    /** 批次里是否出现过指定原型；供注记筛选快速判断。 */
    fun hasArchetype(stats: TrysquareblankBatchStats, archetype: TrysquareblankArchetype): Boolean {
        return countOf(stats, archetype) > 0
    }

    /** 正常条目占比：未走兜底的条数占批次总数；空批次返回 0。 */
    fun normalRatio(stats: TrysquareblankBatchStats): Double {
        if (stats.total == 0) return 0.0
        return stats.normalCount.toDouble() / stats.total
    }

    /** 出现最多的兜底原型；全正常或空批次返回 null，由调用方兜底。 */
    fun dominantFallback(stats: TrysquareblankBatchStats): TrysquareblankArchetype? {
        val fallbackEntry = stats.distribution
            .filter { it.key != TrysquareblankArchetype.NORMAL.code }
            .maxByOrNull { it.value } ?: return null
        return TrysquareblankArchetype.byCode(fallbackEntry.key)
    }

    /** 原型分布转可读注记：“空斗身:1；零线轮径:1”，空批次返回空串。 */
    fun digest(stats: TrysquareblankBatchStats): String {
        if (stats.distribution.isEmpty()) return "无条目"
        return stats.distribution.entries.joinToString("；") { (code, count) ->
            val label = TrysquareblankArchetype.byCode(code).label
            "$label:$count"
        }
    }
}
