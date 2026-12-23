package io.legado.app.core.host.dicnote

/**
 * 笔记归档统计只读快照（供壳层接线观测打点，不参与归并判定）。
 *
 * @property archives 累计归档调用次数（含非法入参）。
 * @property entries 当前在册条目数。
 * @property merges 重复查词被合并的次数。
 */
data class DicnoteSnapshot(
    val archives: Int,
    val entries: Int,
    val merges: Int,
)

/**
 * 归档累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[archives] = 每一次归档调用；[entries] = 当前在册条目；[merges] = 同键合并逐条累加。
 */
class DicnoteStats(
    val archives: Int = 0,
    val entries: Int = 0,
    val merges: Int = 0,
) {

    /** 记录一次归档调用。 */
    fun bumpArchive(): DicnoteStats = DicnoteStats(archives + 1, entries, merges)

    /** 记录在册条目数变更为 [count]。 */
    fun bumpEntries(count: Int): DicnoteStats = DicnoteStats(archives, count, merges)

    /** 记录一次同键合并。 */
    fun bumpMerge(): DicnoteStats = DicnoteStats(archives, entries, merges + 1)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: DicnoteStats): DicnoteStats = DicnoteStats(
        archives = archives + other.archives,
        entries = entries + other.entries,
        merges = merges + other.merges,
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): DicnoteSnapshot = DicnoteSnapshot(archives, entries, merges)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DicnoteStats = DicnoteStats()
    }
}
