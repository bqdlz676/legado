package io.legado.app.core.a11yspeak.focusorder

import io.legado.app.core.text.order.LabelOrder

/**
 * 跨栏阅读序排序纯计算件：先按显式阅读序，未给阅读序的项退回栏 → 行几何序。
 *
 * 为什么独立成件：双栏 / 多栏版面的「先左栏自上而下、再右栏自上而下」是稳定排序口径，
 * 可单独单测；不读坐标像素、不引平台焦点 API。
 */
object CrossColumnOrder {

    /**
     * 排序后的一个焦点位（不可变）。
     *
     * @param seq 链内序号：返回序列内 0 起递增。
     * @param item 原焦点项。
     * @param column 栏序号冗余留存，供对账回查。
     * @param row 行序号冗余留存，供对账回查。
     */
    data class OrderedFocus(
        val seq: Int,
        val item: FocusItem,
        val column: Int,
        val row: Int,
    )

    /**
     * 排序入口。
     *
     * 口径（多重键兜底，杜绝并列时顺序随哈希漂移）：
     * 1. 有显式阅读序（readingSeq ≥ 0）的项排在未给阅读序的项之前；
     * 2. 同档内：阅读序号 → 栏号 → 行号 → id 字典序 → 入参序号。
     * 排序保持确定性，同一份输入两次调用链序逐字一致。
     */
    fun order(items: List<FocusItem>): List<OrderedFocus> {
        val indexed = items.mapIndexed { inputIndex, item -> item to inputIndex }
        val sorted = indexed.sortedWith(
            compareBy<Pair<FocusItem, Int>>({ if (it.first.readingSeq >= 0) 0 else 1 })
                .thenBy { if (it.first.readingSeq >= 0) it.first.readingSeq else Int.MAX_VALUE }
                .thenBy { it.first.column }
                .thenBy { it.first.row }
                .thenComparator { a, b -> LabelOrder.compare(a.first.id, b.first.id) }
                .thenBy { it.second },
        )
        return sorted.mapIndexed { seq, (item, _) ->
            OrderedFocus(seq = seq, item = item, column = item.column, row = item.row)
        }
    }
}
