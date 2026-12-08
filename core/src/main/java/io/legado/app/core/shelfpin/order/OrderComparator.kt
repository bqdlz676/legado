package io.legado.app.core.shelfpin.order

/**
 * 全序比较器：逐层比较直至可分出先后，保证任意两条键都有确定大小关系。
 */
object OrderComparator : Comparator<OrderKey> {

    // 顺序：primary 升序 → secondary 降序 → bookId 字典序兜底；三层都相等才返回 0
    override fun compare(a: OrderKey, b: OrderKey): Int {
        if (a.primary != b.primary) return a.primary.compareTo(b.primary)
        if (a.secondary != b.secondary) return b.secondary.compareTo(a.secondary)
        return a.bookId.compareTo(b.bookId)
    }
}
