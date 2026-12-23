package io.legado.app.core.host.michelblank

/**
 * 空态兜底累计统计快照（不可变，纯整数；只计数，不参与判定）。
 * 三种空态键分别计数，便于上层按文案键分流提示。
 */
data class MichelblankStatsSnapshot(
    val readyCount: Int,
    val degradedCount: Int,
    val emptyCount: Int,
    val failedCount: Int,
    val petalZeroCount: Int,
    val diameterInvalidCount: Int,
    val flowerZeroCount: Int,
    val totalCount: Int,
    val lastMs: Long,
) {
    companion object {
        /** 初始空快照；替代 null 兜底。 */
        val Empty = MichelblankStatsSnapshot(
            readyCount = 0,
            degradedCount = 0,
            emptyCount = 0,
            failedCount = 0,
            petalZeroCount = 0,
            diameterInvalidCount = 0,
            flowerZeroCount = 0,
            totalCount = 0,
            lastMs = 0L,
        )
    }
}

/** 按四态与三种空态键分别累计；nowMs 由调用方传入，不取系统时钟。 */
class MichelblankStats {

    private var ready = 0
    private var degraded = 0
    private var empty = 0
    private var failed = 0
    private var petalZero = 0
    private var diameterInvalid = 0
    private var flowerZero = 0
    private var lastMs = 0L

    /** 记录一次状态结论；状态穷尽匹配，不允许漏支。 */
    fun record(state: MichelblankState, nowMs: Long) {
        when (state) {
            is MichelblankState.Ready -> ready += 1
            is MichelblankState.Degraded -> degraded += 1
            is MichelblankState.Failed -> failed += 1
            is MichelblankState.Empty -> {
                empty += 1
                when (state.reasonKey) {
                    "michelblank-petal-zero" -> petalZero += 1
                    "michelblank-diameter-invalid" -> diameterInvalid += 1
                    "michelblank-flower-zero" -> flowerZero += 1
                    else -> empty += 0
                }
            }
        }
        lastMs = nowMs
    }

    /** 导出只读快照；总数由四态计数求和得出。 */
    fun snapshot(): MichelblankStatsSnapshot {
        val total = ready + degraded + empty + failed
        return MichelblankStatsSnapshot(
            readyCount = ready,
            degradedCount = degraded,
            emptyCount = empty,
            failedCount = failed,
            petalZeroCount = petalZero,
            diameterInvalidCount = diameterInvalid,
            flowerZeroCount = flowerZero,
            totalCount = total,
            lastMs = lastMs,
        )
    }
}
