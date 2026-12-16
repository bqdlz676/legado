package io.legado.app.core.text.layout.ruling2

/**
 * 一条界行线：竖线 x 坐标与上下起止 y（px）。
 *
 * @property columnIndex 所属栏阅读序号（右起 0 号）。
 * @property x 界行竖线所在 x（px），取栏左缘。
 * @property topY 线上止 y（px），不进入天头。
 * @property bottomY 线下止 y（px），不进入地脚。
 */
data class RulingLine(
    val columnIndex: Int,
    val x: Int,
    val topY: Int,
    val bottomY: Int,
)

/**
 * 一页界行网格：每列一条界行线 + 字号缩放留痕。
 *
 * @property lines 界行线列表，顺序与栏位一致（右起）。
 * @property rescale 字号档相对上一版发生变化、线距已按新字号重算时置真。
 */
data class RulingGrid(
    val lines: List<RulingLine>,
    val rescale: Boolean,
) {

    companion object {

        /**
         * 由栏位列出每列界行线。线只走版心纵向：顶缘不进天头（≥ headerPx），
         * 底缘不进地脚（≤ pageHeightPx − footerPx）；天地参数为负时按零/顶缘兜底，
         * 不出倒序线段。
         *
         * 字号档变化（[fontSizePx] 与 [previousFontSizePx] 不等）置 [RulingGrid.rescale]，
         * 提示上层按新字号重算线距；同档不重算，保持翻页接力时线位稳定。
         */
        fun of(
            columns: List<RulingColumn>,
            pageHeightPx: Int,
            headerPx: Int,
            footerPx: Int,
            fontSizePx: Int,
            previousFontSizePx: Int,
        ): RulingGrid {
            val top = headerPx.coerceAtLeast(0)
            val bottom = (pageHeightPx - footerPx).coerceAtLeast(top)
            val rescale = fontSizePx != previousFontSizePx
            val lines = columns.map { col ->
                RulingLine(
                    columnIndex = col.index,
                    x = col.leftX,
                    topY = top,
                    bottomY = bottom,
                )
            }
            return RulingGrid(lines = lines, rescale = rescale)
        }
    }
}
