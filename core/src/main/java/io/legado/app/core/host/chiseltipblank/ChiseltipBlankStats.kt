package io.legado.app.core.host.chiseltipblank

/**
 * 六种兜底统计快照：累计解析条数、兜底类别命中表与最近类别码。
 *
 * Stats 为纯 data class，不手写 copy/equals/hashCode；
 * Empty 为全零初始态，命中表为空映射。
 */
data class ChiseltipBlankStats(
    val resolveCalls: Int,
    val degradedCount: Int,
    val currentKindCode: Int,
    val degradedHits: Map<String, Int>
) {

    /** 快照即自身。 */
    fun snapshot(): ChiseltipBlankStats = this

    companion object {
        /** 初始空态：未做任何解析。 */
        val Empty = ChiseltipBlankStats(0, 0, -1, emptyMap())
    }
}

/** 由 Host 当前状态拼装统计快照；类别名转字符串键便于落表。 */
fun ChiseltipBlankHost.toStats(): ChiseltipBlankStats {
    val hits = degradedHitMap()
    val degradedTotal = hits.values.sum()
    val kind = currentKind()
    return ChiseltipBlankStats(
        resolveCalls = resolveCallCount(),
        degradedCount = degradedTotal,
        currentKindCode = kind?.code ?: -1,
        degradedHits = hits.mapKeys { it.key.label }
    )
}
