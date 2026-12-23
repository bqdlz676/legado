package io.legado.app.core.lexicon.gloss2

/**
 * 待排序义项条目：义项文本、使用频次、首见序号（同频破合用，序号小者在前）。
 *
 * @property sense 义项文本
 * @property freq 使用频次；0 表示未被使用，整体沉末位
 * @property firstSeen 首见序号，稳定排序的次序依据
 */
data class RankEntry(val sense: String, val freq: Int, val firstSeen: Int)

/**
 * 义项排序器：频次降序；同频按首见序；频次为 0 一律沉末位。
 *
 * 口径：
 * - 非零频条目先排，freq 大者在前；freq 相等按 firstSeen 小者在前（稳定）。
 * - 零频条目整体沉到末尾，内部仍按 firstSeen 升序，不与非零频混排。
 * - 空输入返空列表，不抛。
 */
object Rank2 {

    /** 返回按口径排好的义项条目；原列表不被改动。 */
    fun rank(entries: List<RankEntry>): List<RankEntry> {
        val active = entries.filter { it.freq > 0 }
        val idle = entries.filter { it.freq == 0 }
        val cmp = compareByDescending<RankEntry> { it.freq }.thenBy { it.firstSeen }
        return active.sortedWith(cmp) + idle.sortedBy { it.firstSeen }
    }
}
