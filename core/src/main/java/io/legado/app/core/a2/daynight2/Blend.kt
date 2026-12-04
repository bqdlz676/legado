package io.legado.app.core.a2.daynight2

/**
 * 曙暮柔光过渡结果。
 *
 * @param warm 暖色权重 0..1；太阳低（-6°）时接近 1
 * @param cool 冷色权重 0..1；太阳高（+6°）时接近 1；warm + cool 恒为 1
 * @param clamped 高度角越出 -6°..+6° 被钳回端点
 * @param invalid 高度角非有限值；结果权重归 0，不参与混合
 */
data class BlendResult(
    val warm: Double,
    val cool: Double,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 日出日落前后的暖冷过渡：太阳高度角 -6°（民用曙暮光）到 +6° 线性过渡。
 *
 * 为什么区间取 ±6°：民用曙暮光的标准下界就是太阳地平线下 6°，此区间内天光由暖转
 * 冷最明显；区间外已属白昼或深夜，硬推渐变只会把端点颜色拉偏，故钳回端点并标
 * clamped。高度角用角度制，不做弧度换算，上层传入即角度。
 */
object Blend {

    /** 过渡区间下界（度）：民用曙暮光终点。 */
    const val ALT_MIN: Double = -6.0

    /** 过渡区间上界（度）。 */
    const val ALT_MAX: Double = 6.0

    /**
     * 按太阳高度角求暖冷权重。
     *
     * @param altitudeDeg 太阳高度角（度）；非有限值判 invalid，权重归 0
     */
    fun blend(altitudeDeg: Double): BlendResult {
        if (!altitudeDeg.isFinite()) {
            return BlendResult(warm = 0.0, cool = 0.0, clamped = false, invalid = true)
        }
        val clamped = altitudeDeg < ALT_MIN || altitudeDeg > ALT_MAX
        val t = ((altitudeDeg - ALT_MIN) / (ALT_MAX - ALT_MIN)).coerceIn(0.0, 1.0)
        return BlendResult(
            warm = 1.0 - t,
            cool = t,
            clamped = clamped,
            invalid = false,
        )
    }
}
