package io.legado.app.core.skin.color

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 相对亮度与对比度比，判定文字色该取深还是浅。
 *
 * 公式依据 WCAG 2.1：单通道 c ≤ 0.03928 时 c/12.92，否则 ((c+0.055)/1.055)^2.4；
 * 相对亮度 L = 0.2126·R + 0.7152·G + 0.0722·B；对比度 = (L_light+0.05)/(L_dark+0.05)，
 * 区间 [1, 21]。alpha 不参与亮度计算，只按 RGB 合成；本件自实现线性化，不引色彩库与平台 Color。
 *
 * 边界口径：阈值比较一律含等号——对比度恰等于阈值也算达标（>=）；底色明度恰等于分界值时
 * 取深字。不抛异常，入参透明色按其 RGB 通道参与计算。
 */
object ColorContrast {

    /** 正文文字与底色最低对比度（WCAG AA 正文档）；等于该值即达标。 */
    const val MIN_TEXT_CONTRAST: Double = 4.5

    /** 图形 / 大字号元素最低对比度档；阈值口径同样含等号。 */
    const val MIN_GRAPHIC_CONTRAST: Double = 3.0

    /**
     * 次文最低对比度档：次文由主文与底混色派生，本就刻意弱于正文，
     * 若按正文 4.5 强卡，亮底派生板必然判红——按 WCAG AA 大字号档 3.0 卡，保证可读又留层级。
     */
    const val MIN_SECONDARY_CONTRAST: Double = 3.0

    /** 底色明暗分界亮度：≥ 此值视为亮底，取深字；< 此值视为暗底，取浅字。 */
    const val DARK_TEXT_LUMINANCE_BOUNDARY: Double = 0.179

    /** 相对亮度（0..1）；alpha 忽略，只用 RGB 通道。 */
    fun relativeLuminance(argb: Long): Double {
        val c = ArgbColor.of(argb)
        val r = channelLinear(c.red)
        val g = channelLinear(c.green)
        val b = channelLinear(c.blue)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** 前景 / 背景对比度比 [1,21]；自动取两端明度排序，调用顺序不影响结果。 */
    fun contrastRatio(foreground: Long, background: Long): Double {
        val lf = relativeLuminance(foreground)
        val lb = relativeLuminance(background)
        val light = max(lf, lb)
        val dark = min(lf, lb)
        return (light + 0.05) / (dark + 0.05)
    }

    /** 亮底取深字、暗底取浅字；分界含等号：明度恰等于 [DARK_TEXT_LUMINANCE_BOUNDARY] 取深字。 */
    fun preferDarkText(background: Long): Boolean =
        relativeLuminance(background) >= DARK_TEXT_LUMINANCE_BOUNDARY

    /**
     * 在深 / 浅两套字色里按对比度取优：都达标时取比值更高者；比值并列取深字；
     * 都不达标仍回比值更高者，绝不返回空、绝不抛异常。阈值比较含等号边界。
     */
    fun bestTextColor(
        background: Long,
        darkText: Long,
        lightText: Long,
        threshold: Double = MIN_TEXT_CONTRAST,
    ): Long {
        val darkRatio = contrastRatio(darkText, background)
        val lightRatio = contrastRatio(lightText, background)
        val darkOk = darkRatio >= threshold
        val lightOk = lightRatio >= threshold
        return when {
            darkOk && lightOk -> if (darkRatio >= lightRatio) darkText else lightText
            darkOk -> darkText
            lightOk -> lightText
            else -> if (darkRatio >= lightRatio) darkText else lightText
        }
    }

    private fun channelLinear(channel: Int): Double {
        val s = channel / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }
}
