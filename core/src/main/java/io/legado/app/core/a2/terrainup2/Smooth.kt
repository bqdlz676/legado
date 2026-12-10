package io.legado.app.core.a2.terrainup2

import kotlin.math.abs

/**
 * 一次权重卷积的只读结果。
 *
 * @param grid 平滑后的高度场；非法输入时为空表
 * @param renormalized 权重和不为 1、已按和归一化时为 true
 * @param invalid 核尺寸为偶被上调为奇，或输入高度图/权重为空时为 true
 */
data class SmoothResult(
    val grid: List<List<Double>>,
    val renormalized: Boolean,
    val invalid: Boolean,
) {

    companion object {
        /** 空兜底：上层拿不到高度场时读空表，不必再判 null。 */
        val Empty: SmoothResult = SmoothResult(emptyList(), renormalized = false, invalid = true)
    }
}

/**
 * 隆升平滑器：对高度场做一次权重卷积。
 *
 * 为什么核尺寸必须为奇：对称卷积要有中心格对齐当前点，偶数核左右半径错位，
 * 平滑方向会随格点漂移；故偶数核截掉末位权重上调为奇并标 invalid，交上层复核。
 * 权重和不为 1 时先归一：否则卷积会整体抬高或压低地势，与「平滑不改平均高度」的预期相悖。
 */
object Smooth {

    private const val EPS: Double = 1e-9

    /**
     * 对 [grid] 沿行、列各做一次同一核的可分离卷积，边界按边缘格钳位采样。
     */
    fun convolve(grid: List<List<Double>>, weights: List<Double>): SmoothResult {
        val rows = grid.size
        if (rows == 0 || weights.isEmpty()) return SmoothResult.Empty
        val cols = grid.first().size
        if (cols == 0) return SmoothResult.Empty

        var kernel = weights
        var invalid = false
        if (kernel.size % 2 == 0) {
            // 偶数核无中心格：截掉末位凑成奇数，保留前半对称口径，不另造未知权重。
            kernel = kernel.dropLast(1)
            invalid = true
        }

        val sum = kernel.sum()
        val renormalized = abs(sum - 1.0) > EPS
        val norm = if (renormalized && sum != 0.0) sum else 1.0

        val radius = kernel.size / 2
        val horizontal = pass(grid, kernel, norm, radius, alongRow = true)
        val vertical = pass(horizontal, kernel, norm, radius, alongRow = false)
        return SmoothResult(grid = vertical, renormalized = renormalized, invalid = invalid)
    }

    private fun pass(
        source: List<List<Double>>,
        kernel: List<Double>,
        norm: Double,
        radius: Int,
        alongRow: Boolean,
    ): List<MutableList<Double>> {
        val rows = source.size
        val cols = source.first().size
        val out = List(rows) { MutableList(cols) { 0.0 } }
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                var acc = 0.0
                for (k in kernel.indices) {
                    val offset = k - radius
                    val sr = if (alongRow) r else (r + offset).coerceIn(0, rows - 1)
                    val sc = if (alongRow) (c + offset).coerceIn(0, cols - 1) else c
                    acc += source[sr][sc] * kernel[k]
                }
                out[r][c] = acc / norm
            }
        }
        return out
    }
}
