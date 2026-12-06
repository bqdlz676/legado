package io.legado.app.core.search.service

/**
 * 检索统计只读快照：查询次数 / 命中总条数 / 零结果次数。
 *
 * @param queries 发起的检索次数
 * @param hits 累计命中条数（多次检索命中之和）
 * @param zeroResult 返回空结果的检索次数
 */
data class SearchAnalytics(
    val queries: Long,
    val hits: Long,
    val zeroResult: Long,
) {
    companion object {
        /** 空基线：三项归零，下游拆字段无需判 null。 */
        val Empty: SearchAnalytics = SearchAnalytics(0, 0, 0)
    }
}

/**
 * 检索统计累加器：bump 逐次上报，snapshot 冻结快照，merge 合并两份计数。
 *
 * 〔monoid 性质〕合并只做分量相加，满足结合律——
 * `merge(a, merge(b, c)) == merge(merge(a, b), c)`，[SearchAnalytics.Empty] 为单位元。
 * 分片统计可任意顺序汇总，不依赖先后。
 *
 * 〔零结果率〕[zeroRate] = zeroResult / queries；没有查询时返回 0f，不除零、不产 NaN。
 */
class SearchAnalyticsRecorder {

    private var queries: Long = 0
    private var hits: Long = 0
    private var zeroResult: Long = 0

    /** 上报一次检索结果；负增量钳到 0。 */
    fun bump(queries: Long = 0, hits: Long = 0, zeroResult: Long = 0) {
        this.queries += queries.coerceAtLeast(0)
        this.hits += hits.coerceAtLeast(0)
        this.zeroResult += zeroResult.coerceAtLeast(0)
    }

    /** 冻结当前计数为只读快照。 */
    fun snapshot(): SearchAnalytics = SearchAnalytics(queries, hits, zeroResult)

    /** 与另一快照分量相加合并；结合律见类 KDoc。 */
    fun merge(other: SearchAnalytics): SearchAnalytics = SearchAnalytics(
        queries + other.queries,
        hits + other.hits,
        zeroResult + other.zeroResult,
    )

    /** 零结果率；无查询返回 0f，绝不除零产 NaN。 */
    fun zeroRate(): Float = if (queries == 0L) 0f else zeroResult.toFloat() / queries.toFloat()
}
