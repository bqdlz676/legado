package io.legado.app.core.a2.solver2

import kotlin.math.abs

/**
 * 雅可比松弛迭代结果。
 *
 * @param field 迭代后的场；invalid 时回送初始场副本
 * @param iterations 实际迭代步数；未收敛时等于最大步数
 * @param residual 末次迭代自由节点最大更新量；invalid 时为 0
 * @param notConverged 达到最大步数仍未达阈值时为 true
 * @param invalid 场形不齐、步数非法，或松弛因子越界（已回落 1）时为 true
 */
data class RelaxResult(
    val field: List<List<Double>>,
    val iterations: Int,
    val residual: Double,
    val notConverged: Boolean,
    val invalid: Boolean,
)

/**
 * 雅可比式松弛求解器：固定节点保持 Dirichlet 值，自由节点按四邻平均平滑。
 *
 * 为什么用双缓冲（旧场读、新场写）：就地更新会变成高斯-赛德尔，收敛轨迹与
 * 收敛阈值口径都会漂移；雅可比语义要求整轮基于同一旧场计算。
 */
object JacobiRelax {

    /** 松弛因子合法区间开区间 (0, 2)；越界回落 1（纯平均）并标 invalid。 */
    private const val OMEGA_LOWER = 0.0
    private const val OMEGA_UPPER = 2.0

    /**
     * 对 [initial] 做最多 [maxSteps] 轮松弛，自由节点更新量 ≤ [tolerance] 即停。
     *
     * @param fixed 边界条件表：null 为自由节点，数值为固定 Dirichlet 值
     * @param omega 松弛因子；≤0 或 ≥2 判 invalid，内部取 1 继续求解
     */
    fun relax(
        initial: List<List<Double>>,
        fixed: List<List<Double?>>,
        maxSteps: Int,
        tolerance: Double,
        omega: Double,
    ): RelaxResult {
        val rows = initial.size
        val cols = if (rows == 0) 0 else initial[0].size
        val shapeBad = rows == 0 || cols == 0 || maxSteps < 1 ||
            fixed.size != rows ||
            initial.any { it.size != cols } || fixed.any { it.size != cols }
        if (shapeBad) {
            return RelaxResult(initial.map { it.toList() }, 0, 0.0, notConverged = false, invalid = true)
        }

        val omegaInvalid = omega <= OMEGA_LOWER || omega >= OMEGA_UPPER
        val safeOmega = if (omegaInvalid) 1.0 else omega

        var current = initial.mapIndexed { i, row ->
            row.toDoubleArray().also { arr ->
                fixed[i].forEachIndexed { j, v -> if (v != null) arr[j] = v }
            }
        }
        var residual = 0.0
        var steps = 0

        for (step in 1..maxSteps) {
            val next = current.map { it.copyOf() }
            residual = 0.0
            for (i in 0 until rows) {
                for (j in 0 until cols) {
                    val boundary = fixed[i][j]
                    if (boundary != null) {
                        next[i][j] = boundary
                        continue
                    }
                    val neighborAvg = neighborAverage(current, i, j, rows, cols)
                    val updated = (1.0 - safeOmega) * current[i][j] + safeOmega * neighborAvg
                    next[i][j] = updated
                    val change = abs(updated - current[i][j])
                    if (change > residual) residual = change
                }
            }
            current = next
            steps = step
            if (residual <= tolerance) break
        }

        val notConverged = residual > tolerance
        return RelaxResult(
            field = current.map { it.toList() },
            iterations = steps,
            residual = residual,
            notConverged = notConverged,
            invalid = omegaInvalid,
        )
    }

    /** 四邻平均：边界邻居按场内存在的节点取平均，不补镜像值。 */
    private fun neighborAverage(
        field: List<DoubleArray>,
        i: Int,
        j: Int,
        rows: Int,
        cols: Int,
    ): Double {
        var sum = 0.0
        var count = 0
        if (i > 0) { sum += field[i - 1][j]; count++ }
        if (i < rows - 1) { sum += field[i + 1][j]; count++ }
        if (j > 0) { sum += field[i][j - 1]; count++ }
        if (j < cols - 1) { sum += field[i][j + 1]; count++ }
        return if (count == 0) field[i][j] else sum / count
    }
}
