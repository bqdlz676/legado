package io.legado.app.core.host.searchquotient

/** 指标计数只读快照：已算指标数、缺位次次数、非法计数次数。 */
data class SearchquotientStats(
    val computed: Long,
    val missingRank: Int,
    val invalid: Int,
) {

    companion object {

        /** 空基线：计数归零，monoid 单位元。 */
        val Empty: SearchquotientStats = SearchquotientStats(0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "computed" to computed.toInt(),
        "missingRank" to missingRank,
        "invalid" to invalid,
    )
}

class SearchquotientStatsRecorder {

    private var computed = 0L
    private var missingRank = 0
    private var invalid = 0

    fun recordEvent() {
    }

    fun recordComputed() {
        computed += 1L
    }

    fun recordMissingRank() {
        missingRank += 1
    }

    fun recordInvalid() {
        invalid += 1
    }

    fun snapshot(): SearchquotientStats = SearchquotientStats(
        computed,
        missingRank,
        invalid,
    )
}
