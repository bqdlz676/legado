package io.legado.app.core.compute.card.watermark.tile

/**
 * 为什么需要它：底部署名条所在区域不能再压斜纹格，否则署名被纹底搅乱；剔除规则只做轴对齐矩形相交判定，
 * 与署名矩形有公共面积的格子整格剔除，不做半格裁切。
 */
data class RectBox(val x: Int, val y: Int, val width: Int, val height: Int) {
    /** 右边 x 坐标（不含）。 */
    val rightPx: Int get() = x + width

    /** 底边 y 坐标（不含）。 */
    val bottomPx: Int get() = y + height
}

data class SkipResult(
    val kept: List<LatticeCell>,
    val skipped: List<LatticeCell>,
) {
    val keptCount: Int get() = kept.size
    val skippedCount: Int get() = skipped.size
}

object TileSkips {

    /** 两轴对齐矩形是否有公共面积：仅贴边（边坐标相等、无重叠面积）不算相交。 */
    fun intersects(a: RectBox, b: RectBox): Boolean =
        !(a.rightPx <= b.x || b.rightPx <= a.x || a.bottomPx <= b.y || b.bottomPx <= a.y)

    /**
     * 剔除与署名矩形相交的格子。
     * @param cells 原网格格位。
     * @param signRect 署名矩形；越界矩形由调用方保证合法。
     */
    fun filter(cells: List<LatticeCell>, signRect: RectBox): SkipResult {
        val kept = ArrayList<LatticeCell>()
        val skipped = ArrayList<LatticeCell>()
        for (cell in cells) {
            val box = RectBox(cell.x, cell.y, cell.width, cell.height)
            if (intersects(box, signRect)) skipped.add(cell) else kept.add(cell)
        }
        return SkipResult(kept, skipped)
    }
}
