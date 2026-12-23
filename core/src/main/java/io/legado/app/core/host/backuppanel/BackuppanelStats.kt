package io.legado.app.core.host.backuppanel

/**
 * 面板装配计数只读快照：事件数、条目总数、可跳过数、体积合计、非法剔除数、最近装配时刻。
 * 统计与判定分离：只累计上报，不参与装配口径。
 */
data class BackuppanelStats(
    val events: Long,
    val totalEntries: Int,
    val skippableEntries: Int,
    val estimatedBytes: Int,
    val invalidEntries: Int,
    val lastAssembleMs: Long,
) {

    companion object {

        /** 空基线：计数归零、派生量为零、时刻为 0，monoid 单位元。 */
        val Empty: BackuppanelStats = BackuppanelStats(0, 0, 0, 0, 0, 0L)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "totalEntries" to totalEntries,
        "skippableEntries" to skippableEntries,
        "estimatedBytes" to estimatedBytes,
        "invalidEntries" to invalidEntries,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class BackuppanelStatsRecorder {

    private var events = 0L
    private var totalEntries = 0
    private var skippableEntries = 0
    private var estimatedBytes = 0
    private var invalidEntries = 0
    private var lastAssembleMs = 0L

    fun recordEvent() {
        events += 1L
    }

    fun recordInvalid() {
        invalidEntries += 1
    }

    fun settleSnapshot(snapshot: PanelSnapshot, nowMs: Long) {
        totalEntries = snapshot.totalEntries
        skippableEntries = snapshot.skippableEntries
        estimatedBytes = snapshot.estimatedBytes
        invalidEntries = snapshot.invalidEntries
        lastAssembleMs = nowMs
    }

    fun snapshot(): BackuppanelStats = BackuppanelStats(
        events,
        totalEntries,
        skippableEntries,
        estimatedBytes,
        invalidEntries,
        lastAssembleMs,
    )
}
