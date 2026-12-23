package io.legado.app.core.prefetch.cursor

/** 游标窗口：依据当前章与前后铺章数量，算出待预取的章节下标集合 */
object CursorWindow {

    /**
     * 返回待预取章节下标：升序、去重、夹在 0..total-1；total<=0 回空表。
     * 为什么夹紧：章节下标必须落在合法区间内，越界下标会让后续预取指向不存在的章。
     */
    fun of(current: Int, total: Int, ahead: Int, behind: Int): List<Int> {
        // total 非法（无章节）时直接空表，避免后续出现负下标或越界计算
        if (total <= 0) return emptyList()
        val window = LinkedHashSet<Int>()
        // ahead 向后续章节铺，behind 向先前章节铺；负值按 0 处理避免反向越界
        for (offset in 1..maxOf(ahead, 0)) window.add(current + offset)
        for (offset in 1..maxOf(behind, 0)) window.add(current - offset)
        // 越界清洗与去重交给 CursorGuard 统一规则，再升序输出保证稳定顺序
        return CursorGuard.clampRange(window.toList(), total).sorted()
    }
}
