package io.legado.app.core.host.inscribeblank

/**
 * 空态兜底批量统计：各情形计数、占比与最突出的兜底情形，用于复盘脏数据主要出在哪一类录入。
 *
 * 适用条件：一批 guard 结论的汇总；空列表返回零值统计，不抛异常、不产生 null。
 */
data class InscribeBlankStats(
    val total: Int,
    val normalCount: Int,
    val fallbackCount: Int,
    val byKind: Map<InscribeBlankKind, Int>,
    val ratioByKind: Map<InscribeBlankKind, Double>,
    val worstKind: InscribeBlankKind
) {
    companion object {
        /** 空态零值：计数全零，分情形台账为空，最突出情形为 NORMAL。 */
        val EMPTY: InscribeBlankStats = InscribeBlankStats(
            total = 0,
            normalCount = 0,
            fallbackCount = 0,
            byKind = emptyMap(),
            ratioByKind = emptyMap(),
            worstKind = InscribeBlankKind.NORMAL
        )
    }

    /** 兜底占比：总条目为零时取零，避免 0/0。 */
    val fallbackRatio: Double
        get() = if (total == 0) 0.0 else fallbackCount.toDouble() / total
}

/**
 * 聚合器：按情形归并计数，NEGATIVE_WIDTH 等兜底态各自入账。
 *
 * 为什么分情形记账：总兜底数只能看出脏数据多少，分情形才能定位是尺寸录入问题
 * 还是格数录入问题，两类问题的修正入口不同。
 */
class InscribeBlankStatsAggregator {

    fun summarize(results: List<InscribeBlankResult>): InscribeBlankStats {
        if (results.isEmpty()) {
            return InscribeBlankStats.EMPTY
        }

        val normal = results.count { !it.fallbackApplied }
        val byKind = results.groupingBy { it.kind }.eachCount()
        val ratio = if (results.isEmpty()) {
            emptyMap()
        } else {
            byKind.mapValues { (_, count) -> count.toDouble() / results.size }
        }
        val worst = pickWorst(byKind)

        return InscribeBlankStats(
            total = results.size,
            normalCount = normal,
            fallbackCount = results.size - normal,
            byKind = byKind,
            ratioByKind = ratio,
            worstKind = worst
        )
    }

    /** 最突出情形：取计数最大者；并列时按枚举声明顺序取先，保证结果稳定。 */
    private fun pickWorst(byKind: Map<InscribeBlankKind, Int>): InscribeBlankKind {
        val entry = byKind.entries
            .filter { it.key.needsFallback && it.value > 0 }
            .maxWithOrNull(compareBy({ it.value }, { it.key.ordinal }))
        return entry?.key ?: InscribeBlankKind.NORMAL
    }
}
