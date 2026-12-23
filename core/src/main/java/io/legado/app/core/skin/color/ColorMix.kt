package io.legado.app.core.skin.color

import kotlin.math.roundToInt

/**
 * 两色按比例线性插值，以及与白 / 黑混出浅深档。
 *
 * 为什么逐通道线性插值：色板派生要沿明度轴走阶梯，混色只动 RGB/alpha 通道，不走进色域外的
 * 色彩空间转换；比例先钳 0..1，端点语义固定——t=0 回原色 a，t=1 回原色 b，不产生越界通道。
 */
object ColorMix {

    /** 不透明白：浅档混色基准。 */
    const val WHITE: Long = 0xFFFFFFFFL

    /** 不透明黑：深档混色基准。 */
    const val BLACK: Long = 0xFF000000L

    /**
     * 两色线性插值：t 钳到 [0,1]；alpha 与 RGB 同比例插值。
     * t = 0 得 [a]，t = 1 得 [b]，中段为两通道算术中点；结果通道钳回 0..255。
     */
    fun mix(a: Long, b: Long, t: Double): Long {
        val ratio = t.coerceIn(0.0, 1.0)
        val ca = ArgbColor.of(a)
        val cb = ArgbColor.of(b)
        val alpha = lerp(ca.alpha, cb.alpha, ratio)
        val red = lerp(ca.red, cb.red, ratio)
        val green = lerp(ca.green, cb.green, ratio)
        val blue = lerp(ca.blue, cb.blue, ratio)
        return ArgbColor.pack(alpha, red, green, blue)
    }

    /** 与白色混出浅档：t 越大越接近纯白；t=0 原色，t=1 纯白。 */
    fun lighten(color: Long, t: Double): Long = mix(color, WHITE, t)

    /** 与黑色混出深档：t 越大越接近纯黑；t=0 原色，t=1 纯黑。 */
    fun darken(color: Long, t: Double): Long = mix(color, BLACK, t)

    private fun lerp(from: Int, to: Int, ratio: Double): Int {
        val value = from + (to - from) * ratio
        return value.roundToInt().coerceIn(0, 255)
    }
}
