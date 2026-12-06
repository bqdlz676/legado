package io.legado.app.core.settings.sync

/**
 * 同步计数 monoid：pulled 拉取条数 / pushed 推送条数 / conflicts 冲突条数。
 *
 * 〔结合律〕[merge] 满足结合律：merge(a, merge(b, c)) == merge(merge(a, b), c)；
 * 同时满足交换律与单位元律：merge(EMPTY, x) == x。三类计数独立累加，合并就是逐项相加，
 * 因此分批统计后再汇总与一次性汇总结果一致，可以并行分片拉取后归并。
 *
 * 数据类本身不可变；[bumpPulled] / [bumpPushed] / [bumpConflicts] 返回新实例，不改原对象。
 */
data class SyncStats(
    val pulled: Int = 0,
    val pushed: Int = 0,
    val conflicts: Int = 0,
) {

    /** 计数 +1 拉取，返回新快照。 */
    fun bumpPulled(): SyncStats = copy(pulled = pulled + 1)

    /** 计数 +1 推送，返回新快照。 */
    fun bumpPushed(): SyncStats = copy(pushed = pushed + 1)

    /** 计数 +1 冲突，返回新快照。 */
    fun bumpConflicts(): SyncStats = copy(conflicts = conflicts + 1)

    /** 当前快照的不可变副本（data class 已不可变，留此方法供上层统一快照语义）。 */
    fun snapshot(): SyncStats = this

    /** 逐项相加合并；结合律 / 交换律 / 单位元见类 KDoc。 */
    fun merge(other: SyncStats): SyncStats = SyncStats(
        pulled = pulled + other.pulled,
        pushed = pushed + other.pushed,
        conflicts = conflicts + other.conflicts,
    )

    companion object {
        /** 空统计，作为 merge 的单位元。 */
        val EMPTY: SyncStats = SyncStats()
    }
}
