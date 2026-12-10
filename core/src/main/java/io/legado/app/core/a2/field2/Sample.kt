package io.legado.app.core.a2.field2

import kotlin.math.abs
import kotlin.math.floor

/**
 * 双线性采样结果。
 *
 * @param value 采样值；invalid 时为 0，避免下游对 NaN 做二次插值
 * @param clamped 坐标越界、按边缘节点钳位时为 true
 * @param renormalized 剔除脏角点后权重和偏离 1、做过重归一化时为 true
 * @param invalid 场为空/不齐或坐标非有限时为 true，结果不可用
 */
data class SampleResult(
    val value: Double,
    val clamped: Boolean,
    val renormalized: Boolean,
    val invalid: Boolean,
)

/** 权重和与 1 的允许偏差：超出才认定需要重归一，避免浮点尾差误标。 */
private const val WEIGHT_EPS = 1e-9

/**
 * 标量场双线性采样器。
 *
 * 场按行主序：field[row][col]；坐标 x 为列向、y 为行向。本件只做插值，
 * 不持有场状态，上层换场不必重建采样器。
 */
object BilinearSampler {

    /**
     * 在 [field] 的 (x, y) 处双线性采样。
     *
     * 口径：
     * 1. 场为空、各行长度不齐，或 x/y 非有限 → invalid 返 0；
     * 2. 坐标越界先钳到边缘范围，钳位发生标 clamped；
     * 3. 角点值非有限时剔除该角点，剩余权重按和重归一，标 renormalized；
     * 4. 四个角点全被剔除视同 invalid，返 0。
     */
    fun sample(field: List<List<Double>>, x: Double, y: Double): SampleResult {
        if (field.isEmpty() || !x.isFinite() || !y.isFinite()) {
            return SampleResult(0.0, clamped = false, renormalized = false, invalid = true)
        }
        val cols = field[0].size
        if (cols == 0 || field.any { it.size != cols }) {
            return SampleResult(0.0, clamped = false, renormalized = false, invalid = true)
        }
        val rows = field.size

        val clampedX = x < 0.0 || x > cols - 1.0
        val clampedY = y < 0.0 || y > rows - 1.0
        val clamped = clampedX || clampedY

        val cx = clampCoord(x, cols)
        val cy = clampCoord(y, rows)
        val x0 = floor(cx).toInt()
        val y0 = floor(cy).toInt()
        val x1 = minOf(x0 + 1, cols - 1)
        val y1 = minOf(y0 + 1, rows - 1)
        val fx = cx - x0
        val fy = cy - y0

        val corners = listOf(
            Corner(field[y0][x0], (1.0 - fx) * (1.0 - fy)),
            Corner(field[y0][x1], fx * (1.0 - fy)),
            Corner(field[y1][x0], (1.0 - fx) * fy),
            Corner(field[y1][x1], fx * fy),
        )
        val alive = corners.filter { it.value.isFinite() }
        if (alive.isEmpty()) {
            return SampleResult(0.0, clamped, renormalized = false, invalid = true)
        }

        var weightSum = alive.sumOf { it.weight }
        var renormalized = abs(weightSum - 1.0) > WEIGHT_EPS
        if (renormalized) {
            // 脏角点被剔除后剩余权重和必然小于 1；重归一保证加权平均不被压低。
            alive.forEach { it.weight /= weightSum }
            weightSum = alive.sumOf { it.weight }
            if (abs(weightSum - 1.0) <= WEIGHT_EPS) weightSum = 1.0
        }

        val value = alive.sumOf { it.value * it.weight }
        return SampleResult(value, clamped, renormalized, invalid = false)
    }

    private fun clampCoord(coord: Double, count: Int): Double {
        if (coord < 0.0) return 0.0
        if (coord > count - 1.0) return (count - 1).toDouble()
        return coord
    }

    /** 可变权重角点：重归一阶段就地改权重，避免再建一张表。 */
    private class Corner(val value: Double, var weight: Double)
}
