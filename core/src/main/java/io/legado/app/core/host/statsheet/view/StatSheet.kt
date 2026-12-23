package io.legado.app.core.host.statsheet.view

/**
 * 统计表：一组展示行的不可变容器。
 *
 * 空态口径：无记录时不返空列表让视图自己判，而是由 [empty] 给出单行
 * 「暂无记录」全零占位行，方向持平；保证任何页面拿到 sheet 都有行可渲，
 * 不留空白态。
 *
 * @param rows 展示行序列，起点升序由折叠侧保证。
 */
class StatSheet(val rows: List<StatRow>) {

    companion object {
        /** 空态占位行：标签固定「暂无记录」，三项度量全零，趋势持平。 */
        private val EMPTY_ROW = StatRow(
            label = "暂无记录",
            chars = 0,
            durationMs = 0L,
            pageTurns = 0,
            trendPercent = 0.0,
            direction = TrendDirection.FLAT,
        )

        /** 构造空态表：单行占位，全零。 */
        fun empty(): StatSheet = StatSheet(listOf(EMPTY_ROW))
    }
}
