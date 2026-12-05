package io.legado.app.core.a2.themeuse2

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 明暗模式切换与对比度复核：亮度反演保色相，正文/背景比值低于门槛标 lowContrast。
 *
 * 为什么反演走 HSL 而不是逐通道取 255−c：逐通道反色会把色相一起翻掉（橄榄绿反成紫），
 * 明暗切换只该翻明度；转到 HSL 后只把 L 取 1−L，色相与饱和度原样回写，深色模式下
 * 强调色仍认得出来。
 */
object Dark {

    /** 正常正文对比度门槛：WCAG 普通文本 4.5:1。 */
    const val NORMAL_TEXT_THRESHOLD = 4.5

    /** 合法闸：alpha 为 0 的透明色不参与亮度计算，交上层回落支路。 */
    fun isValidColor(argb: Int): Boolean = (argb ushr 24) != 0

    /** 亮度反演：sRGB → HSL，明度 L 取 1−L，色相与饱和度保留，再转回 sRGB；alpha 不动。 */
    fun invert(argb: Int): Int {
        val r = ((argb ushr 16) and 0xFF) / 255.0
        val g = ((argb ushr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        val hsl = toHsl(r, g, b)
        val rgb = fromHsl(hsl[0], hsl[1], 1.0 - hsl[2])
        val a = (argb ushr 24) and 0xFF
        return pack(a, rgb[0], rgb[1], rgb[2])
    }

    /** WCAG 相对亮度：sRGB 通道先线性化，再按 0.2126/0.7152/0.0722 加权。 */
    fun relativeLuminance(argb: Int): Double {
        val r = linearize((argb ushr 16) and 0xFF)
        val g = linearize((argb ushr 8) and 0xFF)
        val b = linearize(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** 通道线性化：门槛 0.03928 以下走直线段，以上走 2.4 次幂段（WCAG 原文口径）。 */
    private fun linearize(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    /** 对比度比值：亮者在上、暗者在下；返回 1.0（同色）到 21.0（黑白）之间。 */
    fun ratio(foreground: Int, background: Int): Double {
        val lighter = max(relativeLuminance(foreground), relativeLuminance(background))
        val darker = min(relativeLuminance(foreground), relativeLuminance(background))
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * 复核正文与背景：低于门槛标 lowContrast，并给加深比例建议。
     * 非法输入只标 invalid，比值记 0，不进画像分母。
     */
    fun check(
        body: Int,
        background: Int,
        threshold: Double = NORMAL_TEXT_THRESHOLD,
    ): DarkCheck {
        if (!isValidColor(body) || !isValidColor(background)) {
            return DarkCheck(ratio = 0.0, lowContrast = false, deepenFraction = 0.0, invalid = true)
        }
        val r = ratio(body, background)
        val low = r < threshold
        val deepen = if (low) ((threshold - r) / threshold).coerceIn(0.0, 1.0) else 0.0
        return DarkCheck(ratio = r, lowContrast = low, deepenFraction = deepen, invalid = false)
    }

    private fun toHsl(r: Double, g: Double, b: Double): DoubleArray {
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val l = (mx + mn) / 2.0
        val d = mx - mn
        var h = 0.0
        var s = 0.0
        if (d != 0.0) {
            s = if (l < 0.5) d / (mx + mn) else d / (2.0 - mx - mn)
            h = when (mx) {
                r -> (g - b) / d + if (g < b) 6.0 else 0.0
                g -> (b - r) / d + 2.0
                else -> (r - g) / d + 4.0
            }
            h /= 6.0
        }
        return doubleArrayOf(h, s, l)
    }

    private fun fromHsl(h: Double, s: Double, l: Double): IntArray {
        if (s == 0.0) {
            val v = (l * 255).roundToInt().coerceIn(0, 255)
            return intArrayOf(v, v, v)
        }
        val q = if (l < 0.5) l * (1.0 + s) else l + s - l * s
        val p = 2.0 * l - q
        val out = IntArray(3)
        for (i in 0..2) {
            // R 用 h+1/3、G 用 h、B 用 h-1/3；i=0/1/2 对应 R/G/B。
            val t = h - (1.0 / 3.0) * (i - 1)
            val tc = when { t < 0.0 -> t + 1.0; t > 1.0 -> t - 1.0; else -> t }
            val v = when {
                tc < 1.0 / 6.0 -> p + (q - p) * 6.0 * tc
                tc < 0.5 -> q
                tc < 2.0 / 3.0 -> p + (q - p) * (2.0 / 3.0 - tc) * 6.0
                else -> p
            }
            out[i] = (v * 255).roundToInt().coerceIn(0, 255)
        }
        return out
    }

    private fun pack(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
}

/**
 * 一次对比度复核结果。
 *
 * @param ratio 对比度比值；invalid 时恒 0
 * @param lowContrast true＝低于门槛，需加深正文或换背景
 * @param deepenFraction 建议加深比例 0..1；达标为 0
 * @param invalid true＝输入色值非法，比值不可信
 */
data class DarkCheck(
    val ratio: Double,
    val lowContrast: Boolean,
    val deepenFraction: Double,
    val invalid: Boolean,
)
