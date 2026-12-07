package io.legado.app.core.host.michelweight

/**
 * 压深称量累计统计快照（不可变，纯整数；只计数，不参与判定）。
 */
data class MichelweightStatsSnapshot(
    val readyCount: Int,
    val degradedCount: Int,
    val emptyCount: Int,
    val failedCount: Int,
    val totalCount: Int,
    val lastMs: Long,
) {
    companion object {
        /** 初始空快照；替代 null 兜底。 */
        val Empty = MichelweightStatsSnapshot(
            readyCount = 0,
            degradedCount = 0,
            emptyCount = 0,
            failedCount = 0,
            totalCount = 0,
            lastMs = 0L,
        )
    }
}

/** 按四态分别累计调用次数；nowMs 由调用方传入，不取系统时钟。 */
class MichelweightStats {

    private var ready = 0
    private var degraded = 0
    private var empty = 0
    private var failed = 0
    private var lastMs = 0L

    /** 记录一次状态结论；状态穷尽匹配，不允许漏支。 */
    fun record(state: MichelweightState, nowMs: Long) {
        when (state) {
            is MichelweightState.Ready -> ready += 1
            is MichelweightState.Degraded -> degraded += 1
            is MichelweightState.Empty -> empty += 1
            is MichelweightState.Failed -> failed += 1
        }
        lastMs = nowMs
    }

    /** 导出只读快照；总数由四态计数求和得出。 */
    fun snapshot(): MichelweightStatsSnapshot {
        val total = ready + degraded + empty + failed
        return MichelweightStatsSnapshot(
            readyCount = ready,
            degradedCount = degraded,
            emptyCount = empty,
            failedCount = failed,
            totalCount = total,
            lastMs = lastMs,
        )
    }
}
