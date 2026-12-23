package io.legado.app.core.host.statblank

/**
 * 空态计数只读快照：事件数、无记录 / 不足一天 / 损坏计数、降级次数。
 * 统计与判定分离：只累计上报，不参与空态口径。
 */
data class StatblankStats(
    val events: Long,
    val noRecord: Int,
    val lessThanDay: Int,
    val corrupted: Int,
    val degraded: Int,
) {

    companion object {

        /** 空基线：计数归零，monoid 单位元。 */
        val Empty: StatblankStats = StatblankStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "noRecord" to noRecord,
        "lessThanDay" to lessThanDay,
        "corrupted" to corrupted,
        "degraded" to degraded,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class StatblankStatsRecorder {

    private var events = 0L
    private var noRecord = 0
    private var lessThanDay = 0
    private var corrupted = 0
    private var degraded = 0

    fun recordEvent() {
        events += 1L
    }

    fun recordInvalid() {
    }

    fun settle(kind: BlankKind, mixed: Boolean) {
        when (kind) {
            BlankKind.NoRecord -> noRecord += 1
            BlankKind.LessThanOneDay -> lessThanDay += 1
            BlankKind.Corrupted -> corrupted += 1
        }
        if (mixed) {
            degraded += 1
        }
    }

    fun snapshot(): StatblankStats = StatblankStats(
        events,
        noRecord,
        lessThanDay,
        corrupted,
        degraded,
    )
}
