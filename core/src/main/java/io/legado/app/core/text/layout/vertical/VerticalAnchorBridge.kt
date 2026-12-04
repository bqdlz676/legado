package io.legado.app.core.text.layout.vertical

/**
 * 竖排锚点桥接：列号 + 行号 与原文下标互转；横竖切换时凭此桥把落点钉回同一字，不丢位置。
 *
 * 为什么归 core：阅读进度、点击命中、注音挂点都要在「列 / 行」与「原文下标」两种口径之间
 * 来回换算；纯整数几何，不依赖布局件的绘制状态。
 *
 * 〔互逆口径〕[locate] 与 [charIndexOf] 互为逆运算：对任意合法下标，charIndexOf(locate(i)) == i；
 * 端点（首字 0、末字 n-1）同样成立。非法列 / 行或非正容量返回 -1，不抛异常。
 *
 * 〔横竖切换边界〕本桥只保证竖排内部 column/row ↔ index 自洽；横排的行号 / 列号要经横排规格
 * 另算，两套口径之间的横向 x 映射由接线层在切换时完成，本件不持有横排度量。
 */
object VerticalAnchorBridge {

    /** 列号 + 列内行号的定位三元组中的二元组。 */
    data class ColumnRow(
        val column: Int,
        val row: Int,
    )

    /** 下标 → 列号 / 行号；下标为负按 0 兜底，容量非正按 1 兜底，避免除零。 */
    fun locate(charIndex: Int, capacity: Int): ColumnRow {
        val safeCapacity = capacity.coerceAtLeast(1)
        val safeIndex = charIndex.coerceAtLeast(0)
        return ColumnRow(
            column = safeIndex / safeCapacity,
            row = safeIndex % safeCapacity,
        )
    }

    /** 列号 / 行号 → 下标；列、行为负或容量非正返回 -1，交由上层判越界。 */
    fun charIndexOf(column: Int, row: Int, capacity: Int): Int {
        if (column < 0 || row < 0 || capacity <= 0) return -1
        return column * capacity + row
    }

    /** 下标 → 落点几何：复用定位结果与度量规格算出纵向区间，供注音挂点与回链使用。 */
    fun pointOf(charIndex: Int, metrics: VerticalMetrics): VerticalPoint {
        val located = locate(charIndex, metrics.columnCapacity)
        val yStart = located.row * metrics.rowPitch
        return VerticalPoint(
            column = located.column,
            yStart = yStart,
            yEnd = yStart + metrics.charHeight,
            charIndex = charIndex,
        )
    }
}
