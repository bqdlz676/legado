package io.legado.app.core.host.searchrecall

/** 召回计数只读快照：纳入命中数、上榜书数、剔除非法数、涉及来源数。 */
data class SearchrecallStats(
    val hits: Long,
    val ranked: Int,
    val invalid: Int,
    val sources: Int,
) {

    companion object {

        /** 空基线：计数归零，monoid 单位元。 */
        val Empty: SearchrecallStats = SearchrecallStats(0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "hits" to hits.toInt(),
        "ranked" to ranked,
        "invalid" to invalid,
        "sources" to sources,
    )
}

class SearchrecallStatsRecorder {

    private var hits = 0L
    private var ranked = 0
    private var invalid = 0
    private var sources = 0

    fun recordEvent() {
    }

    fun recordHits(count: Int) {
        hits += count.toLong()
        ranked = count
    }

    fun recordInvalid(count: Int) {
        invalid += count
    }

    fun recordSources(count: Int) {
        sources = count
    }

    fun snapshot(): SearchrecallStats = SearchrecallStats(
        hits,
        ranked,
        invalid,
        sources,
    )
}
