package io.legado.app.core.text.layout.frost

import kotlin.math.abs
import kotlin.math.exp

/**
 * 一维可分离高斯核：offset ∈ [−r, r] 的权重先按高斯曲线取形，再归一化到和 1.0。
 * 本件只出权重表，不做二维卷积；两遍可分离（横向一遍、纵向一遍）由上层接线。
 *
 * 〔退化口径〕radius ≤0 直接返单点权重 1.0，不抛、不造空表；归一化后权重和与
 * 1.0 差超 [EPS] 判 [invalid]，留痕供统计层辨认「核形不可用」，上层应降半径或退纯色。
 *
 * @property radiusPx 核半径（≥0）。
 * @property weights 归一化权重表，长度 2r+1，中心落在下标 r。
 * @property invalid 权重和与 1.0 偏差超 [EPS]；退化兜底不抛。
 */
data class BlurKernel(
    val radiusPx: Int,
    val weights: List<Double>,
    val invalid: Boolean,
) {

    companion object {

        /** 归一化容差：权重和与 1.0 差超此值判 invalid。 */
        const val EPS: Double = 1e-6

        /**
         * 按半径造一维高斯权重表。σ 取半径一半（下限 1.0），只定曲线胖瘦；
         * 归一化后形状不影响权重和。raw 求和非正 / 非有限时退化为中心单点并标 invalid。
         */
        fun kernel(radiusPx: Int): BlurKernel {
            if (radiusPx <= 0) {
                return BlurKernel(radiusPx = 0, weights = listOf(1.0), invalid = false)
            }

            val sigma = maxOf(radiusPx / 2.0, 1.0)
            val raw = ArrayList<Double>(2 * radiusPx + 1)
            var sum = 0.0
            for (offset in -radiusPx..radiusPx) {
                val w = exp(-(offset.toDouble() * offset) / (2.0 * sigma * sigma))
                raw += w
                sum += w
            }

            if (!sum.isFinite() || sum <= 0.0) {
                val fallback = ArrayList<Double>(raw.size)
                repeat(raw.size) { fallback += 0.0 }
                fallback[radiusPx] = 1.0
                return BlurKernel(radiusPx, fallback, invalid = true)
            }

            val weights = raw.map { it / sum }
            val normalizedSum = weights.sum()
            val invalid = abs(normalizedSum - 1.0) > EPS
            return BlurKernel(radiusPx, weights, invalid)
        }
    }
}
