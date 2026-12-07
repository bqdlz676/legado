package io.legado.app.core.notifyqueue.queueitem

/**
 * 队列复合排序：优先级降序 → 到期时间升序 → key 升序。
 *
 * 为什么三键穷尽：只比优先级会让高优条目长期霸占队首；只比到期时间会淹没高优提醒；
 * 末位 key 升序保证同刻同优的两条在任何调用次序下落位一致（确定性，可回源复算）。
 */
object QueueOrder {

    /**
     * 复合比较器：priority 大者在前；平局 dueMs 早者在前；再平局 key 字典序升序。
     */
    val comparator: Comparator<QueueItem> =
        compareByDescending<QueueItem> { it.priority }
            .thenBy { it.dueMs }
            .thenBy { it.key }

    /** 按复合序返回新表；不改入参。 */
    fun sort(items: List<QueueItem>): List<QueueItem> = items.sortedWith(comparator)

    /** 两键次序比较，供单测与接线层局部排序复用。 */
    fun compare(a: QueueItem, b: QueueItem): Int = comparator.compare(a, b)
}
