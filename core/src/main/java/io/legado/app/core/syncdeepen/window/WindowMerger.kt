package io.legado.app.core.syncdeepen.window

/**
 * 窗口重叠去重：先按区间完全相同去重，再按起点排序合并重叠 / 相接区间。
 * 纯函数：输入列表不被修改，返回新列表。
 */
object WindowMerger {

    /**
     * 合并窗口清单。
     *
     * 去重口径：
     * 1. 起点终点完全相同的窗口视为重复调度请求，只保留一条；
     * 2. 排序后相邻窗口若重叠或首尾相接（next.startMs <= last.endMs），合并为最宽区间，
     *    并追加 [WindowTraceKind.Merged] 留痕；
     * 3. 互不相交的窗口原样保留顺序。
     */
    fun merge(windows: List<SyncWindow>): List<SyncWindow> {
        val distinct = windows.distinctBy { it.startMs to it.endMs }
        val sorted = distinct.sortedWith(compareBy({ it.startMs }, { it.endMs }))

        val merged = mutableListOf<SyncWindow>()
        sorted.forEach { window ->
            val last = merged.lastOrNull()
            if (last == null || window.startMs > last.endMs) {
                merged.add(window)
            } else {
                // 重叠或相接：取两端最宽值；相接也并，避免接缝条目被两侧各拉一次。
                val mergedEnd = maxOf(last.endMs, window.endMs)
                val trace = WindowTrace(
                    WindowTraceKind.Merged,
                    "与窗口 [${window.startMs}, ${window.endMs}] 重叠，已合并",
                )
                merged[merged.lastIndex] = last.copy(
                    endMs = mergedEnd,
                    traces = last.traces + trace,
                )
            }
        }
        return merged.toList()
    }
}
