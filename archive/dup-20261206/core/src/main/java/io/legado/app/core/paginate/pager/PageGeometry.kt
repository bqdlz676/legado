package io.legado.app.core.paginate.pager

import io.legado.app.core.paginate.measure.CharMetrics

/**
 * 页面版心几何：宽 / 高 / 四周页边距，单位 px。
 *
 * 〔口径〕[widthPx] 供横向断行（字宽累加不超版心宽）使用；[heightPx] 与 [marginPx]
 * 供纵向行数推算。几何值为脏数据（负宽 / 负高）时由推算函数钳制，不在构造层抛异常。
 *
 * @param widthPx 版心宽（含左右边距前的页面宽）
 * @param heightPx 页面高
 * @param marginPx 四周统一页边距
 */
data class PageGeometry(
    val widthPx: Float,
    val heightPx: Float,
    val marginPx: Float,
)

/**
 * 按版心可用高度与注入行高推算每页行数。
 *
 * 为什么至少 1 行：版心再窄、行高再大，也必须保证一行可排；算出 0 行 / 负行属边界兜底，
 * 钳为 1，避免上层分页器拿到空容量造出空页或死循环。行高 ≤0 属度量脏数据，同样兜底 1。
 *
 * @param metrics 字宽行高度量注入点（这里只取行高）
 * @param g 页面几何
 * @return 每页行数，≥1
 */
fun linesPerPage(metrics: CharMetrics, g: PageGeometry): Int {
    val availableHeight = (g.heightPx - 2 * g.marginPx).coerceAtLeast(0f)
    val lineHeight = metrics.lineHeight().coerceAtLeast(0f)
    if (lineHeight <= 0f) return 1
    val rows = (availableHeight / lineHeight).toInt()
    return rows.coerceAtLeast(1)
}
