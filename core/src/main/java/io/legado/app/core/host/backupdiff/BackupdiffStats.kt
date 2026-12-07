package io.legado.app.core.host.backupdiff

/**
 * 差异计数只读快照：事件数、条目总数、新增/覆盖/保留数、冲突数、最近比对时刻。
 * 统计与判定分离：只累计上报，不参与比对口径。
 */
data class BackupdiffStats(
    val events: Long,
    val total: Int,
    val addedCount: Int,
    val overwrittenCount: Int,
    val keptCount: Int,
    val conflictCount: Int,
    val lastCompareMs: Long,
) {

    companion object {

        /** 空基线：计数归零、时刻为 0，monoid 单位元。 */
        val Empty: BackupdiffStats = BackupdiffStats(0, 0, 0, 0, 0, 0, 0L)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "total" to total,
        "addedCount" to addedCount,
        "overwrittenCount" to overwrittenCount,
        "keptCount" to keptCount,
        "conflictCount" to conflictCount,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class BackupdiffStatsRecorder {

    private var events = 0L
    private var total = 0
    private var addedCount = 0
    private var overwrittenCount = 0
    private var keptCount = 0
    private var conflictCount = 0
    private var lastCompareMs = 0L

    fun recordEvent() {
        events += 1L
    }

    fun recordInvalid() {
    }

    fun settle(snapshot: DiffSnapshot, nowMs: Long) {
        total = snapshot.total
        addedCount = snapshot.added.size
        overwrittenCount = snapshot.overwritten.size
        keptCount = snapshot.kept.size
        conflictCount = snapshot.conflictIds.size
        lastCompareMs = nowMs
    }

    fun snapshot(): BackupdiffStats = BackupdiffStats(
        events,
        total,
        addedCount,
        overwrittenCount,
        keptCount,
        conflictCount,
        lastCompareMs,
    )
}
