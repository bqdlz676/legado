package io.legado.app.core.search.orchestra.rank

/**
 * 归一加成后的稳定排序（纯函数）。
 *
 * 〔排序口径〕主键 [RankedHit.finalScore] 降序；同分先按观测时刻 [HitItem.seenAtMs]
 * 倒序（新命中靠前）；再按 bookId 字典序升序；仍相同按章节、偏移升序兜底。比较键全部显式
 * 列出，不依赖集合遍历顺序，同输入两次调用次序逐字段一致。
 *
 * 〔边界〕空输入返回空表；不改写入参；不读时钟 / IO / 随机。
 */
object RankOrder {

    /** 排序比较器：分数降序 → 时间倒序 → 书 id 升序 → 章节 → 偏移。 */
    private val COMPARATOR = compareByDescending<RankedHit> { it.finalScore }
        .thenByDescending { it.item.seenAtMs }
        .thenBy { it.item.bookId }
        .thenBy { it.item.chapterIndex }
        .thenBy { it.item.offset }

    /** 返回排序后的新列表；原列表保持不变。 */
    fun order(items: List<RankedHit>): List<RankedHit> = items.sortedWith(COMPARATOR)
}
