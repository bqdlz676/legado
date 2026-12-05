package io.legado.app.core.a2.theme2

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 正文/背景对比度复核：按 WCAG 2.x 相对亮度公式算对比度比值。
 *
 * 为什么分母固定加 0.05：WCAG 公式用 (L1+0.05)/(L2+0.05)，纯黑 L=0 时分母仍是 0.05，
 * 天然不除零；本层不另写特判，照搬标准公式即可兜住纯黑纯白边界。
 */
object Contrast {

    /** 正常正文对比度门槛：WCAG 普通文本 4.5:1。 */
    const val NORMAL_TEXT_THRESHOLD = 4.5

    /** 合法闸：透明 alpha 的色值不参与亮度计算，交上层回落支路。 */
    fun isValidColor(argb: Int): Boolean = (argb ushr 24) != 0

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

    /**
     * 对比度比值：亮者在上、暗者在下；返回 1.0（同色）到 21.0（黑白）之间。
     * 两色亮度都为 0 时分母为 0.05，比值为 1.0，不出现除零。
     */
    fun ratio(foreground: Int, background: Int): Double {
        val lighter = max(relativeLuminance(foreground), relativeLuminance(background))
        val darker = min(relativeLuminance(foreground), relativeLuminance(background))
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * 复核正文与背景：低于门槛标 lowContrast，并给建议加深量。
     *
     * @param deepenFraction 建议正文向黑加深的比例 0..1；达标或非法时为 0。
     * 为什么用缺口比例而不是直接给目标色值：加深多少要叠加上层字体粗细与底色，
     * 本层只报缺口大小，落色由装配端定。
     */
    fun check(
        body: Int,
        background: Int,
        threshold: Double = NORMAL_TEXT_THRESHOLD,
    ): ContrastCheck {
        if (!isValidColor(body) || !isValidColor(background)) {
            return ContrastCheck(ratio = 0.0, lowContrast = false, deepenFraction = 0.0, invalid = true)
        }
        val r = ratio(body, background)
        val low = r < threshold
        val deepen = if (low) ((threshold - r) / threshold).coerceIn(0.0, 1.0) else 0.0
        return ContrastCheck(ratio = r, lowContrast = low, deepenFraction = deepen, invalid = false)
    }
}

/**
 * 一次对比度复核结果。
 *
 * @param ratio 对比度比值；invalid 时恒 0
 * @param lowContrast true＝低于门槛，需加深正文或换背景
 * @param deepenFraction 建议加深比例 0..1；达标为 0
 * @param invalid true＝输入色值非法，比值不可信
 */
data class ContrastCheck(
    val ratio: Double,
    val lowContrast: Boolean,
    val deepenFraction: Double,
    val invalid: Boolean,
)
