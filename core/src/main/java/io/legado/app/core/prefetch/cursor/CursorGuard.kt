package io.legado.app.core.prefetch.cursor

/** 游标区间护栏：清洗章节下标列表，剔除越界并去重保序 */
object CursorGuard {

    /**
     * 剔除 [0, total-1] 之外的下标，去重且保留首次出现顺序。
     * 为什么保序：调度顺序依赖列表先后，保序才能让上游稳定复现预取序列。
     */
    fun clampRange(list: List<Int>, total: Int): List<Int> {
        // total<=0 视为无合法章节，整表清空，防止用负数边界做判断
        if (total <= 0) return emptyList()
        val seen = LinkedHashSet<Int>()
        for (index in list) {
            // 只保留落在闭区间内的下标，越界章不存在直接丢弃
            if (index in 0 until total) seen.add(index)
        }
        return seen.toList()
    }
}
