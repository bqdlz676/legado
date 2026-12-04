package io.legado.app.core.compute.mat2

import kotlin.math.abs

/**
 * 下三角前代求解结果。
 *
 * @param solution 前代求解所得向量；矩阵为空时为空数组
 * @param singular 是否出现对角元近零（奇异）；该行按 0 解兜底，不抛除零
 */
data class TrilResult(
    val solution: DoubleArray,
    val singular: Boolean,
)

/**
 * 下三角线性方程组前代求解器：Ly = b，按行从上到下消去已求分量。
 *
 * 口径与兜底：
 * - 对角元绝对值小于 [DIAG_EPS] 判奇异：该行右端置 0 解，singular 置 true；
 * - 行宽不足时下三角缺失位按 0 处理；b 短于行数时缺项按 0；
 * - 空矩阵返空结果，不抛异常。
 */
object Tril {

    /** 对角元近零下限：低于此值视为奇异。 */
    const val DIAG_EPS: Double = 1.0e-12

    /**
     * 求解 Ly = b。lower 为方阵下三角（含对角元），b 为右端向量。
     */
    fun solve(lower: Array<DoubleArray>, b: DoubleArray): TrilResult {
        val n = lower.size
        if (n == 0) return TrilResult(DoubleArray(0), false)
        val y = DoubleArray(n)
        var singular = false
        for (i in 0 until n) {
            val row = lower[i]
            var sum = if (i < b.size) b[i] else 0.0
            for (j in 0 until i) {
                val aij = if (j < row.size) row[j] else 0.0
                sum -= aij * y[j]
            }
            val diag = if (i < row.size) row[i] else 0.0
            if (abs(diag) < DIAG_EPS) {
                singular = true
                y[i] = 0.0
            } else {
                y[i] = sum / diag
            }
        }
        return TrilResult(y, singular)
    }
}
