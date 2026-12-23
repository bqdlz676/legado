package io.legado.app.core.host.statsheet.view

/**
 * 展示行：一个窗口在统计表上的一行数据。
 *
 * 为什么把标签与三项度量、趋势同行装——视图渲染一行时要同时取窗签、字数、时长、
 * 翻页与环比，拆成多件会在拼装处反复 join；行内字段一次算死，外部改不动。
 *
 * @param label 窗口展示标签（由 WindowLabel 渲染）。
 * @param chars 本窗累计字数。
 * @param durationMs 本窗净阅读时长（毫秒）。
 * @param pageTurns 本窗翻页次数。
 * @param trendPercent 相对上期的环比百分比（百分点口径）。
 * @param direction 环比方向。
 */
data class StatRow(
    val label: String,
    val chars: Int,
    val durationMs: Long,
    val pageTurns: Int,
    val trendPercent: Double,
    val direction: TrendDirection,
)
