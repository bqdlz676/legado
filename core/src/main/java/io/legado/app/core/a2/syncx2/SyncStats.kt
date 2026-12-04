package io.legado.app.core.a2.syncx2

/**
 * 同步合并计数只读快照：条目数、staleVersion/tie/deleteWins 计数、分歧条目数。
 *
 * 不可变一帧：计数在裁决点就地递增，直接暴露可变字段会让上层读到半更新状态；
 * 冲突率基于同一帧条目数对账。
 */
data class SyncStats(
    val items: Long,
    val staleVersion: Long,
    val tie: Long,
    val deleteWins: Long,
    val conflicts: Long,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: SyncStats = SyncStats(0, 0, 0, 0, 0)
    }

    /** 冲突率：发生实质分歧、需要裁决的条目占全部合并条目的比重；空集返 0.0 不除零。 */
    val conflictRatio: Double
        get() = if (items == 0L) 0.0 else conflicts.toDouble() / items
}

/**
 * 合并结果累加器：每次裁决在决策点记一笔，[snapshot] 冻结一帧对账。
 * 分歧判定回条目自身的 differsFrom，统计层不另立一套字段比较口径。
 */
class SyncStatsRecorder {

    private var items = 0L
    private var staleVersion = 0L
    private var tie = 0L
    private var deleteWins = 0L
    private var conflicts = 0L

    /** 记一次合并：先记条目总数，再按结论分档入账；实质分歧计入冲突账。 */
    fun record(local: SyncItem, remote: SyncItem, result: MergeResult) {
        items++
        when (result.outcome) {
            MergeOutcome.STALE_VERSION -> staleVersion++
            MergeOutcome.TIE -> tie++
            MergeOutcome.DELETE_WINS -> deleteWins++
            else -> Unit
        }
        if (local.differsFrom(remote)) conflicts++
    }

    /** 取当前计数只读快照；冲突率在快照侧派生，不挂账避免双写漂移。 */
    fun snapshot(): SyncStats = SyncStats(
        items = items,
        staleVersion = staleVersion,
        tie = tie,
        deleteWins = deleteWins,
        conflicts = conflicts,
    )
}
