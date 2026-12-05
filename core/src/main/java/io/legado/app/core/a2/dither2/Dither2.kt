package io.legado.app.core.a2.dither2

import kotlin.math.roundToInt

/**
 * 抖动纯计算内核：有序抖动（Bayer 矩阵）、Floyd-Steinberg 误差扩散、边界行处理。
 *
 * 纯计算：无 IO、无线程、无可变全局；入参只读，回执为不可变数据。
 * 有序抖动按 Bayer 阈值对每像素点调明暗；FS 把量化误差按 7/16、3/16、5/16、1/16
 * 分给右、左下、正下、右下邻居；贴边像素向外不扩散，末行不向下扩散。
 */
object Dither2 {

    /** 2×2 Bayer 矩阵，归一化除数 4。 */
    private val BAYER_2 = intArrayOf(0, 2, 3, 1)

    /** 4×4 Bayer 矩阵，归一化除数 16。 */
    private val BAYER_4 = intArrayOf(
        0, 8, 2, 10,
        12, 4, 14, 6,
        3, 11, 1, 9,
        15, 7, 13, 5,
    )

    /** 取指定阶数 Bayer 矩阵副本；阶数非法返空数组。 */
    fun bayer(order: Int): IntArray = when (order) {
        2 -> BAYER_2.copyOf()
        4 -> BAYER_4.copyOf()
        else -> IntArray(0)
    }

    /**
     * 有序抖动：按 Bayer 阈值把灰度帧压到 levels 级。
     *
     * @param gray 行优先灰度序列（0..255）
     * @param width 帧宽；≤0 判 INVALID
     * @param height 帧高；≤0 判 INVALID
     * @param levels 输出级数；<2 判 INVALID
     * @param order Bayer 矩阵阶数，仅支持 2 / 4
     */
    fun ordered(gray: IntArray, width: Int, height: Int, levels: Int, order: Int): OrderedDither2 {
        if (width <= 0 || height <= 0 || levels < 2 || (order != 2 && order != 4)) {
            return OrderedDither2(IntArray(0), width, height, Dither2Mark2.INVALID)
        }
        if (gray.size != width * height) {
            return OrderedDither2(IntArray(0), width, height, Dither2Mark2.INVALID)
        }
        val matrix = if (order == 2) BAYER_2 else BAYER_4
        val divisor = if (order == 2) 4 else 16
        val amplitude = 255.0 / (levels - 1)
        val out = IntArray(gray.size)
        for (i in gray.indices) {
            val x = i % width
            val y = i / width
            val threshold = matrix[y % order * order + x % order] / divisor.toDouble() - 0.5
            val shifted = gray[i] + threshold * amplitude
            val level = nearestLevelDouble(shifted, levels)
            out[i] = packGray(representative(level, levels))
        }
        return OrderedDither2(out, width, height, Dither2Mark2.PLAIN)
    }

    /**
     * Floyd-Steinberg 误差扩散：量化误差按标准权重分给帧内邻居，贴边不向外扩散。
     *
     * @param gray 行优先灰度序列（0..255）
     * @param width 帧宽；≤0 判 INVALID
     * @param height 帧高；≤0 判 INVALID
     * @param levels 输出级数；<2 判 INVALID
     */
    fun floydSteinberg(gray: IntArray, width: Int, height: Int, levels: Int): FsDither2 {
        if (width <= 0 || height <= 0 || levels < 2) {
            return FsDither2(IntArray(0), width, height, 0, Dither2Mark2.INVALID)
        }
        if (gray.size != width * height) {
            return FsDither2(IntArray(0), width, height, 0, Dither2Mark2.INVALID)
        }
        val work = gray.copyOf()
        val out = IntArray(work.size)
        var rowsDiffused = 0
        for (y in 0 until height) {
            var diffusedDown = false
            for (x in 0 until width) {
                val i = y * width + x
                val old = work[i]
                val new = representative(nearestLevelInt(old, levels), levels)
                val error = old - new
                out[i] = packGray(new)
                // 右邻居 7/16
                if (x + 1 < width) work[i + 1] += (error * 7) / 16
                if (y + 1 < height) {
                    // 左下 3/16、正下 5/16、右下 1/16；贴边位置跳过帧外邻居。
                    if (x - 1 >= 0) work[i + width - 1] += (error * 3) / 16
                    work[i + width] += (error * 5) / 16
                    if (x + 1 < width) work[i + width + 1] += (error * 1) / 16
                    diffusedDown = true
                }
            }
            if (diffusedDown) rowsDiffused++
        }
        return FsDither2(out, width, height, rowsDiffused, Dither2Mark2.PLAIN)
    }

    /** 边界行判定：末行与越出行不向下扩散误差；供上层做帧边收口对账。 */
    fun downwardDiffusionAllowed(row: Int, height: Int): Boolean =
        row >= 0 && height > 0 && row < height - 1

    private fun nearestLevelInt(v: Int, levels: Int): Int {
        val k = (v * (levels - 1) / 255.0).roundToInt()
        return k.coerceIn(0, levels - 1)
    }

    private fun nearestLevelDouble(v: Double, levels: Int): Int {
        val k = (v * (levels - 1) / 255.0).roundToInt()
        return k.coerceIn(0, levels - 1)
    }

    private fun representative(level: Int, levels: Int): Int =
        (level * 255 / (levels - 1).toDouble()).roundToInt().coerceIn(0, 255)

    /** 灰度值打包为不透明灰度 ARGB。 */
    private fun packGray(gray: Int): Int =
        (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
}
