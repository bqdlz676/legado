package io.legado.app.core.a2.mesh2

/**
 * 网格节点坐标。
 *
 * @param x 列向坐标 = 列序号 × 步长 dx
 * @param y 行向坐标 = 行序号 × 步长 dy
 */
data class MeshPoint(val x: Double, val y: Double)

/**
 * 规则网格生成结果。
 *
 * @param points 行主序节点清单；invalid 时为空表
 * @param rows 实际行数；非法入参回 0
 * @param cols 实际列数；非法入参回 0
 * @param dx 列向步长；入参 ≤0 时回落 1
 * @param dy 行向步长；入参 ≤0 时回落 1
 * @param invalid 行列 <1 或步长非正时为 true
 */
data class GridResult(
    val points: List<MeshPoint>,
    val rows: Int,
    val cols: Int,
    val dx: Double,
    val dy: Double,
    val invalid: Boolean,
)

/**
 * 规则网格工厂：只铺坐标点，不建邻接关系（邻接归 [MeshAdjacency]）。
 *
 * 为什么行列与步长分开判非法：行列决定网格有没有点，步长决定点间距离；
 * 步长坏了仍可先铺单位步长网格交上层看形态，行列坏了才是空网格。
 */
object GridFactory {

    /**
     * 生成 [rows] 行 [cols] 列、步长 (dx, dy) 的规则网格。
     */
    fun make(rows: Int, cols: Int, dx: Double, dy: Double): GridResult {
        val dimsInvalid = rows < 1 || cols < 1
        val dxInvalid = dx <= 0.0
        val dyInvalid = dy <= 0.0
        if (dimsInvalid) {
            return GridResult(emptyList(), 0, 0, if (dxInvalid) 1.0 else dx, if (dyInvalid) 1.0 else dy, invalid = true)
        }

        val safeDx = if (dxInvalid) 1.0 else dx
        val safeDy = if (dyInvalid) 1.0 else dy
        val points = ArrayList<MeshPoint>(rows * cols)
        for (i in 0 until rows) {
            for (j in 0 until cols) {
                points.add(MeshPoint(x = j * safeDx, y = i * safeDy))
            }
        }
        return GridResult(points, rows, cols, safeDx, safeDy, invalid = dxInvalid || dyInvalid)
    }
}
