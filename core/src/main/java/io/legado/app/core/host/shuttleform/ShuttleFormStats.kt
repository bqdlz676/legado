package io.legado.app.core.host.shuttleform

/**
 * 形制统计：计数四类状态与最近错误码。
 * 为什么用 data class：字段都是可序列化的量度，自动生成 equals/hashCode 便于快照对照；
 * 禁手写 copy/equals/hashCode，避免和自动实现打架。
 */
data class ShuttleFormStats(
    val callCount: Int,
    val readyCount: Int,
    val degradedCount: Int,
    val failedCount: Int,
    val emptyCount: Int,
    val lastErrorCode: String,
    val peakVolumeMm3: Double,
    val lastUpdateMs: Long
) {

    /** 汇总快照：对外只暴露一份不可变计数，外部改不动内部累加值。 */
    fun snapshot(): ShuttleFormStats = this

    /**
     * 按新状态累加计数：Ready/Degraded/Failed/Empty 各归各桶。
     * 适用条件：每次 analyze 只调一次，计数随调用单调增长；复位另走 Empty 基线。
     */
    fun record(state: ShuttleFormState, nowMs: Long): ShuttleFormStats {
        val ready = if (state is ShuttleFormState.Ready) readyCount + 1 else readyCount
        val degraded = if (state is ShuttleFormState.Degraded) degradedCount + 1 else degradedCount
        val failed = if (state is ShuttleFormState.Failed) failedCount + 1 else failedCount
        val empty = if (state is ShuttleFormState.Empty) emptyCount + 1 else emptyCount
        val code = when (state) {
            is ShuttleFormState.Failed -> state.code.name
            else -> lastErrorCode
        }
        // 峰值膛容积只随 Ready 结果抬升，失败与修复态不污染峰值口径。
        val peak = when (state) {
            is ShuttleFormState.Ready -> maxOf(peakVolumeMm3, state.result.cavityVolumeMm3)
            else -> peakVolumeMm3
        }
        return copy(
            callCount = callCount + 1,
            readyCount = ready,
            degradedCount = degraded,
            failedCount = failed,
            emptyCount = empty,
            lastErrorCode = code,
            peakVolumeMm3 = peak,
            lastUpdateMs = nowMs
        )
    }

    /** 带更新时间的副本：复位后用它把时间戳刷成当前入参，不读系统钟。 */
    fun withUpdate(nowMs: Long): ShuttleFormStats = copy(lastUpdateMs = nowMs)

    companion object {
        /** 空态基线：全零计数，错误码占位 OK；宿主初值与复位值都取它。 */
        val Empty = ShuttleFormStats(
            callCount = 0,
            readyCount = 0,
            degradedCount = 0,
            failedCount = 0,
            emptyCount = 0,
            lastErrorCode = "OK",
            peakVolumeMm3 = 0.0,
            lastUpdateMs = 0L
        )
    }
}
