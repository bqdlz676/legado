package io.legado.app.core.text.layout.ruling2

/**
 * 一列的栏位几何（竖排右起）。
 *
 * @property index 阅读序号，0 号在最右列，向左依次排。
 * @property leftX 栏左缘 x（px）；栏位半开 [leftX, rightX)，右缘贴线归邻列。
 * @property rightX 栏右缘 x（px）。
 * @property merged 余数不足半栏、并入末列（末列加宽）时置真。
 * @property residual 余数超过半栏、单列成末列时置真。
 */
data class RulingColumn(
    val index: Int,
    val leftX: Int,
    val rightX: Int,
    val merged: Boolean,
    val residual: Boolean,
) {
    /** 栏宽（px），右缘减左缘。 */
    val widthPx: Int get() = rightX - leftX

    companion object {

        /**
         * 按版心宽 × 栏宽切列。竖排右起：0 号列贴版心右缘，向左依次落位。
         *
         * 〔非法口径〕栏宽 ≤0 判 invalid，直接返空列表，不产出负宽列、不除零；
         * 版心宽 ≤0 一并返空。
         *
         * 〔余数口径〕整除不标；余数不足半栏并入末列（标 merged）；余数达到或超过
         * 半栏则单列（标 residual），避免把末列压成一条窄缝。
         */
        fun split(contentWidthPx: Int, columnWidthPx: Int): List<RulingColumn> {
            if (columnWidthPx <= 0 || contentWidthPx <= 0) return emptyList()

            val baseCount = contentWidthPx / columnWidthPx
            val remainder = contentWidthPx - baseCount * columnWidthPx
            val half = columnWidthPx / 2
            val merged = baseCount > 0 && remainder in 1 until half
            val residual = remainder > 0 && remainder >= half

            val widths = ArrayList<Int>()
            if (baseCount == 0) {
                // 版心不足一栏：整宽归一列，按余数口径标 merged / residual。
                widths += contentWidthPx
            } else {
                repeat(baseCount) { widths += columnWidthPx }
                if (merged) {
                    widths[baseCount - 1] += remainder
                } else if (residual) {
                    widths += remainder
                }
            }

            val columns = ArrayList<RulingColumn>(widths.size)
            var cursor = contentWidthPx
            widths.forEachIndexed { i, w ->
                val right = cursor
                val left = right - w
                val isLast = i == widths.lastIndex
                columns += RulingColumn(
                    index = i,
                    leftX = left,
                    rightX = right,
                    merged = isLast && merged,
                    residual = isLast && residual,
                )
                cursor = left
            }
            return columns
        }
    }
}
