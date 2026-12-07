package io.legado.app.core.host.tumbledrumblank

/**
 * 六种兜底汇总 Stats。
 * 为什么单独成件：兜底判定在 Host，批次有效/兜底计数与按情形分组在此聚合，
 * Host 保持无状态；汇总只吃 Result 列表，空列表返回零值确定对象。
 * 适用条件：兜底占比分母先判总数，杜绝除零；分组按 kind code 计数。
 */

/** 兜底汇总结果：总数、有效数、兜底数、各情形计数、兜底占比。 */
data class TumbledrumblankSummary(
    val total: Int,
    val validCount: Int,
    val fallbackCount: Int,
    val byKind: Map<Int, Int>,
    val fallbackRatio: Double
)

/** 汇总执行器：一次遍历完成有效/兜底分类与情形分组。 */
class TumbledrumblankStats {

    /**
     * 汇总一批兜底结果。
     * 空态兜底：无件时各项记零；兜底占比在总数为零时记零，分母先判空。
     */
    fun summarize(results: List<TumbledrumblankResult>): TumbledrumblankSummary {
        if (results.isEmpty()) {
            return TumbledrumblankSummary(
                total = 0,
                validCount = 0,
                fallbackCount = 0,
                byKind = emptyMap(),
                fallbackRatio = 0.0
            )
        }

        val validCount = results.count { it.valid }
        val fallbackCount = results.size - validCount
        // 按兜底情形 code 分组计数；正常件归入 VALID 码
        val byKind: Map<Int, Int> = results
            .groupingBy { it.kind }
            .eachCount()
        val fallbackRatio = if (results.isEmpty()) 0.0 else fallbackCount.toDouble() / results.size

        return TumbledrumblankSummary(
            total = results.size,
            validCount = validCount,
            fallbackCount = fallbackCount,
            byKind = byKind,
            fallbackRatio = fallbackRatio
        )
    }

    /** 某一兜底情形的件数；情形未出现返回零。 */
    fun countOf(summary: TumbledrumblankSummary, kindCode: Int): Int =
        summary.byKind[kindCode] ?: 0

    /** 有效件占比：正常件数除以总数；空批记零，分母先判空。 */
    fun validRatio(summary: TumbledrumblankSummary): Double {
        if (summary.total == 0) return 0.0
        return summary.validCount.toDouble() / summary.total
    }

    /** 出现过的兜底情形标签：按枚举顺序排列，正常件不计入。 */
    fun fallbackKindLabels(results: List<TumbledrumblankResult>): List<String> =
        results.filter { !it.valid }.map { it.kindLabel }.distinct()

    /** 兜底件的平均长度：仅统计兜底料，供观察夹紧后尺寸分布；无兜底记零。 */
    fun averageFallbackLength(results: List<TumbledrumblankResult>): Double {
        val fallback = results.filter { !it.valid }
        if (fallback.isEmpty()) return 0.0
        return fallback.sumOf { it.lengthMm } / fallback.size
    }

    /** 兜底件的平均硬度：夹紧后硬度的均值；无兜底记零。 */
    fun averageFallbackHardness(results: List<TumbledrumblankResult>): Double {
        val fallback = results.filter { !it.valid }
        if (fallback.isEmpty()) return 0.0
        return fallback.sumOf { it.hardnessMohs } / fallback.size
    }

    /** 各情形件数明细：返回码到件数的不可变映射，供报表逐项列出。 */
    fun breakdown(summary: TumbledrumblankSummary): Map<Int, Int> =
        summary.byKind.toMap()
}
