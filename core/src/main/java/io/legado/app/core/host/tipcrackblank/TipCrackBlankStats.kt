package io.legado.app.core.host.tipcrackblank

/**
 * 兜底统计：计数四类状态、最近情形与更新时间。
 * 为什么用 data class：字段都是可序列化的量度，自动生成 equals/hashCode 便于快照对照；
 * 禁手写 copy/equals/hashCode，避免和自动实现打架。
 */
data class TipCrackBlankStats(
    val callCount: Int,
    val repairedCount: Int,
    val degradedCount: Int,
    val failedCount: Int,
    val emptyCount: Int,
    val lastKind: String,
    val lastUpdateMs: Long
) {

    /** 汇总快照：对外只暴露一份不可变计数。 */
    fun snapshot(): TipCrackBlankStats = this

    /**
     * 按新状态累加计数；Ready/Degraded 态顺带记录最近情形标签，便于回看兜底分布。
     * 适用条件：每次 resolve 只调一次，计数单调增长；复位另走 Empty 基线。
     */
    fun record(state: TipCrackBlankState, nowMs: Long): TipCrackBlankStats {
        val repaired = if (state is TipCrackBlankState.Ready) repairedCount + 1 else repairedCount
        val degraded = if (state is TipCrackBlankState.Degraded) degradedCount + 1 else degradedCount
        val failed = if (state is TipCrackBlankState.Failed) failedCount + 1 else failedCount
        val empty = if (state is TipCrackBlankState.Empty) emptyCount + 1 else emptyCount
        val kind = when (state) {
            is TipCrackBlankState.Ready -> state.resolution.kind.name
            is TipCrackBlankState.Degraded -> state.resolution.kind.name
            is TipCrackBlankState.Failed -> state.resolution.kind.name
            else -> lastKind
        }
        return copy(
            callCount = callCount + 1,
            repairedCount = repaired,
            degradedCount = degraded,
            failedCount = failed,
            emptyCount = empty,
            lastKind = kind,
            lastUpdateMs = nowMs
        )
    }

    /** 带更新时间的副本：复位后用入参时间戳刷新，不读系统钟。 */
    fun withUpdate(nowMs: Long): TipCrackBlankStats = copy(lastUpdateMs = nowMs)

    companion object {
        /** 空态基线：全零计数，情形占位为空串。 */
        val Empty = TipCrackBlankStats(
            callCount = 0,
            repairedCount = 0,
            degradedCount = 0,
            failedCount = 0,
            emptyCount = 0,
            lastKind = "",
            lastUpdateMs = 0L
        )
    }
}
