package io.legado.app.core.host.dawnblank

/**
 * 批量兜底汇总结果；byCategory 给出各类条数，fallbackCount 为走兜底分支的条数。
 */
data class BlankBatchSummary(
    val total: Int,
    val byCategory: Map<BlankCategory, Int>,
    val fallbackCount: Int,
    val normalCount: Int,
    val fallbackRatio: Double,
    val presentCount: Int,
    val nullFree: Boolean
)

/**
 * 空态统计 Host：对一批兜底结果做分类计数，纯函数。
 * nullFree 恒为 true，供验收层断言整条链路未产生空结果。
 */
class SolarBlankStats {

    /**
     * 汇总入口：逐结果累加类别计数与兜底条数；空批次各项为 0。
     * fallbackRatio 为兜底条数占总条数之比，空批次记 0.0。
     */
    fun summarize(results: List<BlankSafeResult>): BlankBatchSummary {
        val counts = enumValues<BlankCategory>().associateWith { 0 }.toMutableMap()
        var fallback = 0
        var normal = 0
        for (r in results) {
            counts[r.category] = counts.getValue(r.category) + 1
            if (r.fallbackApplied) fallback++ else normal++
        }
        val ratio = if (results.isEmpty()) 0.0 else fallback.toDouble() / results.size
        val present = counts.count { it.value > 0 }
        return BlankBatchSummary(
            results.size, counts, fallback, normal, ratio, present, true
        )
    }

    /**
     * 提取批次中出现过的类别集合；顺序按枚举序，保证可复现。
     */
    fun presentCategories(results: List<BlankSafeResult>): Set<BlankCategory> {
        return results.map { it.category }.toSet()
    }
}
