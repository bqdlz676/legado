package io.legado.app.core.text.layout.table

import kotlin.math.floor

/**
 * 单列落位：列左缘 x、列宽 width、下限保护与超宽标记。
 *
 * @property ordinal 列序，0 起，与模型列序一致。
 * @property name 列名，回写表头与上报 overflowCols 用。
 * @property x 列左缘 x（版心坐标，左起 0）。
 * @property width 列宽（px）：不低于 [minWidth]。
 * @property minWidth 列宽下限。
 * @property align 对齐方向，透传自列定义。
 * @property overflow 最长样本仍超内容区：该列需换行容纳，文本不裁字。
 * @property sampleWidth 该列最长样本已测宽度（px），无样本记 0。
 */
data class ColumnWidth(
    val ordinal: Int,
    val name: String,
    val x: Int,
    val width: Int,
    val minWidth: Int,
    val align: CellAlign,
    val overflow: Boolean,
    val sampleWidth: Int,
)

/**
 * 列宽分配结果：总可用宽 + 逐列落位；超宽列名由 [overflowCols] 派生。
 *
 * @property available 版心可用宽（px），调用方注入。
 * @property widths 逐列落位，序与列序一致。
 */
data class ColumnWidths(
    val available: Int,
    val widths: List<ColumnWidth>,
) {

    /** 超宽列名列表（按列序）；换行由排版层执行，本件只上报标记。 */
    val overflowCols: List<String> get() = widths.filter { it.overflow }.map { it.name }

    companion object {
        /** 单元格左右内边距：字身不贴列线；留白档位与 px/sp 换算归渲染层。 */
        const val CELL_PADDING: Int = 4

        /**
         * 列宽分配口径：
         * 1. 每列先落 [TableColumn.minWidth]，下限优先于权重；
         * 2. 剩余宽按 weight 比例摊分，取整余数按权重小数从大到小回补，保证列宽和不欠位；
         * 3. 样本宽超「列宽 − 两侧内边距」标 [ColumnWidth.overflow]，允许换行，不裁字；
         * 4. 可用宽不足 minWidth 之和时，各列守住下限，总宽可能超出版心，超宽列交换行消化。
         *
         * @param available 版心可用宽（px）。
         * @param columns 列定义。
         * @param cellSamples 各列最长单元格的已测宽度（px），序与列序对应，缺记 0。
         */
        fun compute(
            available: Int,
            columns: List<TableColumn>,
            cellSamples: List<Int>,
        ): ColumnWidths {
            if (columns.isEmpty()) return ColumnWidths(available, emptyList())

            val safeAvailable = available.coerceAtLeast(0)
            val mins = columns.map { it.minWidth.coerceAtLeast(0) }
            val minSum = mins.sum()
            val remainder = (safeAvailable - minSum).coerceAtLeast(0)
            val totalWeight = columns.sumOf { it.weight.coerceAtLeast(0.0) }

            // 权重份额：权重全 0 时均分剩余，避免除零与整列塌成下限。
            val shares = columns.map { col ->
                if (totalWeight > 0) {
                    remainder * col.weight.coerceAtLeast(0.0) / totalWeight
                } else {
                    remainder.toDouble() / columns.size
                }
            }
            val extras = shares.map { floor(it).toInt() }
            var allocated = extras.sum()
            val leftover = remainder - allocated

            // 取整余数回补：按份额小数降序逐列加 1，直到余位分完。
            val refillOrder = shares.indices.sortedByDescending { shares[it] - floor(shares[it]) }
            val finalExtras = extras.toMutableList()
            var refill = leftover
            var cursor = 0
            while (refill > 0 && refillOrder.isNotEmpty()) {
                finalExtras[refillOrder[cursor % refillOrder.size]] += 1
                refill -= 1
                cursor += 1
            }

            var x = 0
            val widths = columns.mapIndexed { i, col ->
                val width = mins[i] + finalExtras[i]
                val sample = cellSamples.getOrElse(i) { 0 }.coerceAtLeast(0)
                val contentWidth = (width - 2 * CELL_PADDING).coerceAtLeast(0)
                // 样本为 0 视为无内容，不标超宽；内容宽为 0 而有样本则标超宽。
                val overflow = sample > 0 && sample > contentWidth
                val box = ColumnWidth(
                    ordinal = i,
                    name = col.name,
                    x = x,
                    width = width,
                    minWidth = mins[i],
                    align = col.align,
                    overflow = overflow,
                    sampleWidth = sample,
                )
                x += width
                box
            }
            return ColumnWidths(safeAvailable, widths)
        }
    }
}
