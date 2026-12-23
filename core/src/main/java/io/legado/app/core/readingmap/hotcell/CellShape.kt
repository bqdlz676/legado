package io.legado.app.core.readingmap.hotcell

/**
 * 热图网格几何：列 × 行固定槽位；归一化坐标按格宽 / 格高映射到整数下标。
 *
 * 〔为什么固定槽位〕色阶层与扩散层都按槽位下标协作，几何一旦确定不再随页面尺寸伸缩；
 * 页面适配由上层把真实坐标归一化到 [0,1] 后再进本层。
 *
 * @property cols 列数（横向槽位）；须 ≥1
 * @property rows 行数（纵向槽位）；须 ≥1
 */
class CellShape(
    val cols: Int,
    val rows: Int,
) {
    init {
        require(cols >= 1) { "列数须 ≥1，实际 $cols" }
        require(rows >= 1) { "行数须 ≥1，实际 $rows" }
    }

    /** 坐标是否落在闭合网格内；非有限坐标一律 false，交给累加层留痕。 */
    fun contains(x: Double, y: Double): Boolean = cellOf(x, y) != null

    /**
     * 归一化坐标 → (col, row)；越界或非有限返回 null。
     * 下标口径：x ∈ [0,1] 等比折算并向下取整；x == 1 归末列（含右端点），不溢出到 cols。
     */
    fun cellOf(x: Double, y: Double): Pair<Int, Int>? {
        if (!x.isFinite() || !y.isFinite()) return null
        if (x < 0.0 || y < 0.0 || x > 1.0 || y > 1.0) return null
        val col = (x * cols).toInt().coerceAtMost(cols - 1)
        val row = (y * rows).toInt().coerceAtMost(rows - 1)
        return col to row
    }

    companion object {
        /** 默认 8 列 × 12 行：书页纵向长于横向，槽位数按这个比例取。 */
        val DEFAULT: CellShape = CellShape(8, 12)
    }
}
