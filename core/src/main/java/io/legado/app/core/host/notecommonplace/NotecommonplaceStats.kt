package io.legado.app.core.host.notecommonplace

/**
 * 去重合并计数只读快照：收录总数、并入重复、非法条数、当前簇数。
 * 统计与判定分离：只累计上报，不参与合并裁决。
 */
data class NotecommonplaceStats(
    val events: Long,
    val ingested: Long,
    val merged: Long,
    val invalid: Long,
    val survivors: Long,
) {

    companion object {

        /** 空基线：四项归零，monoid 单位元。 */
        val Empty: NotecommonplaceStats = NotecommonplaceStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "ingested" to ingested.toInt(),
        "merged" to merged.toInt(),
        "invalid" to invalid.toInt(),
        "survivors" to survivors.toInt(),
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class NotecommonplaceStatsRecorder {

    private var events = 0L
    private var ingested = 0L
    private var merged = 0L
    private var invalid = 0L
    private var survivors = 0L

    fun recordEvent() {
        events += 1L
    }

    fun recordIngested() {
        ingested++
    }

    fun recordMerged() {
        merged++
    }

    fun recordInvalid() {
        invalid++
    }

    fun settleSurvivors(count: Int) {
        survivors = count.toLong()
    }

    fun snapshot(): NotecommonplaceStats = NotecommonplaceStats(
        events,
        ingested,
        merged,
        invalid,
        survivors,
    )
}
