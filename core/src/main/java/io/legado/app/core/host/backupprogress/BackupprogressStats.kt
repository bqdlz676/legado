package io.legado.app.core.host.backupprogress

/**
 * 恢复进度计数只读快照：事件数、条目总数、最近序号、最近百分比、最近推进时刻。
 * 统计与判定分离：只累计上报，不参与进度口径。
 */
data class BackupprogressStats(
    val events: Long,
    val totalItems: Int,
    val lastIndex: Int,
    val lastPercent: Int,
    val lastTickMs: Long,
) {

    companion object {

        /** 空基线：计数归零、序号 -1、时刻为 0，monoid 单位元。 */
        val Empty: BackupprogressStats = BackupprogressStats(0, 0, -1, 0, 0L)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "totalItems" to totalItems,
        "lastIndex" to lastIndex,
        "lastPercent" to lastPercent,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class BackupprogressStatsRecorder {

    private var events = 0L
    private var totalItems = 0
    private var lastIndex = -1
    private var lastPercent = 0
    private var lastTickMs = 0L

    fun recordEvent() {
        events += 1L
    }

    fun recordInvalid() {
    }

    fun settle(snapshot: ProgressSnapshot, nowMs: Long) {
        totalItems = snapshot.total
        lastIndex = snapshot.index
        lastPercent = snapshot.percent
        lastTickMs = nowMs
    }

    fun snapshot(): BackupprogressStats = BackupprogressStats(
        events,
        totalItems,
        lastIndex,
        lastPercent,
        lastTickMs,
    )
}
