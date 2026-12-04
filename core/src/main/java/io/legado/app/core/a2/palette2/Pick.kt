package io.legado.app.core.a2.palette2

/** 量化色 + 占比计数，供主色挑选加权。 */
data class QuantizedColor(val argb: Int, val count: Long)

/**
 * 主色挑选结果。
 *
 * @param picked 选中色；全灰图标或空候选时返回派生中性色
 * @param achromatic true＝候选全部近灰，挑不出带彩度的主色
 * @param score 选中色加权分（占比 × 饱和度系数）；空候选为 0
 * @param neutral true＝picked 是派生中性灰，不是候选原色
 */
data class PickResult(
    val picked: Int,
    val achromatic: Boolean,
    val score: Double,
    val neutral: Boolean,
)

/**
 * 按占比与饱和度加权挑主色。
 *
 * 为什么权重里饱和度只占系数而不是乘数到底：纯按饱和度会把一小块高饱和点缀色
 * 抬成主色，压住大面积底色；占比定体量、饱和度定鲜活度，两者相乘才不至于跑偏。
 * 全灰图标（饱和度近零）单独走 achromatic 支路返中性色，不硬挑一个灰当彩主色。
 */
object Pick {

    /** 饱和度低于此值视为无彩度灰。 */
    private const val GRAY_SATURATION = 0.08

    /** 空候选兜底中性灰。 */
    private val NEUTRAL = 0xFF808080.toInt()

    /** 从量化色列表里挑主色；空列表或零计数走中性灰支路。 */
    fun pick(colors: List<QuantizedColor>): PickResult {
        val total = colors.sumOf { it.count }
        if (total <= 0L) {
            return PickResult(NEUTRAL, achromatic = true, score = 0.0, neutral = true)
        }

        val maxSaturation = colors.maxOfOrNull { saturation(it.argb) } ?: 0.0
        if (maxSaturation < GRAY_SATURATION) {
            return PickResult(averageGray(colors), achromatic = true, score = 0.0, neutral = true)
        }

        val weighted = colors.map { it to weight(it, total) }
        val best = weighted.maxByOrNull { it.second }
            ?: return PickResult(NEUTRAL, achromatic = true, score = 0.0, neutral = true)
        return PickResult(
            picked = best.first.argb,
            achromatic = false,
            score = best.second,
            neutral = false,
        )
    }

    /** 加权分：占比 ×（0.35 底色系数 + 0.65 饱和度系数）；饱和度为灰时仍保留基础占比权重。 */
    private fun weight(color: QuantizedColor, total: Long): Double {
        val proportion = color.count.toDouble() / total
        return proportion * (0.35 + 0.65 * saturation(color.argb))
    }

    /** 饱和度：RGB 最大最小差 / 255；alpha 不参与彩度判断。 */
    private fun saturation(argb: Int): Double {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (maxOf(r, g, b) - minOf(r, g, b)) / 255.0
    }

    /** 全灰支路：按计数加权平均出一个中性灰，色相不偏红也不偏蓝。 */
    private fun averageGray(colors: List<QuantizedColor>): Int {
        var r = 0L
        var g = 0L
        var b = 0L
        var weight = 0L
        for (color in colors) {
            val w = color.count
            r += ((color.argb ushr 16) and 0xFF) * w
            g += ((color.argb ushr 8) and 0xFF) * w
            b += (color.argb and 0xFF) * w
            weight += w
        }
        if (weight == 0L) return NEUTRAL
        val rr = (r / weight).toInt().coerceIn(0, 255)
        val gg = (g / weight).toInt().coerceIn(0, 255)
        val bb = (b / weight).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
    }
}
