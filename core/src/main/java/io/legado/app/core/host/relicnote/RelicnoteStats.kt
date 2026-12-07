package io.legado.app.core.host.relicnote

/**
 * 考据统计只读快照（供壳层接线观测打点，不参与条目判定）。
 *
 * @property notes 发起的条目编制次数（含非法入参）。
 * @property emitted 累计留存的有效出处条数。
 * @property misses 缺出处、空出处表或入参非法的次数。
 */
data class RelicnoteSnapshot(
    val notes: Int,
    val emitted: Int,
    val misses: Int,
)

/**
 * 考据累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[notes] = 每一次有效调用；[emitted] = 有效出处条数逐次累加；[misses] = 空结果或非法入参。
 */
class RelicnoteStats(
    val notes: Int = 0,
    val emitted: Int = 0,
    val misses: Int = 0,
) {

    /** 记录一次条目编制调用。 */
    fun bumpNote(): RelicnoteStats = RelicnoteStats(notes + 1, emitted, misses)

    /** 记录一次留存：有效出处 [count] 条计入 emitted。 */
    fun bumpHit(count: Int): RelicnoteStats = RelicnoteStats(notes, emitted + count, misses)

    /** 记录一次缺出处或非法入参。 */
    fun bumpMiss(): RelicnoteStats = RelicnoteStats(notes, emitted, misses + 1)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: RelicnoteStats): RelicnoteStats = RelicnoteStats(
        notes = notes + other.notes,
        emitted = emitted + other.emitted,
        misses = misses + other.misses,
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): RelicnoteSnapshot = RelicnoteSnapshot(notes, emitted, misses)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RelicnoteStats = RelicnoteStats()
    }
}
