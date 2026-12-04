package io.legado.app.core.a2.strokes2

/**
 * 笔画查询与排序画像只读快照。
 *
 * @param queryCount 笔画查询上报次数（按字计）
 * @param unmappedCount 表外字回落次数（返 -1 的查询）
 * @param noRadicalCount 排序时部首缺失条目数
 * @param invalidCount 表内笔画脏值（≤0）被判作废的次数
 * @param distribution 笔画数 → 命中字数；仅统计有效映射，表外与作废不入分布
 */
data class StrokeStats(
    val queryCount: Long,
    val unmappedCount: Long,
    val noRadicalCount: Long,
    val invalidCount: Long,
    val distribution: Map<Int, Long>,
) {
    companion object {
        /** 空基线：计数归零、分布为空，避免下游对 null 快照拆字段。 */
        val Empty: StrokeStats = StrokeStats(0, 0, 0, 0, emptyMap())
    }
}

/**
 * 可变累加器：查询支路与排序支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分布单独成表：上层做字频/笔画直方图时只需要「画数 → 字数」，把它和计数
 * 字段混在一起会强迫每次读快照都遍历全表；冻结时刻复制一份只读映射即可。
 */
class StrokeStatsRecorder {

    private var queryCount = 0L
    private var unmappedCount = 0L
    private var noRadicalCount = 0L
    private var invalidCount = 0L
    private val distribution = mutableMapOf<Int, Long>()

    /** 上报一次单字笔画查询：按回执分流到 unmapped / invalid / 分布。 */
    fun recordQuery(outcome: StrokeOutcome) {
        queryCount++
        when {
            outcome.unmapped -> unmappedCount++
            outcome.invalid -> invalidCount++
            else -> distribution[outcome.strokes] =
                (distribution[outcome.strokes] ?: 0L) + 1L
        }
    }

    /** 上报一轮排序：累加部首缺失条目数。 */
    fun recordSort(result: StrokeSortResult) {
        noRadicalCount += result.noRadicalCount
    }

    /** 取当前计数只读快照；分布冻结为普通 Map。 */
    fun snapshot(): StrokeStats = StrokeStats(
        queryCount = queryCount,
        unmappedCount = unmappedCount,
        noRadicalCount = noRadicalCount,
        invalidCount = invalidCount,
        distribution = distribution.toMap(),
    )
}
