package io.legado.app.core.host.statsheet.window

/**
 * 窗口归并：按起点去重、升序排列；[fillEmpty] 在首个锚点窗到末个锚点窗之间补齐连续窗口。
 *
 * 为什么去重按起点——同一窗可能被重复上报，起点即唯一键；先出现的窗保留，后者不覆盖。
 * 补连续窗是给折线 / 柱状视图留出空窗占位，避免前端把缺口误读为阅读中断。
 *
 * 纯度：纯内存列表整理，不读系统钟、不碰 IO；补窗步长交给注入的 [WindowSplitter]。
 */
class WindowMerger {

    /**
     * 按 [StatsWindow.startMs] 去重并按起点升序；空入参返空列表。
     *
     * @param windows 原始窗口序列（顺序不保证）。
     * @return 去重升序后的不可变窗口列表；同起点保留先出现者。
     */
    fun dedupSort(windows: List<StatsWindow>): List<StatsWindow> {
        val byStart = LinkedHashMap<Long, StatsWindow>()
        for (window in windows) {
            byStart.putIfAbsent(window.startMs, window)
        }
        return byStart.values.sortedBy { it.startMs }
    }

    /**
     * 在首尾锚点之间按 [type] 补齐连续窗口；空入参返空列表。
     *
     * @param anchors 稀疏锚点窗口；口径必须彼此一致。
     * @param type 补窗步长口径；与锚点窗口类型对齐。
     * @param splitter 时区注入的切分器，用于推下一窗起点。
     * @return 从最早锚点窗到最晚锚点窗的连续窗口序列（含空窗占位），起点升序。
     * @throws IllegalArgumentException 锚点窗口类型与 [type] 不一致时抛出，禁止混口径补窗。
     */
    fun fillEmpty(
        anchors: List<StatsWindow>,
        type: StatsWindow.Type,
        splitter: WindowSplitter,
    ): List<StatsWindow> {
        if (anchors.isEmpty()) return emptyList()
        val sorted = dedupSort(anchors)
        require(sorted.all { it.type == type }) {
            "补窗前锚点窗口口径必须一致: 期望 $type，实际混入其他类型"
        }

        val lastStart = sorted.last().startMs
        val out = mutableListOf<StatsWindow>()
        var cursor = splitter.containing(sorted.first().startMs, type)
        while (cursor.startMs <= lastStart) {
            out += cursor
            cursor = splitter.containing(cursor.endMs, type)
        }
        return out
    }
}
