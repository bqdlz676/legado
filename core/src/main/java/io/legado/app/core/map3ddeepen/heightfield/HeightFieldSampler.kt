package io.legado.app.core.map3ddeepen.heightfield

import kotlin.math.floor

/**
 * 高度场采样器：双线性插值 + 越界钳边 + 非有限输入给 0 留痕（纯 JVM 纯函数）。
 *
 * 为什么插值与留痕在同一函数内完成：采样是热路径，若把判定拆到外层，调用方容易漏掉
 * 某条边界口径；单次采样一次出值 + 一次出留痕，保证「每个 0.0 结果都能回查到原因」。
 *
 * 坐标约定：u ∈ [0,1] 西→东，v ∈ [0,1] 北→南；`knots[row][col]`，row=0 为最北行。
 */
object HeightFieldSampler {

    /**
     * 单次采样结果。
     *
     * @param value 采样高程；非有限输入 / 退化网格时为 0.0。
     * @param traces 本次采样触发的边界留痕；正常命中内部格时为空。
     */
    data class Sample(
        val value: Double,
        val traces: List<HeightFieldTrace>,
    )

    /**
     * 双线性采样。
     *
     * 口径：u/v 非有限 → 0.0 + [HeightFieldTrace.CoordNonFinite]；越界 → 钳到边缘取值
     * + [HeightFieldTrace.ClampedToEdge]；网格退化 → 0.0 + [HeightFieldTrace.DegenerateGrid]。
     */
    fun sample(grid: HeightFieldGrid, u: Double, v: Double): Sample {
        if (!u.isFinite()) {
            return Sample(0.0, listOf(HeightFieldTrace.CoordNonFinite("u", u)))
        }
        if (!v.isFinite()) {
            return Sample(0.0, listOf(HeightFieldTrace.CoordNonFinite("v", v)))
        }
        if (grid.isDegenerate) {
            val reason = when {
                grid.rows == 0 || grid.cols == 0 -> "empty grid"
                grid.rows < 2 -> "rows=${grid.rows} < 2"
                else -> "cols=${grid.cols} < 2"
            }
            return Sample(0.0, listOf(HeightFieldTrace.DegenerateGrid(reason)))
        }

        val traces = mutableListOf<HeightFieldTrace>()

        // 越界钳边：先记哪一边被钳，再按钳后坐标取格；不外推、不补零高程。
        val cu = when {
            u < 0.0 -> {
                traces.add(HeightFieldTrace.ClampedToEdge("LEFT"))
                0.0
            }
            u > 1.0 -> {
                traces.add(HeightFieldTrace.ClampedToEdge("RIGHT"))
                1.0
            }
            else -> u
        }
        val cv = when {
            v < 0.0 -> {
                traces.add(HeightFieldTrace.ClampedToEdge("TOP"))
                0.0
            }
            v > 1.0 -> {
                traces.add(HeightFieldTrace.ClampedToEdge("BOTTOM"))
                1.0
            }
            else -> v
        }

        val fx = (cu * (grid.cols - 1)).coerceIn(0.0, (grid.cols - 1).toDouble())
        val fy = (cv * (grid.rows - 1)).coerceIn(0.0, (grid.rows - 1).toDouble())
        val x0 = floor(fx).toInt().coerceIn(0, grid.cols - 2)
        val x1 = x0 + 1
        val y0 = floor(fy).toInt().coerceIn(0, grid.rows - 2)
        val y1 = y0 + 1
        val tx = (fx - x0).coerceIn(0.0, 1.0)
        val ty = (fy - y0).coerceIn(0.0, 1.0)

        val h00 = grid.knots[y0][x0]
        val h01 = grid.knots[y0][x1]
        val h10 = grid.knots[y1][x0]
        val h11 = grid.knots[y1][x1]

        val top = h00 + (h01 - h00) * tx
        val bottom = h10 + (h11 - h10) * tx
        val value = top + (bottom - top) * ty

        return Sample(value, traces.toList())
    }
}
