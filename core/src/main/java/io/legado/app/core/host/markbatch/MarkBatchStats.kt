package io.legado.app.core.host.markbatch

/**
 * 批量操作统计只读快照（不可变，外部只读；为什么：快照与累计计数分离，
 * 换副本不改原值，避免壳层观测读到中途态）。
 *
 * @property loaded 历次装载去重后保留的条目总数。
 * @property selected 历次勾选动作累计选中的条目条数。
 * @property deleted 历次批量删除移除的条目条数。
 * @property retagged 历次批量改标受影响的条目条数。
 */
data class BatchStatsSnapshot(
    val loaded: Int,
    val selected: Int,
    val deleted: Int,
    val retagged: Int,
)

/**
 * 书签批量统计计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，
 * Host 迁移不读统计；适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与判定）。
 *
 * 口径：loaded = 装载去重后保留条数；selected = 勾选（单条翻转选中 / 全选）累计
 * 条数；deleted = 批量删除移除条数；retagged = 批量改标受影响条数。
 *
 * 合并规则（[merge]）：逐字段整数相加，零元为 [Empty]；满足结合律
 * `(a.merge(b)).merge(c) == a.merge(b.merge(c))`，且与顺序无关，可并发归并后再汇总。
 */
data class MarkBatchStats(
    val loaded: Int = 0,
    val selected: Int = 0,
    val deleted: Int = 0,
    val retagged: Int = 0,
) {

    /** 装载计数步进；[n] 为本轮保留条数，默认 1。 */
    fun bumpLoaded(n: Int = 1): MarkBatchStats = copy(loaded = loaded + n)

    /** 勾选计数步进；[n] 为本轮被勾中的条数。 */
    fun bumpSelected(n: Int = 1): MarkBatchStats = copy(selected = selected + n)

    /** 删除计数步进；[n] 为本轮被移除的条数。 */
    fun bumpDeleted(n: Int = 1): MarkBatchStats = copy(deleted = deleted + n)

    /** 改标计数步进；[n] 为本轮受影响的条数。 */
    fun bumpRetagged(n: Int = 1): MarkBatchStats = copy(retagged = retagged + n)

    /** 合并另一组统计：逐字段相加；满足结合律，[Empty] 为零元。 */
    fun merge(other: MarkBatchStats): MarkBatchStats = MarkBatchStats(
        loaded = loaded + other.loaded,
        selected = selected + other.selected,
        deleted = deleted + other.deleted,
        retagged = retagged + other.retagged,
    )

    /** 只读快照：字段固定，供后续接线观测打点。 */
    fun snapshot(): BatchStatsSnapshot = BatchStatsSnapshot(
        loaded = loaded,
        selected = selected,
        deleted = deleted,
        retagged = retagged,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MarkBatchStats = MarkBatchStats()
    }
}
