package io.legado.app.core.thememaplite.derive

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 对比度不足强制拉深（或提亮）内核：底色不动，沿明度轴远离底色扫描。
 *
 * 公式依据 WCAG 2.1：通道线性化 c≤0.03928 时 c/12.92，否则 ((c+0.055)/1.055)^2.4；
 * L=0.2126R+0.7152G+0.0722B；对比=(L_light+0.05)/(L_dark+0.05)，区间 [1,21]。
 * alpha 不参与亮度。本件自实现线性化，不引色彩库。
 *
 * 方向口径：亮底压暗、暗底提亮；亮度相等按压暗保守处理。阈值比较含等号——恰等于下限算达标。
 */
object ContrastPull {

    /** WCAG AA 正文下限；等于该值即达标。 */
    const val MIN_TEXT_CONTRAST: Double = 4.5

    /** 比较容差：避免浮点尾差把达标条目误判不达。 */
    const val EPS: Double = 1e-9

    /** 四字节掩码：全 1 位，清 Int 高位脏位；-1 是合法常量表达式。 */
    private const val ARGB_MASK: Int = -1

    /**
     * 拉修结果：[corrected] 是否走过强制偏移；[exhausted] 步进用尽仍未达标；
     * [stepsUsed] 消耗步数，未拉修为 0。
     */
    data class PullResult(
        val argb: Int,
        val corrected: Boolean,
        val exhausted: Boolean,
        val stepsUsed: Int,
        val contrast: Double,
    )

    /** 相对亮度（0..1）；alpha 忽略，只用 RGB 通道。 */
    fun relativeLuminance(argb: Int): Double {
        val r = channelLinear((argb ushr 16) and 0xFF)
        val g = channelLinear((argb ushr 8) and 0xFF)
        val b = channelLinear(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** 前景 / 背景对比度比 [1,21]；自动取两端明度排序，调用顺序不影响结果。 */
    fun contrastRatio(foreground: Int, background: Int): Double {
        val lf = relativeLuminance(foreground)
        val lb = relativeLuminance(background)
        val light = max(lf, lb)
        val dark = min(lf, lb)
        return min(21.0, (light + 0.05) / (dark + 0.05))
    }

    /**
     * 对比不足则沿明度轴拉修；已达标原样回传，stepsUsed=0。
     *
     * @param maxSteps 单枚拉修步进上限；≤0 视为不可修，原样回传并标 exhausted
     */
    fun pull(
        argb: Int,
        background: Int,
        threshold: Double = MIN_TEXT_CONTRAST,
        maxSteps: Int = 12,
    ): PullResult {
        val fg = argb and ARGB_MASK
        val bg = background and ARGB_MASK
        val baseRatio = contrastRatio(fg, bg)
        if (baseRatio >= threshold - EPS) {
            return PullResult(fg, corrected = false, exhausted = false, stepsUsed = 0, contrast = baseRatio)
        }
        if (maxSteps <= 0) {
            return PullResult(fg, corrected = false, exhausted = true, stepsUsed = 0, contrast = baseRatio)
        }

        // 亮底压暗、暗底提亮；亮度相等保守压暗。保色相 / 饱和，只动明度。
        val darken = relativeLuminance(bg) >= relativeLuminance(fg)
        val hsl = toHsl(fg)
        val targetL = if (darken) 0.0 else 1.0
        var current = fg
        var currentRatio = baseRatio
        var used = 0
        repeat(maxSteps) { step ->
            val t = (step + 1).toDouble() / maxSteps
            val trialL = (hsl.third + (targetL - hsl.third) * t).coerceIn(0.0, 1.0)
            val trial = fromHsl(fg, hsl.first, hsl.second, trialL)
            val trialRatio = contrastRatio(trial, bg)
            current = trial
            currentRatio = trialRatio
            used = step + 1
            if (trialRatio >= threshold - EPS) {
                return PullResult(current, corrected = true, exhausted = false, stepsUsed = used, contrast = trialRatio)
            }
        }
        return PullResult(current, corrected = true, exhausted = true, stepsUsed = used, contrast = currentRatio)
    }

    /** 单通道 sRGB 线性化：≤0.03928 除 12.92，否则 gamma 2.4 幂次。依据 WCAG 2.1。 */
    private fun channelLinear(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    /** sRGB → HSL；拉修只取色相 / 饱和，明度由扫描步长接管。 */
    private fun toHsl(argb: Int): Triple<Double, Double, Double> {
        val rn = ((argb ushr 16) and 0xFF) / 255.0
        val gn = ((argb ushr 8) and 0xFF) / 255.0
        val bn = (argb and 0xFF) / 255.0
        val mx = max(rn, max(gn, bn))
        val mn = min(rn, min(gn, bn))
        val l = (mx + mn) / 2.0
        val d = mx - mn
        val h = when {
            d <= 1e-9 -> 0.0
            mx == rn -> 60.0 * (((gn - bn) / d) % 6.0)
            mx == gn -> 60.0 * ((bn - rn) / d + 2.0)
            else -> 60.0 * ((rn - gn) / d + 4.0)
        }
        val denom = 1.0 - abs(2.0 * l - 1.0)
        val s = if (d <= 1e-9 || denom <= 1e-9) 0.0 else d / denom
        return Triple((h + 360.0) % 360.0, s.coerceIn(0.0, 1.0), l.coerceIn(0.0, 1.0))
    }

    /** HSL → sRGB；alpha 取前景原值，通道钳 0..255。 */
    private fun fromHsl(original: Int, h: Double, s: Double, l: Double): Int {
        val c = (1.0 - abs(2.0 * l - 1.0)) * s
        val x = c * (1.0 - abs(((h / 60.0) % 2.0) - 1.0))
        val m = l - c / 2.0
        val (r1, g1, b1) = when {
            h < 60.0 -> Triple(c, x, 0.0)
            h < 120.0 -> Triple(x, c, 0.0)
            h < 180.0 -> Triple(0.0, c, x)
            h < 240.0 -> Triple(0.0, x, c)
            h < 300.0 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        val r = ((r1 + m) * 255).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255).roundToInt().coerceIn(0, 255)
        val a = (original ushr 24) and 0xFF
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
