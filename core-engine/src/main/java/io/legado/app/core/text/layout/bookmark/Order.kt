package io.legado.app.core.text.layout.bookmark

/**
 * 排序回执。
 *
 * @property list 排序后的书签表。
 * @property moved 位置发生变化的书签条数（原下标与新下标不一致者）。
 */
data class OrderResult(
    val list: List<Mark>,
    val moved: Int,
)

/**
 * 书签排序：章序号升序 → 同章偏移升序 → 同位置创建序号升序。
 *
 * 为什么第三键用 createdSeq：前两键相同即同章同位置，理论上已被 upsert 合并；
 * 兜底保留创建序号作稳定末位键，排序不致因抖动跳动。Kotlin 排序本身稳定，
 * 三键全等时保持原相对顺序。
 */
object Order {

    /**
     * @param list 既有书签表；原样读取，返回新表。
     * @param stats 可选记账；moved 条数入账并采样当前表。
     */
    fun order(list: List<Mark>, stats: BookmarkStats? = null): OrderResult {
        val indexed = list.withIndex().toList()
        val sorted = indexed.sortedWith(
            compareBy(
                { it.value.chapterIndex },
                { it.value.charOffset },
                { it.value.createdSeq },
            ),
        )
        val moved = sorted.withIndex().count { (position, entry) -> entry.index != position }
        val out = sorted.map { it.value }

        stats?.recordMoved(moved)
        stats?.sample(out)
        return OrderResult(list = out, moved = moved)
    }
}
