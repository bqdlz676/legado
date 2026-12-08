package io.legado.app.core.text.layout.dither

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 单通道抖动量化：把 8 位通道值按指定色阶数量化，叠加有序阈值打破色阶边界。
 *
 * 〔为什么抖动幅度等于一个色阶〕阈值偏移只在相邻两档之间推像素，多了会把整档打成
 * 可见噪点，少了打不破色带；故偏移按色阶宽度缩放，强度 [strength] 只调偏移占比。
 * 〔强度口径〕strength ∈ [0,1]，越界钳制标 [QuantizeResult.clamped]；
 * 为 0 时偏移恒为 0，结果与未抖动量化逐值相等。
 * 〔阈值口径〕matrixValue 取矩阵元素按 8 位通道展开到 0..255 的阈值，越界钳制标 clamped。
 * 〔非法口径〕levels <2 判 [QuantizeResult.invalid]，原样回退通道值、不施加抖动。
 * 本件只算单通道，不做合成与绘制。
 */
object Quantize {

    /** 矩阵阈值在通道空间的展开上界：与 8 位通道同域。 */
    const val MATRIX_VALUE_DOMAIN: Int = 255

    /**
     * 量化一个通道。
     *
     * @param channel 原始通道值，按 0..255 处理。
     * @param levels 目标色阶数；<2 判 invalid。
     * @param matrixValue 该坐标对应的矩阵阈值，0..255。
     * @param strength 抖动强度，0..1。
     */
    fun quantize(
        channel: Int,
        levels: Int,
        matrixValue: Int,
        strength: Double,
    ): QuantizeResult {
        if (levels < 2) {
            val fallback = channel.coerceIn(0, 255)
            return QuantizeResult(
                channel = fallback.toLong(),
                levels = levels,
                strength = strength.coerceIn(0.0, 1.0),
                ditherAmount = 0.0,
                invalid = true,
                clamped = false,
            )
        }

        var clamped = false
        var sv = strength
        if (sv < 0.0) {
            sv = 0.0
            clamped = true
        } else if (sv > 1.0) {
            sv = 1.0
            clamped = true
        }

        var mv = matrixValue
        if (mv < 0) {
            mv = 0
            clamped = true
        } else if (mv > MATRIX_VALUE_DOMAIN) {
            mv = MATRIX_VALUE_DOMAIN
            clamped = true
        }

        val inChannel = channel.coerceIn(0, 255)
        val levelStep = 255.0 / (levels - 1)
        val band = inChannel / 255.0 * (levels - 1)
        val threshold = mv / MATRIX_VALUE_DOMAIN.toDouble()

        // 偏移以半档为中心对称：阈值高则向上一档偏，低则向下一档偏。
        val dither = sv * (threshold - 0.5)
        val ditherAmount = abs(dither)
        val bandAdjusted = band + dither
        val index = bandAdjusted.roundToInt().coerceIn(0, levels - 1)
        val out = (index * levelStep).roundToInt().coerceIn(0, 255)

        return QuantizeResult(
            channel = out.toLong(),
            levels = levels,
            strength = sv,
            ditherAmount = ditherAmount,
            invalid = false,
            clamped = clamped,
        )
    }
}

/**
 * 一次单通道量化结果。
 *
 * @property channel 量化后通道值，恒在 0..255。
 * @property levels 生效色阶数。
 * @property strength 钳后抖动强度。
 * @property ditherAmount 本次施加的归一抖动偏移量（0..0.5 量级），供统计求均值。
 * @property invalid 色阶数不足 2。
 * @property clamped 强度或矩阵阈值是否被钳制。
 */
data class QuantizeResult(
    val channel: Long,
    val levels: Int,
    val strength: Double,
    val ditherAmount: Double,
    val invalid: Boolean,
    val clamped: Boolean,
)
