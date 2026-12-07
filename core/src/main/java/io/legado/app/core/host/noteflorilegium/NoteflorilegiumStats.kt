package io.legado.app.core.host.noteflorilegium

/**
 * 选集生成计数只读快照：生成批次、参选条目、截断条目、非法条目。
 * 统计与判定分离：只累计上报，不参与选辑排序。
 */
data class NoteflorilegiumStats(
    val compiled: Long,
    val entries: Long,
    val dropped: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：四项归零，monoid 单位元。 */
        val Empty: NoteflorilegiumStats = NoteflorilegiumStats(0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "compiled" to compiled.toInt(),
        "entries" to entries.toInt(),
        "dropped" to dropped.toInt(),
        "invalid" to invalid.toInt(),
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class NoteflorilegiumStatsRecorder {

    private var compiled = 0L
    private var entries = 0L
    private var dropped = 0L
    private var invalid = 0L

    fun recordEvent() {
    }

    fun recordCompiled() {
        compiled++
    }

    fun recordEntries(count: Int) {
        entries += count.toLong()
    }

    fun recordDropped(count: Int) {
        dropped += count.toLong()
    }

    fun recordInvalid() {
        invalid++
    }

    fun snapshot(): NoteflorilegiumStats = NoteflorilegiumStats(
        compiled,
        entries,
        dropped,
        invalid,
    )
}
