package io.legado.app.core.text.layout.inkbleed

import kotlin.math.abs

/**
 * 覆盖率场扩散：按核做二维卷积。边界走「边缘夹取」（复制外侧最近像素），不补零——
 * 补零会让笔画边缘向内塌、页边出现一圈白框。输出钳 0..1，总能量对输入对账，
 * 偏差超容差判 [Result.leak] 并按比例回补一次。
 */
object Convolve {

    /** 默认能量对账容差：按逐像素折算，避免大场被绝对阈值放过。 */
    const val DEFAULT_EPS: Double = 1e-6

    /**
     * @param field 覆盖率场，行优先，长度 width × height。
     * @param kernel 归一化二维核（权重和应为 1）。
     * @param width 场宽；≤0 判 [Result.invalid]。
     * @param height 场高；≤0 判 [Result.invalid]。
     * @param epsilon 能量对账容差，可注入。
     */
    fun convolve(
        field: List<Double>,
        kernel: Kernel2D,
        width: Int,
        height: Int,
        epsilon: Double = DEFAULT_EPS,
    ): Result {
        if (width <= 0 || height <= 0 || field.size != width * height) {
            // 非法几何：原样回传，不造空场、不抛。
            return Result(field, invalid = true, clampedEdge = false, leak = false)
        }

        val side = kernel.size
        val half = side / 2
        val out = ArrayList<Double>(field.size)
        var touchedEdge = false

        fun sample(x: Int, y: Int): Double {
            if (x < 0 || x >= width || y < 0 || y >= height) touchedEdge = true
            // 边缘夹取：越界坐标折回最近边界值，外侧不再补零拉低笔画边缘。
            val cx = x.coerceIn(0, width - 1)
            val cy = y.coerceIn(0, height - 1)
            val v = field[cy * width + cx]
            // 非有限脏值按 0 收口：NaN 透传会让能量求和变 NaN、钳制失效。
            return if (v.isFinite()) v else 0.0
        }

        for (y in 0 until height) {
            for (x in 0 until width) {
                var acc = 0.0
                for (ky in 0 until side) {
                    val dy = ky - half
                    for (kx in 0 until side) {
                        val dx = kx - half
                        acc += kernel.weights[ky * side + kx] * sample(x + dx, y + dy)
                    }
                }
                out += if (acc.isFinite()) acc.coerceIn(0.0, 1.0) else 0.0
            }
        }

        val energyIn = field.sum()
        val energyOut = out.sum()
        var leak = false
        var finalField: List<Double> = out
        if (energyIn > 0.0 && energyOut > 0.0 &&
            abs(energyOut - energyIn) > epsilon * field.size
        ) {
            // 能量缺口超容差：按进出比例整体回补一次；回补后再钳 0..1，不迭代。
            val ratio = energyIn / energyOut
            finalField = out.map { (it * ratio).coerceIn(0.0, 1.0) }
            leak = true
        }
        return Result(finalField, invalid = false, clampedEdge = touchedEdge, leak = leak)
    }

    /**
     * @param field 扩散后场；非法时原样回传输入。
     * @param invalid 宽高 ≤0 或场长与宽高不匹配时为真。
     * @param clampedEdge 卷积采样触过场边界（走过边缘夹取）时为真。
     * @param leak 扩散后总能量超容差、已按比例回补一次时为真。
     */
    data class Result(
        val field: List<Double>,
        val invalid: Boolean,
        val clampedEdge: Boolean,
        val leak: Boolean,
    )
}
