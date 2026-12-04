package io.legado.app.core.text.layout.palette

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * ARGB 拆装与 WCAG 亮度 / 对比度纯计算；本件只出数值，不持有平台 Color 对象。
 *
 * 〔钳制口径〕alpha/red/green/blue 传入越界先钳到 0..255；任一通道发生钳制即置
 * [clamped]，供上层统计脏输入规模，不静默吞掉越界值。
 * 〔亮度口径〕sRGB 通道先反伽马线性化，再按 0.2126 / 0.7152 / 0.0722 加权得相对亮度，
 * 黑端 0、白端 1；对比度比 = 亮者加 0.05 除以暗者加 0.05，黑白极值 21。
 */
data class Argb(
    val alpha: Int,
    val red: Int,
    val green: Int,
    val blue: Int,
    val clamped: Boolean = false,
) {

    /** WCAG 相对亮度（黑 0、白 1）；alpha 不参与亮度，叠合由上层先做。 */
    val luminance: Double
        get() = Argb.luminance(this)

    companion object {
        /** 不透明黑端点，对比度极值 21 的一极。 */
        val BLACK: Argb = Argb(255, 0, 0, 0)

        /** 不透明白端点。 */
        val WHITE: Argb = Argb(255, 255, 255, 255)

        /** 拆装工厂：四通道越界钳 0..255，任一被钳即标 [clamped]。 */
        fun pack(alpha: Int, red: Int, green: Int, blue: Int): Argb {
            val (a, ca) = clampChannel(alpha)
            val (r, cr) = clampChannel(red)
            val (g, cg) = clampChannel(green)
            val (b, cb) = clampChannel(blue)
            return Argb(a, r, g, b, clamped = ca || cr || cg || cb)
        }

        /** 单通道钳制；返回钳后值与是否越界。 */
        private fun clampChannel(value: Int): Pair<Int, Boolean> {
            val outOfRange = value < 0 || value > 255
            return value.coerceIn(0, 255) to outOfRange
        }

        /** 单通道 sRGB 线性化：≤0.03928 除 12.92，否则 gamma 2.4。 */
        internal fun linearize(channel: Int): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }

        /** WCAG 相对亮度：线性通道按 0.2126 / 0.7152 / 0.0722 加权。 */
        fun luminance(color: Argb): Double {
            val r = linearize(color.red)
            val g = linearize(color.green)
            val b = linearize(color.blue)
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }

        /** 对比度比值：亮者加 0.05 作分子；同色恒为 1，黑白极值 21。 */
        fun contrastRatio(a: Argb, b: Argb): Double {
            val la = luminance(a)
            val lb = luminance(b)
            val light = max(la, lb)
            val dark = min(la, lb)
            return (light + 0.05) / (dark + 0.05)
        }

        /** 由 RGB 抽色相 ∈ [0,360)；灰度样本色相无定义，返回 0，由饱和度口径另行判中性。 */
        internal fun hueOf(color: Argb): Double = hslOf(color).first

        /** 由 RGB 抽饱和度 ∈ [0,1]。 */
        internal fun saturationOf(color: Argb): Double = hslOf(color).second

        /** 由 RGB 抽明度 ∈ [0,1]。 */
        internal fun lightnessOf(color: Argb): Double = hslOf(color).third

        /** RGB → HSL：H ∈ [0,360)，S / L ∈ [0,1]；抽出色相供分桶与派生避让。 */
        internal fun hslOf(color: Argb): Triple<Double, Double, Double> {
            val r = color.red / 255.0
            val g = color.green / 255.0
            val b = color.blue / 255.0
            val max = max(r, max(g, b))
            val min = min(r, min(g, b))
            val l = (max + min) / 2.0
            val d = max - min
            val s = if (d <= 0.0) 0.0 else {
                if (l <= 0.5) d / (max + min) else d / (2.0 - max - min)
            }
            val h = when {
                d <= 0.0 -> 0.0
                max == r -> 60.0 * (((g - b) / d) % 6.0)
                max == g -> 60.0 * (((b - r) / d) + 2.0)
                else -> 60.0 * (((r - g) / d) + 4.0)
            }
            return Triple(if (h < 0.0) h + 360.0 else h, s, l)
        }

        /** HSL → ARGB：H ∈ [0,360)，S / L ∈ [0,1]；派生与修正共用同一回写口径。 */
        internal fun hslArgb(hue: Double, saturation: Double, lightness: Double): Argb {
            val h = ((hue % 360.0) + 360.0) % 360.0
            val sat = saturation.coerceIn(0.0, 1.0)
            val light = lightness.coerceIn(0.0, 1.0)
            val c = (1.0 - abs(2.0 * light - 1.0)) * sat
            val x = c * (1.0 - abs((h / 60.0) % 2.0 - 1.0))
            val m = light - c / 2.0
            val (r1, g1, b1) = when {
                h < 60.0 -> Triple(c, x, 0.0)
                h < 120.0 -> Triple(x, c, 0.0)
                h < 180.0 -> Triple(0.0, c, x)
                h < 240.0 -> Triple(0.0, x, c)
                h < 300.0 -> Triple(x, 0.0, c)
                else -> Triple(c, 0.0, x)
            }
            return pack(
                255,
                ((r1 + m) * 255).roundToInt(),
                ((g1 + m) * 255).roundToInt(),
                ((b1 + m) * 255).roundToInt(),
            )
        }
    }
}
