package io.legado.app.core.host.searchfacet

/** 分面计数只读快照：纳入条目数、三档桶数、剔除非法数。 */
data class SearchfacetStats(
    val items: Long,
    val sources: Int,
    val categories: Int,
    val years: Int,
    val invalid: Int,
) {

    companion object {

        /** 空基线：计数归零，monoid 单位元。 */
        val Empty: SearchfacetStats = SearchfacetStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "items" to items.toInt(),
        "sources" to sources,
        "categories" to categories,
        "years" to years,
        "invalid" to invalid,
    )
}

class SearchfacetStatsRecorder {

    private var items = 0L
    private var sources = 0
    private var categories = 0
    private var years = 0
    private var invalid = 0

    fun recordEvent() {
    }

    fun recordItems(count: Int) {
        items += count.toLong()
    }

    fun recordInvalid(count: Int) {
        invalid += count
    }

    fun recordBuckets(sourceCount: Int, categoryCount: Int, yearCount: Int) {
        sources = sourceCount
        categories = categoryCount
        years = yearCount
    }

    fun snapshot(): SearchfacetStats = SearchfacetStats(
        items,
        sources,
        categories,
        years,
        invalid,
    )
}
