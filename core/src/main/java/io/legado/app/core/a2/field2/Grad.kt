package io.legado.app.core.a2.field2

import kotlin.math.sqrt

/**
 * 梯度与拉普拉斯结果。
 *
 * @param gradX 列向偏导 ∂u/∂x，行主序；invalid 时为空表
 * @param gradY 行向偏导 ∂u/∂y，行主序；invalid 时为空表
 * @param laplacian 拉普拉斯 Δu = uxx + uyy；invalid 时为空表
 * @param oneSided 任一网格点使用了单侧差分（边界点）时为 true
 * @param invalid 场为空/不齐、宽高 <2 或步长非正时为 true，三张场均为空
 */
data class GradResult(
    val gradX: List<List<Double>>,
    val gradY: List<List<Double>>,
    val laplacian: List<List<Double>>,
    val oneSided: Boolean,
    val invalid: Boolean,
)

/**
 * 场微分算子：内部点中心差分，边界点单侧差分。
 *
 * 为什么边界不补镜像：镜像会把边界值凭空抬高/压低，单侧差分只认场内真实邻居，
 * 边界导数偏大是已知口径，上层用 oneSided 标记决定是否做边界平滑。
 */
object FieldGradient {

    /**
     * 计算 [field] 的梯度场与拉普拉斯场。
     *
     * @param dx 列向步长，必须 >0
     * @param dy 行向步长，必须 >0
     */
    fun compute(field: List<List<Double>>, dx: Double = 1.0, dy: Double = 1.0): GradResult {
        val rows = field.size
        if (rows < 2 || field.any { it.isEmpty() } || dx <= 0.0 || dy <= 0.0) {
            return zeroResult()
        }
        val cols = field[0].size
        if (cols < 2 || field.any { it.size != cols }) {
            return zeroResult()
        }

        val gx = MutableList(rows) { DoubleArray(cols) }
        val gy = MutableList(rows) { DoubleArray(cols) }
        val lap = MutableList(rows) { DoubleArray(cols) }
        var oneSided = false

        for (i in 0 until rows) {
            for (j in 0 until cols) {
                val left = field[i][maxOf(j - 1, 0)]
                val right = field[i][minOf(j + 1, cols - 1)]
                val up = field[maxOf(i - 1, 0)][j]
                val down = field[minOf(i + 1, rows - 1)][j]
                val center = field[i][j]

                val xOneSided = j == 0 || j == cols - 1
                val yOneSided = i == 0 || i == rows - 1
                if (xOneSided || yOneSided) oneSided = true

                gx[i][j] = if (xOneSided) {
                    if (j == 0) (right - center) / dx else (center - left) / dx
                } else {
                    (right - left) / (2.0 * dx)
                }
                gy[i][j] = if (yOneSided) {
                    if (i == 0) (down - center) / dy else (center - up) / dy
                } else {
                    (down - up) / (2.0 * dy)
                }
                lap[i][j] = secondDiffX(field, i, j, dx) + secondDiffY(field, i, j, dy)
            }
        }

        return GradResult(
            gradX = gx.map { it.toList() },
            gradY = gy.map { it.toList() },
            laplacian = lap.map { it.toList() },
            oneSided = oneSided,
            invalid = false,
        )
    }

    /** 列向二阶差分：内部中心差分；边界前向/后向；两端点不足三点时记 0。 */
    private fun secondDiffX(field: List<List<Double>>, i: Int, j: Int, dx: Double): Double {
        val cols = field[i].size
        if (cols < 3) return 0.0
        val center = field[i][j]
        return when {
            j == 0 -> (field[i][2] - 2.0 * field[i][1] + center) / (dx * dx)
            j == cols - 1 -> (center - 2.0 * field[i][j - 1] + field[i][j - 2]) / (dx * dx)
            else -> (field[i][j + 1] - 2.0 * center + field[i][j - 1]) / (dx * dx)
        }
    }

    /** 行向二阶差分，口径同 [secondDiffX]。 */
    private fun secondDiffY(field: List<List<Double>>, i: Int, j: Int, dy: Double): Double {
        val rows = field.size
        if (rows < 3) return 0.0
        val center = field[i][j]
        return when {
            i == 0 -> (field[2][j] - 2.0 * field[1][j] + center) / (dy * dy)
            i == rows - 1 -> (center - 2.0 * field[i - 1][j] + field[i - 2][j]) / (dy * dy)
            else -> (field[i + 1][j] - 2.0 * center + field[i - 1][j]) / (dy * dy)
        }
    }

    private fun zeroResult(): GradResult =
        GradResult(emptyList(), emptyList(), emptyList(), oneSided = false, invalid = true)

    /** 供统计件复用：梯度模长 √(gx²+gy²)；空场由调用方判零，不在此除零。 */
    internal fun magnitude(gx: Double, gy: Double): Double = sqrt(gx * gx + gy * gy)
}
